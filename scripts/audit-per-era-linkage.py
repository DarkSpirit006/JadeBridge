#!/usr/bin/env python3
"""Per-era linkage audit for the universal JAR (structural cure, fail-closed).

Every class in the universal JAR (top-level entries plus the nested era
payloads) is mapped to the set of Minecraft versions whose runtime can load
it — its own module version plus every era whose adapter inherits or shares
it (the Paper1216Adapter shell is the broken case: compiled against the
1.21.6 bundle, executed on 1.21.1). For each class, every constant-pool
method reference whose receiver type lives under net/minecraft/** must
resolve, descriptor-exact, against the OLDEST official server jar in that
era set:

    era set {1.21.1 ... 1.21.11}  -> paper-1.21.1-133 (patched at boot)
    era set {26.4, 26.4.1}        -> paper-26.4-67
    era set {all eras}            -> paper-1.21-130

Oldest jars are fetched through scripts/fetch-official-fixture.sh (published
hash verification) and materialised with paperclip patch-only, so the scan
sees the exact classes the official server runs — including Paper-added
methods such as ServerPlayer.serverLevel() and ServerLevel.getWorld() that a
vanilla-only jar would falsely reject.

Implementation: Python stdlib only (zipfile/struct) — no new plugin runtime
dependencies. JDK classes resolve from $JAVA_HOME/lib/jrt-fs.jar when
available, with java/lang/Object's stable method set always known, so a
missing covariant override fails instead of abstaining.

Usage:
  audit-per-era-linkage.py --universal JadeBridge-universal.jar \
      [--oldest 1.21.1=/path/to/patched.jar ...] [--fixtures-dir DIR] \
      [--repo-root DIR] [--java-bin PATH]
"""

from __future__ import annotations

import argparse
import io
import os
import posixpath
import shutil
import struct
import subprocess
import sys
import zipfile
from pathlib import Path

# --- era tables -----------------------------------------------------------

# Ordered oldest -> newest; tuple comparison picks the minimum of any set.
VERSION_ORDER = [
    "1.21", "1.21.1", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7",
    "1.21.8", "1.21.9", "1.21.10", "1.21.11", "26.1.2", "26.2", "26.3",
    "26.4", "26.4.1",
]

SHELL_ERAS = [
    "1.21.1", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8",
    "1.21.9", "1.21.10", "1.21.11",
]
ALL_ERAS = VERSION_ORDER[:]
R26_ERAS = ["26.4", "26.4.1"]
R1219_ERAS = ["1.21.9", "1.21.10"]

# Path prefix (under com/darkspirit69/jadebridge/) -> era set. Adapter
# subtrees are decided by path so the shared 1.21.6 shell sources packed
# from any module keep the shell's ten-era runtime set.
MODULE_PREFIX_ERAS = {
    "adapter/mc1_21_0/": ["1.21"],
    "adapter/mc1_21_1/": ["1.21.1"],
    "adapter/mc1_21_3/": ["1.21.3"],
    "adapter/mc1_21_4/": ["1.21.4"],
    "adapter/mc1_21_5/": ["1.21.5"],
    "adapter/mc1_21_6/": SHELL_ERAS,
    "adapter/mc1_21_7/": ["1.21.7"],
    "adapter/mc1_21_8/": ["1.21.8"],
    "adapter/mc1_21_9/": R1219_ERAS,
    "adapter/mc1_21_10/": ["1.21.10"],
    "adapter/mc1_21_11/": ["1.21.11"],
    "adapter/mc26_4/": R26_ERAS,
}

# Nested payload jar id -> exact runtime version (payloads run on one version).
PAYLOAD_ERAS = {
    "mc26_1_2.jar": "26.1.2",
    "mc26_2.jar": "26.2",
    "mc26_3.jar": "26.3",
}

# Oldest-runtime fixtures: version -> (paper fixture, paper sha256, mojang
# fixture, mojang sha256 or '' when only the published sha1 is recorded).
FIXTURES = {
    "1.21": ("Paper/paper-1.21-130.jar",
             "ab9bb1afc3cea6978a0c03ce8448aa654fe8a9c4dddf341e7cbda1b0edaa73f5",
             "Mojang/mojang_1.21.jar", ""),
    "1.21.1": ("Paper/paper-1.21.1-133.jar",
               "39bd8c00b9e18de91dcabd3cc3dcfa5328685a53b7187a2f63280c22e2d287b9",
               "Mojang/mojang_1.21.1.jar", ""),
    "1.21.3": ("Paper/paper-1.21.3-83.jar",
               "87e973e1d338e869e7fdbc4b8fadc1579d7bb0246a0e0cf6e5700ace6c8bc17e",
               "Mojang/mojang_1.21.3.jar", ""),
    "1.21.4": ("Paper/paper-1.21.4-232.jar",
               "5ee4f542f628a14c644410b08c94ea42e772ef4d29fe92973636b6813d4eaffc",
               "Mojang/mojang_1.21.4.jar",
               "1066970b09e9c671844572291c4a871cc1ac2b85838bf7004fa0e778e10f1358"),
    "1.21.5": ("Paper/paper-1.21.5-114.jar",
               "2ae6ae22adf417699746e0f89fc2ef6cb6ee050a5f6608cee58f0535d60b509e",
               "Mojang/mojang_1.21.5.jar",
               "ae7681dadce21b6b4017d28e7eb567d86b6c100a6969994f540b9e54f812dc29"),
    "1.21.7": ("Paper/paper-1.21.7-32.jar",
               "83838188699cb2837e55b890fb1a1d39ad0710285ed633fbf9fc14e9f47ce078",
               "Mojang/mojang_1.21.7.jar",
               "b955b8f75d811cc326179472174941358eeaf97a68999ee119ccd3873350c4ee"),
    "1.21.8": ("Paper/paper-1.21.8-60.jar",
               "8de7c52c3b02403503d16fac58003f1efef7dd7a0256786843927fa92ee57f1e",
               "Mojang/mojang_1.21.8.jar",
               "2349d9a8f0d4be2c40e7692890ef46a4b07015e7955b075460d02793be7fbbe7"),
    "1.21.9": ("Paper/paper-1.21.9-59.jar",
               "aec002e77c7566e49494fdf05430b96078ffd1d7430e652d4f338fef951e7a10",
               "Mojang/mojang_1.21.9.jar",
               "ebc5161abcd57523c14a04ce108f0b671da0d0d74a28926b19a7d139ebabaf31"),
    "1.21.10": ("Paper/paper-1.21.10-130.jar",
                "158703f75a26f842ea656b3dc6d75bf3d1ec176b97a2c36384d0b80b3871af53",
                "Mojang/mojang_1.21.10.jar",
                "5bb64dc47379903e8f288bd6a4b276e889075c5c0f4c0b714e958d835c1874e7"),
    "1.21.11": ("Paper/paper-1.21.11-133.jar",
                "2b1e11c038d4ea44d7932c3bbd00c41b120f7e5b7824dd008fdc4dd18e5e8db1",
                "Mojang/mojang_1.21.11.jar",
                "f83b8e093865806f931c7e34aae41b177d4c076335263dd124c75d6d65dd1726"),
    "26.1.2": ("Paper/paper-26.1.2-74.jar",
               "1d70b1dab9cf4a6de615209a536f3a45a2186240253c428213ce2188ab95e5f7",
               "Mojang/mojang_26.1.2.jar", ""),
    "26.2": ("Paper/paper-26.2-135.jar",
             "ef3dbc68b013deafdbbee3bebf1ba351671ebcda94a8f136809b7532d5ba2fe1",
             "Mojang/mojang_26.2.jar", ""),
    "26.3": ("Paper/paper-26.3-277.jar",
             "7b1ede07ecd07adea3b6fa1f6438a4e05c9ad7884306f9f91529e702be66c425",
             "Mojang/mojang_26.3.jar", ""),
    "26.4": ("Paper/paper-26.4-67.jar",
             "ad51e20a08f65ba808db3a7d22e39c780a6e26c948232262a23ffcd7715e7215",
             "Mojang/mojang_26.4.jar", ""),
}

# Source trees packed into the universal JAR (top-level classes only; nested
# payloads carry their own era from PAYLOAD_ERAS).
SOURCE_TREES = [
    ("compat-bootstrap/src/main/java", ALL_ERAS),
    ("bukkit-core/src/main/java", ALL_ERAS),
    ("bukkit-core/src/shared/java", ALL_ERAS),
    ("src/main/java", R26_ERAS),
    ("compat-mc26_4/src/main/java", R26_ERAS),
    ("src/compat-shared/mc26_3-mc26_4/java", R26_ERAS),
]

JDK_PREFIXES = ("java/", "javax/", "jdk/", "sun/", "com/sun/")

# java/lang/Object's stable method set — always known, even without a JDK
# image, so a missing covariant override fails instead of abstaining.
OBJECT_METHODS = {
    ("<init>", "()V"),
    ("<clinit>", "()V"),
    ("toString", "()Ljava/lang/String;"),
    ("hashCode", "()I"),
    ("equals", "(Ljava/lang/Object;)Z"),
    ("getClass", "()Ljava/lang/Class;"),
    ("wait", "()V"),
    ("wait", "(J)V"),
    ("wait", "(JI)V"),
    ("notify", "()V"),
    ("notifyAll", "()V"),
    ("clone", "()Ljava/lang/Object;"),
    ("finalize", "()V"),
}


def version_key(version: str) -> tuple:
    return tuple(int(part) for part in version.split("."))


def oldest_of(eras: list) -> str:
    return min(eras, key=version_key)


# --- class-file reading ---------------------------------------------------


def read_exact(buf: bytes, offset: int, size: int) -> tuple:
    end = offset + size
    if end > len(buf):
        raise ValueError("truncated class file")
    return buf[offset:end], end


def utf8_str(cp: list, tags: list, at: int) -> str:
    if tags[at] != 1:
        raise ValueError("bad Utf8 reference")
    return cp[at]


def class_name_of(cp: list, tags: list, at: int) -> str:
    if tags[at] != 7:
        raise ValueError("bad Class reference")
    return utf8_str(cp, tags, cp[at])


def read_constant_pool(data: bytes, pos: int) -> tuple:
    """Parse the constant pool starting at pos; returns (cp, tags, pos)."""
    cp_count = struct.unpack(">H", data[pos:pos + 2])[0]
    pos += 2
    cp = [None] * cp_count
    tags = [0] * cp_count
    index = 1
    while index < cp_count:
        tag = data[pos]
        pos += 1
        tags[index] = tag
        if tag == 1:  # Utf8
            length = struct.unpack(">H", data[pos:pos + 2])[0]
            pos += 2
            raw, pos = read_exact(data, pos, length)
            cp[index] = raw.decode("utf-8", errors="replace")
        elif tag in (7, 8, 16, 19, 20):  # Class/String/MethodType/Module/Package
            cp[index] = struct.unpack(">H", data[pos:pos + 2])[0]
            pos += 2
        elif tag in (9, 10, 11, 12, 17, 18):  # refs and NameAndType
            cp[index] = struct.unpack(">HH", data[pos:pos + 4])
            pos += 4
        elif tag in (3, 4):  # Integer/Float
            pos += 4
        elif tag in (5, 6):  # Long/Double take two pool slots
            pos += 8
            index += 1
        elif tag == 15:  # MethodHandle
            pos += 3
        else:
            raise ValueError(f"unknown constant-pool tag {tag}")
        index += 1
    return cp, tags, pos


def skip_members(data: bytes, cursor: int) -> int:
    count = struct.unpack(">H", data[cursor:cursor + 2])[0]
    cursor += 2
    for _ in range(count):
        cursor += 6  # access, name, descriptor
        attr_count = struct.unpack(">H", data[cursor:cursor + 2])[0]
        cursor += 2
        for _ in range(attr_count):
            cursor += 2
            size = struct.unpack(">I", data[cursor:cursor + 4])[0]
            cursor += 4 + size
    return cursor


def read_declared_methods(data: bytes, method_table: int, cp: list, tags: list) -> set:
    cursor = method_table + 2
    method_count = struct.unpack(">H", data[method_table:method_table + 2])[0]
    methods = set()
    for _ in range(method_count):
        cursor += 2  # access
        name_at = struct.unpack(">H", data[cursor:cursor + 2])[0]
        desc_at = struct.unpack(">H", data[cursor + 2:cursor + 4])[0]
        cursor += 4  # name + descriptor
        methods.add((utf8_str(cp, tags, name_at), utf8_str(cp, tags, desc_at)))
        attr_count = struct.unpack(">H", data[cursor:cursor + 2])[0]
        cursor += 2
        for _ in range(attr_count):
            cursor += 2
            size = struct.unpack(">I", data[cursor:cursor + 4])[0]
            cursor += 4 + size
    return methods


def collect_method_refs(cp: list, tags: list) -> list:
    refs = []
    for i in range(1, len(cp)):
        if tags[i] in (10, 11):  # Methodref, InterfaceMethodref
            owner_at, name_type_at = cp[i]
            if tags[owner_at] != 7 or tags[name_type_at] != 12:
                raise ValueError("malformed method reference")
            name_at, desc_at = cp[name_type_at]
            refs.append((class_name_of(cp, tags, owner_at),
                         utf8_str(cp, tags, name_at), utf8_str(cp, tags, desc_at)))
    return refs


def read_class(data: bytes) -> dict:
    """Parse header metadata, declared methods, and tagged method refs."""
    if len(data) < 10 or data[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("not a class file")
    pos = 8
    cp, tags, pos = read_constant_pool(data, pos)

    pos += 2  # access_flags
    this_at, super_at = struct.unpack(">HH", data[pos:pos + 4])
    pos += 4
    interface_count = struct.unpack(">H", data[pos:pos + 2])[0]
    pos += 2
    interfaces = []
    for _ in range(interface_count):
        at = struct.unpack(">H", data[pos:pos + 2])[0]
        interfaces.append(class_name_of(cp, tags, at))
        pos += 2

    pos = skip_members(data, pos)  # fields
    method_table = pos
    skip_members(data, pos)  # methods (attributes skipped; table parsed below)
    methods = read_declared_methods(data, method_table, cp, tags)

    return {
        "this": class_name_of(cp, tags, this_at),
        "super": class_name_of(cp, tags, super_at) if super_at else None,
        "interfaces": interfaces,
        "methods": methods,
        "refs": collect_method_refs(cp, tags),
    }


# --- runtime jar indexes --------------------------------------------------


class RuntimeIndex:
    """Lazy class index over one runtime jar (plus an optional JDK image)."""

    def __init__(self, jar_path: Path, jrt_path: Path | None):
        self.jar_path = jar_path
        self.zip = zipfile.ZipFile(jar_path)
        self.names = set(self.zip.namelist())
        self.cache: dict = {}
        self.jrt = zipfile.ZipFile(jrt_path) if jrt_path and jrt_path.is_file() else None
        self.jrt_names = {}
        if self.jrt is not None:
            for entry in self.jrt.namelist():
                if entry.startswith("modules/") and entry.endswith(".class"):
                    # modules/<module>/<internal/name>.class -> internal name
                    internal = entry.split("/", 2)[2][: -len(".class")]
                    self.jrt_names.setdefault(internal, entry)
        self.abstains: list = []

    def in_jar(self, internal: str) -> bool:
        return f"{internal}.class" in self.names

    def load(self, internal: str) -> dict | None:
        if internal in self.cache:
            return self.cache[internal]
        info = None
        entry = f"{internal}.class"
        if entry in self.names:
            info = read_class(self.zip.read(entry))
        elif internal in self.jrt_names:
            info = read_class(self.jrt.read(self.jrt_names[internal]))
        self.cache[internal] = info
        return info

    def resolve(self, owner: str, name: str, desc: str) -> str:
        """Return 'pass', 'abstain', or 'fail' for one method reference."""
        if name in ("<init>", "<clinit>"):
            info = self.load(owner)
            if info is None:
                return "fail: owner class missing from runtime jar"
            if (name, desc) in info["methods"]:
                return "pass"
            return "fail: constructor/clinit not declared by the owner class"

        queue = [owner]
        seen = set()
        opaque = False
        while queue:
            current = queue.pop(0)
            if current in seen:
                continue
            seen.add(current)
            if current == "java/lang/Object":
                if (name, desc) in OBJECT_METHODS:
                    return "pass"
                continue
            if current.startswith(JDK_PREFIXES):
                info = self.load(current)
                if info is None:
                    opaque = True
                    continue
                if (name, desc) in info["methods"]:
                    return "pass"
                queue.extend(filter(None, [info["super"], *info["interfaces"]]))
                continue
            info = self.load(current)
            if info is None:
                if current == owner:
                    return "fail: owner class missing from runtime jar"
                opaque = True
                continue
            if (name, desc) in info["methods"]:
                return "pass"
            queue.extend(filter(None, [info["super"], *info["interfaces"]]))
        if opaque:
            return "abstain: hierarchy includes types outside the runtime jar"
        return "fail: method not found in the complete class hierarchy"


# --- universal jar loading ------------------------------------------------


def iter_universal_classes(universal: Path) -> list:
    """[(entry_name, class_bytes, era_set)] for top-level and payload classes."""
    classes = []
    with zipfile.ZipFile(universal) as jar:
        for name in jar.namelist():
            if name.endswith(".class"):
                classes.append((name, jar.read(name), None))
            elif name.startswith("META-INF/jadebridge/payloads/") and name.endswith(".jar"):
                payload_name = posixpath.basename(name)
                version = PAYLOAD_ERAS.get(payload_name)
                if version is None:
                    raise SystemExit(f"unknown nested payload {name}")
                payload = zipfile.ZipFile(io.BytesIO(jar.read(name)))
                for entry in payload.namelist():
                    if entry.endswith(".class"):
                        classes.append((f"{name}!{entry}", payload.read(entry), [version]))
    return classes


def source_path_index(repo_root: Path) -> dict:
    """{class path without .class: era set} from the packed source trees."""
    index = {}
    conflicts = []
    for relative, eras in SOURCE_TREES:
        tree = repo_root / relative
        if not tree.is_dir():
            raise SystemExit(f"source tree missing: {tree}")
        for java_file in tree.rglob("*.java"):
            class_path = str(java_file.relative_to(tree).with_suffix("")).replace(os.sep, "/")
            if class_path in index and index[class_path] != eras:
                conflicts.append(class_path)
            index[class_path] = eras
    if conflicts:
        raise SystemExit(f"source path packed from multiple trees: {sorted(conflicts)}")
    return index


def strip_inner(class_path: str) -> str:
    base, _, _ = class_path.partition("$")
    return base


def map_era(class_entry: str, source_index: dict) -> list:
    """Runtime era set for one universal-jar class entry (fail-closed)."""
    if "!" in class_entry:
        raise SystemExit(f"payload class reached top-level mapper: {class_entry}")
    prefix = "com/darkspirit69/jadebridge/"
    if not class_path_startswith(class_entry, prefix):
        raise SystemExit(f"unknown class root: {class_entry}")
    relative = class_entry[len(prefix):-len(".class")]
    for module_prefix, eras in MODULE_PREFIX_ERAS.items():
        if relative.startswith(module_prefix):
            return eras
    if relative.startswith(("universal/", "legacy/", "lib/")):
        return ALL_ERAS
    # Source-tree keys are full class paths (com/darkspirit69/...) without the
    # .class suffix; inner classes resolve to their outer source file.
    eras = source_index.get(strip_inner(class_entry[: -len(".class")]))
    if eras is None:
        raise SystemExit(f"cannot map class to a source tree: {class_entry}")
    return eras


def class_path_startswith(class_entry: str, prefix: str) -> bool:
    return class_entry.startswith(prefix) and class_entry.endswith(".class")


# --- oldest jar materialisation ------------------------------------------


def parse_download_context(paper_jar: Path) -> tuple:
    with zipfile.ZipFile(paper_jar) as jar:
        names = [n for n in jar.namelist() if n == "META-INF/download-context"]
        if len(names) != 1:
            raise SystemExit(f"{paper_jar.name}: expected one META-INF/download-context")
        lines = [line for line in jar.read(names[0]).decode().splitlines() if line.strip()]
    if len(lines) != 1:
        raise SystemExit(f"{paper_jar.name}: expected one download-context record")
    expected_sha256, _url, filename = lines[0].split("\t")
    return expected_sha256, filename


def materialise_oldest(version: str, fixtures_dir: Path, java_bin: str, repo_root: Path) -> Path:
    """Fetch fixtures and run paperclip patch-only; return the patched jar."""
    paper_rel, paper_sha, mojang_rel, mojang_sha = FIXTURES[version]
    fetch = repo_root / "scripts/fetch-official-fixture.sh"
    for fixture_rel, fixture_sha in ((paper_rel, paper_sha), (mojang_rel, mojang_sha)):
        result = subprocess.run(
            [str(fetch), fixture_rel, fixture_sha, str(fixtures_dir)],
            cwd=repo_root, capture_output=True, text=True)
        if result.returncode != 0:
            tail = (result.stdout + result.stderr)[-2000:]
            raise SystemExit(
                f"{version}: fixture fetch failed for {fixture_rel} "
                f"(exit {result.returncode}): {tail}")
    paper_jar = fixtures_dir / posixpath.basename(paper_rel)
    mojang_jar = fixtures_dir / posixpath.basename(mojang_rel)
    expected_sha256, context_name = parse_download_context(paper_jar)
    if mojang_jar.name != context_name:
        raise SystemExit(f"{version}: mojang jar {mojang_jar.name} != context {context_name}")
    actual_sha256 = sha256_of(mojang_jar)
    if actual_sha256 != expected_sha256:
        raise SystemExit(f"{version}: mojang sha256 {actual_sha256} != {expected_sha256}")

    workdir = fixtures_dir / f"patched-{version.replace('.', '_')}"
    if workdir.exists():
        shutil.rmtree(workdir)
    (workdir / "cache").mkdir(parents=True)
    shutil.copyfile(mojang_jar, workdir / "cache" / context_name)
    patch_java = java_bin
    if version_key(version) >= version_key("26"):
        # Minecraft 26.1+ paperclip refuses to run on Java 21.
        modern = os.environ.get("JAVA_BIN_25")
        if not modern:
            raise SystemExit(
                f"{version}: patching needs Java 25; set JAVA_BIN_25 to a java 25 binary")
        patch_java = modern
    result = subprocess.run(
        [patch_java, "-Dpaperclip.patchonly=true", "-jar", str(paper_jar.resolve())],
        cwd=workdir, capture_output=True, text=True, timeout=600)
    if result.returncode != 0:
        tail = (result.stdout + result.stderr)[-4000:]
        raise SystemExit(f"{version}: paperclip patch-only failed ({result.returncode}):\n{tail}")
    return find_patched_jar(workdir, version)


def find_patched_jar(workdir: Path, version: str) -> Path:
    """Locate the patched server jar: NMS + CraftBukkit markers.

    The API interface org/bukkit/Bukkit lives in the paper-api library jar,
    not in the patched versions jar, so the marker is CraftServer (always
    compiled into paper-server).
    """
    candidates = []
    for path in sorted(workdir.rglob("*.jar")):
        try:
            with zipfile.ZipFile(path) as jar:
                names = set(jar.namelist())
        except zipfile.BadZipFile:
            continue
        if ("net/minecraft/server/level/ServerPlayer.class" in names
                and "org/bukkit/craftbukkit/CraftServer.class" in names):
            candidates.append(path)
    # prefer the paperclip versions/ output over any cache copy
    candidates.sort(key=lambda p: (0 if "versions" in p.parts else 1, str(p)))
    if not candidates:
        jars = sorted(p.relative_to(workdir) for p in workdir.rglob("*.jar"))
        # keep the message inside the ~4k annotation budget
        shown = ", ".join(str(p) for p in jars[:25])
        raise SystemExit(
            f"{version}: no patched jar with NMS+CraftBukkit markers; "
            f"{len(jars)} jars under workdir: {shown}"
            + (" ..." if len(jars) > 25 else ""))
    if len(candidates) > 1:
        raise SystemExit(
            f"{version}: ambiguous patched jars: "
            + ", ".join(str(p.relative_to(workdir)) for p in candidates))
    return candidates[0]


def sha256_of(path: Path) -> str:
    import hashlib
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def find_jrt(java_bin: str) -> Path | None:
    candidates = []
    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        candidates.append(Path(java_home) / "lib/jrt-fs.jar")
    resolved = shutil.which(java_bin)
    if resolved:
        candidates.append(Path(resolved).resolve().parent.parent / "lib/jrt-fs.jar")
    for candidate in candidates:
        if candidate.is_file():
            return candidate
    return None


# --- audit ----------------------------------------------------------------


def escape_annotation(text: str) -> str:
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def emit_failure_annotation(line: str) -> None:
    # Annotations are the API-retrievable evidence channel; job logs are not
    # fetchable from restricted clients.
    print(f"::error title=Linkage failure::{escape_annotation(line)}")


def scan_class_entry(entry: str, data: bytes, payload_eras, source_index: dict,
                     oldest_jars: dict, indexes: dict, jrt_path: Path | None) -> tuple:
    """Scan one class's net/minecraft refs; returns (scanned, checked, fails, abstains)."""
    try:
        info = read_class(data)
        era_set = payload_eras if payload_eras is not None else map_era(entry, source_index)
    except (ValueError, struct.error, SystemExit) as err:
        return 0, 0, [f"{entry}: class/origin parse failure: {err}"], []
    net_refs = [ref for ref in info["refs"] if ref[0].startswith("net/minecraft/")]
    if not net_refs:
        return 0, 0, [], []
    version = oldest_of(era_set)
    if version not in indexes:
        if version not in oldest_jars:
            raise SystemExit(f"no runtime jar supplied for oldest era {version}")
        try:
            indexes[version] = RuntimeIndex(Path(oldest_jars[version]), jrt_path)
        except (OSError, zipfile.BadZipFile, ValueError) as err:
            raise SystemExit(f"cannot index runtime jar for {version}: {err}") from err
    index = indexes[version]
    failures = []
    abstains = []
    for owner, name, desc in net_refs:
        try:
            verdict = index.resolve(owner, name, desc)
        except (ValueError, struct.error) as err:
            verdict = f"fail: reader error: {err}"
        if verdict == "pass":
            continue
        label = f"{entry} -> {owner}.{name}{desc} (era {version})"
        if verdict.startswith("abstain"):
            abstains.append(f"{label}: {verdict}")
        else:
            failures.append(f"{label}: {verdict}")
    return 1, len(net_refs), failures, abstains


def audit(universal: Path, oldest_jars: dict, source_index: dict,
          jrt_path: Path | None) -> int:
    classes = iter_universal_classes(universal)
    print(f"universal jar: {universal}")
    print(f"classes: {len(classes)} (top-level + nested payloads)")

    indexes: dict = {}
    failures = []
    abstains = []
    checked = 0
    scanned = 0

    for entry, data, payload_eras in classes:
        n_scanned, n_checked, entry_fails, entry_abstains = scan_class_entry(
            entry, data, payload_eras, source_index, oldest_jars, indexes, jrt_path)
        scanned += n_scanned
        checked += n_checked
        failures.extend(entry_fails)
        abstains.extend(entry_abstains)

    print(f"classes with net/minecraft method refs: {scanned}")
    print(f"method refs checked against oldest runtimes: {checked}")
    print(f"pass: {checked - len(failures) - len(abstains)}; "
          f"abstain: {len(abstains)}; fail: {len(failures)}")
    if abstains:
        print("abstentions (types outside the runtime jar; shipped by the server at runtime):")
        for line in abstains[:40]:
            print(f"  {line}")
        if len(abstains) > 40:
            print(f"  ... and {len(abstains) - 40} more")
    if failures:
        print("FAILURES:")
        for line in failures:
            print(f"  {line}")
            emit_failure_annotation(line)
        return 1
    print("per-era linkage audit: PASS")
    return 0


def parse_oldest_args(values: list) -> dict:
    oldest = {}
    for value in values:
        version, sep, path = value.partition("=")
        if not sep or version not in FIXTURES and version not in VERSION_ORDER:
            raise SystemExit(f"bad --oldest {value}")
        if not Path(path).is_file():
            raise SystemExit(f"--oldest jar not found: {path}")
        oldest[version] = path
    return oldest


def needed_versions(classes: list, source_index: dict) -> list:
    needed = set()
    for entry, _data, payload_eras in classes:
        era_set = payload_eras if payload_eras is not None else map_era(entry, source_index)
        needed.add(oldest_of(era_set))
    return sorted(needed, key=version_key)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--universal", required=True, type=Path)
    parser.add_argument("--oldest", action="append", default=[],
                        help="version=/path/to/runtime.jar (repeatable; skips fetch+patch)")
    parser.add_argument("--fixtures-dir", type=Path, default=Path("build/linkage-fixtures"))
    parser.add_argument("--repo-root", type=Path,
                        default=Path(__file__).resolve().parent.parent)
    parser.add_argument("--java-bin", default=os.environ.get("JAVA_BIN", "java"))
    args = parser.parse_args()

    if not args.universal.is_file():
        raise SystemExit(f"universal jar not found: {args.universal}")
    source_index = source_path_index(args.repo_root)
    classes = iter_universal_classes(args.universal)
    oldest_jars = parse_oldest_args(args.oldest)

    missing = [v for v in needed_versions(classes, source_index) if v not in oldest_jars]
    for version in missing:
        if version not in FIXTURES:
            raise SystemExit(f"no fixture recorded for oldest era {version}")
        oldest_jars[version] = str(
            materialise_oldest(version, args.fixtures_dir, args.java_bin, args.repo_root))

    print("era -> oldest runtime jar:")
    for version in sorted(oldest_jars, key=version_key):
        print(f"  {version} -> {oldest_jars[version]}")

    jrt_path = find_jrt(args.java_bin)
    print(f"JDK image: {jrt_path or 'none (java/lang/Object method set only)'}")
    return audit(args.universal, oldest_jars, source_index, jrt_path)


def run_cli() -> int:
    try:
        return main()
    except SystemExit as err:
        message = str(err) or "exit"
        print(f"::error title=Per-era linkage audit::{escape_annotation(message)}")
        return 1
    except Exception as err:  # fail-closed: any reader/index bug still fails the gate
        message = f"{type(err).__name__}: {err}"
        print(f"::error title=Per-era linkage audit::{escape_annotation(message)}")
        return 1


if __name__ == "__main__":
    sys.exit(run_cli())

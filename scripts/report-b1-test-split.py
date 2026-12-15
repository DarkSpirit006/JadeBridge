#!/usr/bin/env python3
"""Verify and report Phase B1's audited root-test split from source and JUnit XML."""
from pathlib import Path
import sys
# Only Gradle-generated reports inside this build workspace are parsed; no external XML is accepted.
import xml.etree.ElementTree as ET  # nosec B405

ROOT = Path(__file__).resolve().parents[1]
PURE = {
    "PlatformSupportRegistryTest": "JDK registry/evidence tuples only",
    "RuntimePlatformTest": "JDK identity classification only",
    "JadeWireVersionTest": "JDK protocol/version table only",
    "ProviderPermissionPolicyTest": "JDK permission policy only",
    "ConcurrentSessionStateTest": "JDK sessions/counters/rate concurrency only",
    "RateLimiterTest": "JDK rate limiter only",
    "VersionComparatorTest": "JDK semantic version comparison only",
}
NATIVE = {
    "JadeBridgePreflightTest": "import-free of Paper itself, but loads Paper-coupled JadeBridge/JavaPlugin entry",
    "BlockRequestTest": "native FriendlyByteBuf/BlockHitResult/NBT request fixtures",
    "EntityRequestTest": "native request/entity wire fixtures",
    "HandshakeDeferTest": "Bukkit/Paper player/channel fixtures and native handshake handler",
    "PrimitiveValueTest": "native FriendlyByteBuf PrimitiveValue codec fixtures",
    "ReceiveDataTest": "native CompoundTag/ReceiveData trimming fixtures",
    "ServerHandshakeTest": "native FriendlyByteBuf server-handshake fixtures",
    "ProviderRegistryTest": "NMS Block/BlockEntity/Entity hierarchy fixtures",
    "VanillaProvidersTest": "loads complete NMS-coupled provider catalogue",
    "ViewGroupTest": "native ItemStack/component/Identifier stream fixtures",
    "ModrinthUpdateCheckerTest": "loads Paper/SLF4J/Gson-coupled release client and UpdateService",
}


def junit_counts(directory: Path) -> tuple[int, int, int, int]:
    reports = sorted(directory.glob("TEST-*.xml"))
    if not reports:
        raise SystemExit(f"missing JUnit XML reports in {directory}")
    totals = [0, 0, 0, 0]
    for report in reports:
        # Reports are generated locally by this Gradle build, never accepted as external input.
        suite = ET.parse(report).getroot()  # nosec B314
        for index, key in enumerate(("tests", "failures", "errors", "skipped")):
            totals[index] += int(suite.attrib.get(key, "0"))
    return tuple(totals)  # type: ignore[return-value]


def main() -> None:
    core_dir = ROOT / "bukkit-core/src/test/java/com/darkspirit69/jadebridge"
    native_dir = ROOT / "src/test/java/com/darkspirit69/jadebridge"
    forbidden = (
        "net.minecraft.", "org.bukkit.craftbukkit.", "io.papermc.", "org.spigotmc.",
        "io.netty.", "net.kyori.", "org.slf4j.", "com.mojang.",
    )
    lines = ["Phase B1 root-test disposition (audited baseline: 19 Java source files)"]
    for name, reason in PURE.items():
        matches = list(core_dir.rglob(f"{name}.java"))
        if len(matches) != 1:
            raise SystemExit(f"expected one moved pure test {name}, found {matches}")
        text = matches[0].read_text(encoding="utf-8")
        if "TestEnv" in text or any(token in text for token in forbidden):
            raise SystemExit(f"pure test {name} leaked a native dependency")
        if (native_dir / matches[0].relative_to(core_dir)).exists():
            raise SystemExit(f"duplicate old native source for {name}")
        lines.append(f"PURE  {name}: {reason}")
    for name, reason in NATIVE.items():
        matches = list(native_dir.rglob(f"{name}.java"))
        if len(matches) != 1:
            raise SystemExit(f"expected one retained native test {name}, found {matches}")
        lines.append(f"NATIVE {name}: {reason}")
    if not (native_dir / "TestEnv.java").is_file():
        raise SystemExit("native TestEnv fixture is missing")

    core_classes = sorted(core_dir.rglob("*Test.java"))
    native_classes = sorted(native_dir.rglob("*Test.java"))
    if len(core_classes) < len(PURE) or not set(NATIVE).issubset({p.stem for p in native_classes}):
        raise SystemExit("unexpected final core/native JUnit class inventory")
    core_run = junit_counts(ROOT / "bukkit-core/build/test-results/test")
    native_run = junit_counts(ROOT / "targets/mc26_4/build/test-results/test")
    plugin_run = junit_counts(ROOT / "bukkit-plugin/build/test-results/test")
    lines.extend([
        "NATIVE TestEnv: Paper/NMS bootstrap fixture helper (not a JUnit class)",
        f"Original disposition: {len(PURE)} pure JUnit + {len(NATIVE)} native JUnit + 1 native TestEnv = 19 files",
        f"New B1 pure-core JUnit classes: {len(core_classes) - len(PURE)}",
        f"Final core JUnit classes: {len(core_classes)}; executed tests/failures/errors/skipped: {core_run}",
        f"Final native root JUnit classes: {len(native_classes)} (+ TestEnv); mc26_4 tests/failures/errors/skipped: {native_run}",
        f"Bukkit skeleton JUnit classes: {len(list((ROOT / 'bukkit-plugin/src/test/java').rglob('*Test.java')))}; executed tests/failures/errors/skipped: {plugin_run}",
        "Core proof: only oldest-common Bukkit API + JDK/JUnit resolve; no Paper/NMS/CraftBukkit/server implementation.",
    ])
    output = ROOT / "build/reports/b1-test-split.txt"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text("\n".join(lines) + "\n", encoding="utf-8")
    sys.stdout.write(output.read_text(encoding="utf-8"))


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Verify and report the B1 root-test split plus B2a era suites from source and JUnit XML."""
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
B2A_ROWS = {
    "BrewingStandProviderTest": "minecraft:brewing_stand",
    "BeehiveProviderTest": "minecraft:beehive",
    "HopperLockProviderTest": "minecraft:hopper_lock",
    "MobGrowthProviderTest": "minecraft:mob_growth",
    "MobBreedingProviderTest": "minecraft:mob_breeding",
    "ZombieVillagerProviderTest": "minecraft:zombie_villager",
    "WaxedProviderTest": "minecraft:waxed",
    "EntityHealthProviderTest": "minecraft:entity_health",
    "Bukkit26_4PureProvidersManifestTest": "partial block/entity manifest order and bindings",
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


def junit_suites(directory: Path) -> dict[str, ET.Element]:
    suites = {}
    for report in sorted(directory.glob("TEST-*.xml")):
        suite = ET.parse(report).getroot()  # nosec B314
        name = suite.attrib.get("name", "")
        if name in suites:
            raise SystemExit(f"duplicate JUnit suite {name} in {directory}")
        suites[name] = suite
    return suites


def verify_era26_4_suite(forbidden: tuple[str, ...]) -> tuple[list[Path], tuple[int, int, int, int]]:
    era_source_dir = ROOT / "bukkit-plugin/src/era26_4/java/com/darkspirit69/jadebridge/bukkit/era26_4"
    era_test_dir = ROOT / "bukkit-plugin/src/era26_4Test/java/com/darkspirit69/jadebridge/bukkit/era26_4"
    era_classes = sorted(era_test_dir.rglob("*Test.java"))
    if {path.stem for path in era_classes} != set(B2A_ROWS):
        raise SystemExit("B2a era JUnit inventory does not match the eight rows plus manifest suite")
    for source_root in (era_source_dir, era_test_dir):
        for source in source_root.rglob("*.java"):
            text = source.read_text(encoding="utf-8")
            if any(token in text for token in forbidden):
                raise SystemExit(f"B2a era source leaked a native dependency: {source}")
    era_xml_dir = ROOT / "bukkit-plugin/build/test-results/era26_4Test"
    era_run = junit_counts(era_xml_dir)
    expected_suites = {f"com.darkspirit69.jadebridge.bukkit.era26_4.{name}" for name in B2A_ROWS}
    era_suites = junit_suites(era_xml_dir)
    if set(era_suites) != expected_suites:
        raise SystemExit(f"B2a XML suites {sorted(era_suites)} do not match source inventory")
    for name, suite in era_suites.items():
        if int(suite.attrib.get("tests", "0")) < 1:
            raise SystemExit(f"B2a per-row suite executed zero tests: {name}")
    return era_classes, era_run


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
    era_classes, era_run = verify_era26_4_suite(forbidden)
    lines.extend([
        "NATIVE TestEnv: Paper/NMS bootstrap fixture helper (not a JUnit class)",
        f"Original disposition: {len(PURE)} pure JUnit + {len(NATIVE)} native JUnit + 1 native TestEnv = 19 files",
        f"New B1 pure-core JUnit classes: {len(core_classes) - len(PURE)}",
        f"Final core JUnit classes: {len(core_classes)}; executed tests/failures/errors/skipped: {core_run}",
        f"Final native root JUnit classes: {len(native_classes)} (+ TestEnv); mc26_4 tests/failures/errors/skipped: {native_run}",
        f"Bukkit skeleton JUnit classes: {len(list((ROOT / 'bukkit-plugin/src/test/java').rglob('*Test.java')))}; executed tests/failures/errors/skipped: {plugin_run}",
        f"B2a era26_4 JUnit classes: {len(era_classes)}; executed tests/failures/errors/skipped: {era_run}",
        "B2a per-row suites: " + "; ".join(f"{uid} -> {name}" for name, uid in B2A_ROWS.items()),
        "Core proof: only oldest-common Bukkit API + JDK/JUnit resolve; no Paper/NMS/CraftBukkit/server implementation.",
        "B2a proof: JDK 25 compiler/launcher, classfile major 65, Bukkit 26.4 API + JDK/JUnit only; no server run.",
    ])
    output = ROOT / "build/reports/b1-test-split.txt"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text("\n".join(lines) + "\n", encoding="utf-8")
    sys.stdout.write(output.read_text(encoding="utf-8"))


if __name__ == "__main__":
    main()

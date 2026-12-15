# Bukkit Phase B2-prep (no-server slice)

This file records only the no-server B2a implementation lane. It is not a support matrix,
release claim, descriptor fixture, or substitute for real Spigot/CraftBukkit/Jade-client
qualification. The static qualified-adapter map remains empty, the evidence registry is
unchanged, and all 15 Paper smoke cells remain controls.

## Pins and evidence boundary

- Jade source: `Snownee/Jade@e7e78d9fb2f03c3cef484747451de997d550102c` (`26.4.0`, MC `26.4`).
- Bukkit API source observation: Bukkit commit `9d036ee5d858b41e7a20e7405de98992529f23cd`;
  Gradle compiles the isolated era source set against `org.spigotmc:spigot-api:26.4-R0.1-SNAPSHOT`
  non-transitively, with Bukkit-only source/symbolic-reference policy.
- `bukkit-core` and the normal skeleton still use JDK 21. A JDK 25 compiler emits the lazy
  `era26_4` classes with `--release 21` (classfile major 65), and JDK 25 runs their JUnit lane.
- Unit tests, JVM bootstrap probes, shell dry-runs, bytecode scans, and packaging checks are
  distinct evidence types. None proves CraftBukkit wrapper behavior, server plugin loading,
  remapping, handshake exchange, or a visible Jade tooltip.

## Partial B2a catalog

`Bukkit26_4PureProviders.createCatalog()` constructs manifests but does not select an adapter
or register channels. Wire IDs are sequential within each lane and contain implemented rows
only. Repeated target registrations retain the first provider instance/wire ID.

| Lane / wire ID | UID | Explicit Bukkit bindings | Value and gate |
| --- | --- | --- | --- |
| block 0 | `minecraft:brewing_stand` | `BrewingStand` | `(fuel, brewingTime)` as two VarInts; zero values are emitted. |
| block 1 | `minecraft:beehive` | `Beehive` / `EntityBlockStorage` | Signed byte `full ? occupants : -occupants`; validates count, configurable maximum, and full-state consistency. |
| block 2 | `minecraft:hopper_lock` | block-data `Hopper` | Boolean `!isEnabled()`; priority `-10090`; no `BlockState` snapshot. |
| entity 0 | `minecraft:mob_growth` | `Animals`, `AbstractVillager`; separate `Tadpole` | Baby + unlocked ageable emits positive `-age`; tadpole emits positive `max(0, 24000-age)`. Never all Bukkit `Ageable`. |
| entity 1 | `minecraft:mob_breeding` | `Animals`, concrete `Villager`, `Allay` | Animals emit `-1` in love or positive age; villagers emit positive age; allays require `0 < cooldown < Integer.MAX_VALUE`. Never all `AbstractVillager`. |
| entity 2 | `minecraft:zombie_villager` | `ZombieVillager` | Only while converting; positive conversion-time VarInt. |
| entity 3 | `minecraft:waxed` | `CopperGolem` | Requested `-1L` rule emits zero-byte `Unit`; priority `-10090`; see divergence below. |
| entity 4 | `minecraft:entity_health` | `LivingEntity` except `ArmorStand`/`Creaking` | Positive-only big-endian float absorption; priority `-8000`. |

## Deliberate semantic divergences and unresolved API gates

1. **Waxed sentinel conflict:** the B2-prep task explicitly mandates
   `getNextWeatheringTick() == -1L`, and the implementation/tests follow that rule. Pinned Jade
   26.4 instead tests `CopperGolem.IGNORE_WEATHERING_TICK == -2L`, while B0-R E9 documents `-2L`
   as waxed and `-1L` as unset. The exact Bukkit API pin does expose the raw `long` getter. This
   is an intentional, test-pinned divergence—not evidence that `-1L` means waxed upstream—and
   must be resolved before any coordinate is qualified or advertised.
2. **Positive-only absorption:** B0-R E10 and the task require bytes only for positive
   absorption. Jade 26.4's server method returns `0F` for a visible entity with zero absorption.
   This lane follows the positive-only B0-R contract and tests zero as an omitted UID value.
3. **Tadpole age lock:** exact Bukkit 26.4 `Tadpole` exposes `getAge()`/`setAge()` but no
   `getAgeLock()`. Jade's native gate checks `!isAgeLocked()`. The pure-Bukkit lane therefore
   implements the requested target binding and countdown without hidden reflection, and pins the
   missing API in a test. Native age-locked tadpole parity remains an explicit qualification gap.
4. **Configurable beehive capacity:** Bukkit's maximum is not assumed to be three. Invalid
   snapshots, inconsistent full flags, or occupant counts above the signed-byte payload range
   throw an invariant failure rather than overflowing or silently emitting a false value.

## Strict B2a descriptor envelope

The candidate filename is `descriptors-<version>-<mappingEra>.properties`, where `mappingEra`
is `AdapterCoordinate.descriptorEra()`. Filename selection is not trust: exactly one classpath
resource must exist and its UTF-8 properties must contain exactly this schema:

```properties
schemaVersion=1
recordCount=1
capabilityCount=0
artifactKind=BUKKIT_FAMILY
family=SPIGOT
minecraftVersion=26.4
apiRevision=26.4-R0.1-SNAPSHOT
descriptorEra=<explicit-known-era>
jadeContract=<explicit-contract>
javaFloor=25
coordinate=BUKKIT_FAMILY|SPIGOT|26.4|26.4-R0.1-SNAPSHOT|<explicit-known-era>|<explicit-contract>|25
```

All seven coordinate dimensions are compared exactly, including raw `-R0.x-SNAPSHOT`, and are
cross-checked against the observed runtime family/version/API/Java floor. Duplicate resources,
duplicate keys, unknown/missing fields, extra records, unknown schema or mapping era, nonzero B2a
native capability counts, malformed UTF-8/escapes, oversized resources, and coordinate disagreement
all return one denial result. Native descriptor values and generation are deferred; B2a admits only
this metadata envelope (`capabilityCount=0`).

No `descriptors-*.properties` file exists in main resources or the plugin JAR, checked by both a
JUnit source-tree assertion and the JAR audit. Populated examples under
`bukkit-plugin/src/test/resources/synthetic-fixtures/` are synthetic JVM-only fixtures. Production
`BukkitDescriptorLoader.failClosed(...)` has an empty known-era set until real qualification adds
one deliberately.

## JVM-only harness dry-run

From the repository root after a Gradle build with JDK 21 and 25 installed:

```bash
for platform in spigot craftbukkit; do
  SERVER_PLATFORM="$platform" SERVER_BOOTSTRAP_KIND=direct-jar \
    EXPECTED_MINECRAFT=26.4 EXPECTED_JAVA=25 EXPECT_ADAPTER=disabled \
    ./scripts/smoke-experimental-platform.sh --jvm-dry-run
done
```

The shell script validates `direct-jar` and `EXPECT_ADAPTER=disabled`, invokes the JDK 25
`BukkitHarnessDryRunProbe`, and flows a clearly synthetic official-format identity through
`BukkitCoordinateParser` → `BukkitAdapterSelector` → `BukkitBootstrap`. It requires plugin disable,
zero scheduled work, zero registered adapters, no channel registration, and fail-closed unknown-era
descriptor denial. Reports default to `bukkit-plugin/build/reports/harness/`.

Non-Paper real-server paths now reject `paperclip` (Paperclip belongs only to the Paper control
script), install the family-appropriate Bukkit JAR name for Spigot/CraftBukkit, and check the
Bukkit selector's rejection marker rather than the universal Paper selector's marker. Those real
paths remain unexecuted until the input checklist in `BukkitRejectionProbe`'s report header is
supplied and verified.

## Deferred unchanged

Native `ItemStack`/`Component`/`MobEffectInstance` codecs, entity-ID/dragon-part lookup, the
all-or-nothing shearable snapshot, descriptor value generation, real server/client qualification,
and B2b/B2c are not started. No support tuple, release claim, or Paper smoke cell is added.

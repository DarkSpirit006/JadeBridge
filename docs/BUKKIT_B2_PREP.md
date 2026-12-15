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
| entity 3 | `minecraft:waxed` | `CopperGolem` | `getNextWeatheringTick() == -2L` emits zero-byte `Unit`; priority `-10090`; resolved note below. |
| entity 4 | `minecraft:entity_health` | `LivingEntity` except `ArmorStand`/`Creaking` | Big-endian `FLOAT(absorption > 0 ? absorption : 0)` for every visible target, including `0F`; priority `-8000`. |

## Resolved upstream alignments and remaining B2 blocker

### Resolved errata

1. **Waxed predicate — resolved to `-2L`:** the original B2-prep instruction to use `-1L` was
   wrong and has been removed from the implementation. At immutable Jade commit
   [`e7e78d9fb2f03c3cef484747451de997d550102c`](https://github.com/Snownee/Jade/tree/e7e78d9fb2f03c3cef484747451de997d550102c),
   [`WaxedProvider.java:119-126`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/WaxedProvider.java#L119-L126)
   returns `Unit.INSTANCE` exactly when `golem.nextWeatheringTick == CopperGolem.IGNORE_WEATHERING_TICK`
   (line 121), encoded by `Unit.STREAM_CODEC`. The immutable 26.4-era Paper source pin already used
   by B0-R, [`a9c57203d755e7d713cc5d3026f01a9526d9bfca` `CopperGolem.java.patch:7-10`](https://github.com/PaperMC/Paper/blob/a9c57203d755e7d713cc5d3026f01a9526d9bfca/paper-server/patches/sources/net/minecraft/world/entity/animal/golem/CopperGolem.java.patch#L7-L10),
   preserves the native values `IGNORE_WEATHERING_TICK = -2L` and `UNSET_WEATHERING_TICK = -1L`.
   `WaxedProvider` now compares directly with `-2L`; tests pin `-2L` → zero-byte `Unit`, the `-1L`
   unset value and surrounding/long-boundary ticks → no value, and the upstream priority `-10090`.
2. **Health zero emission — resolved to pinned Jade:** the earlier positive-only interpretation
   did not match the implementation. Jade registers the server row for `LivingEntity` at
   [`VanillaPlugin.java:151`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/VanillaPlugin.java#L151).
   Its request gate delegates to `isHealthVisible` at
   [`EntityHealthAndArmorProvider.java:42-45`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/EntityHealthAndArmorProvider.java#L42-L45),
   and [lines 57-58](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/EntityHealthAndArmorProvider.java#L57-L58)
   exclude exactly `ArmorStand` and `Creaking`. For every visible target,
   [lines 31-39](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/EntityHealthAndArmorProvider.java#L31-L39)
   return `absorption > 0 ? absorption : 0` with `ByteBufCodecs.FLOAT`—never an omitted zero value.
   The Bukkit row now uses that same gate and narrowed-float ternary. Literal tests cover positive
   floats, visible `0.0`/negative zero/negative values as `00 00 00 00`, and excluded types with
   zero absorption reads; priority remains `-8000` (line 54). Existing fail-closed guards for
   non-finite/overflowing doubles remain unchanged outside Bukkit's finite, non-negative, capped
   value contract (`Damageable.java:54-72` at the same Bukkit pin).

### Retained defensive invariant (not an upstream divergence)

**Configurable beehive capacity:** Bukkit's maximum is not assumed to be three. Invalid snapshots,
inconsistent full flags, or occupant counts above the signed-byte payload range throw an invariant
failure rather than overflowing or silently emitting a false value.

### Remaining blocker: tadpole age-lock real-server observation

**Exact upstream gate versus Bukkit API.** Jade's native server gate is explicit at
[`MobGrowthProvider.java:39-46`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobGrowthProvider.java#L39-L46):
for a `Tadpole`, line 44 returns `!tadpole.isAgeLocked()`. Its value method emits only a positive
`getTicksLeftUntilAdult()` countdown ([lines 28-35](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobGrowthProvider.java#L28-L35)).
Official Bukkit commit
[`9d036ee5d858b41e7a20e7405de98992529f23cd`](https://hub.spigotmc.org/stash/projects/SPIGOT/repos/bukkit/commits/9d036ee5d858b41e7a20e7405de98992529f23cd),
`src/main/java/org/bukkit/entity/Tadpole.java:6-20`, declares only `getAge()` and `setAge()`; it
has no `getAgeLock()`/`setAgeLock()` (Paper's extended API is not an official Bukkit compile input).

**Why no reflection is used.** B2a is a pure-Bukkit batch and the native descriptor/capability
spine is deliberately deferred. Reflecting into a mapped tadpole field/method would turn this row
into an ungenerated, era-specific native capability, violate the finite exact-descriptor policy,
and risk guessing across Spigot/CraftBukkit mapping layouts. The row therefore keeps the explicit
Bukkit `Tadpole` binding and `max(0, 24000 - getAge())` value, with no code change in this erratum.

**Specific observation required to close the gap.** Pinned native patch context shows both synced
`AGE_LOCKED` entity data and a candidate vanilla interaction—using a golden dandelion toggles the
lock through `AgeableMob.setAgeLocked`—at Paper `a9c57203…`
[`Tadpole.java.patch:3-22`](https://github.com/PaperMC/Paper/blob/a9c57203d755e7d713cc5d3026f01a9526d9bfca/paper-server/patches/sources/net/minecraft/world/entity/animal/frog/Tadpole.java.patch#L3-L22).
This is a source lead, not runtime evidence. On **each exact Spigot and CraftBukkit 26.4 fixture**,
with the matching Jade 26.4 client, B2 must:

- create a tadpole through ordinary vanilla play, record the normal remaining-growth tooltip, then
  use a golden dandelion through that vanilla path and record whether an age-locked tadpole is
  actually reachable on the unmodified server build (recording item consumption/particles and the
  before/after tooltip, without production reflection);
- compare a locked tadpole against an unlocked control and the native Jade gate: upstream requests
  no growth value when locked, whereas this pure-Bukkit row currently requests and may emit a
  positive countdown. Record that server-response/wire difference explicitly; and
- record the **visible** result. Jade's own client checks `tadpole.isAgeLocked()` at
  [`MobGrowthProvider.java:63-75`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobGrowthProvider.java#L63-L75)
  and renders `jade.mobgrowth.paused` before reading server countdown bytes. A real divergence would
  be native/reference **paused** versus Bukkit-lane **remaining-time countdown**; because of that
  client-side branch, a matching client may instead show **paused for both**, masking the extra
  server payload. B2 must capture which outcome occurs on both families rather than assuming either.
  Only those recorded reachability, wire, and visible-tooltip observations close this final B2a gap.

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

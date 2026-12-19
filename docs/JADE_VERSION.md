# Multi-Target Jade & Paper Compatibility

The catalogue records Minecraft 1.21, 1.21.1, 1.21.3–1.21.11, and 26.1.2–26.4, but only the
four 26.x targets are currently Gradle projects. The 1.21 rows are protocol research metadata, not
implemented builds. Each 26.x target currently compiles independently against its Paperweight
Userdev bundle; this is not a single-JAR architecture or a runtime compatibility claim.

## Target catalogue (`gradle/targets.gradle`)

| Target ID | Minecraft | Paper Dev Bundle metadata | Jade reference / protocol | Java | Build status |
| --- | --- | --- | --- | --- | --- |
| `mc1_21` | `1.21` | `1.21-R0.1-SNAPSHOT` | Jade 15.1.5 / legacy ping v1 | 21  | Catalogue only; no adapter/build |
| `mc1_21_1` | `1.21.1` | `1.21.1-R0.1-SNAPSHOT` | Jade 15.8–15.11 / legacy ping v1 | 21  | Catalogue only; no adapter/build |
| `mc1_21_3` | `1.21.3` | `1.21.3-R0.1-SNAPSHOT` | Jade 16.0.4 / legacy ping v1 | 21  | Catalogue only; no adapter/build |
| `mc1_21_4` | `1.21.4` | `1.21.4-R0.1-SNAPSHOT` | Jade 17.x / protocol 7 | 21  | Catalogue only; no adapter/build |
| `mc1_21_5` | `1.21.5` | `1.21.5-R0.1-SNAPSHOT` | Jade 18.x / protocol 7 | 21  | Catalogue only; no adapter/build |
| `mc1_21_6` | `1.21.6` | `1.21.6-R0.1-SNAPSHOT` | Jade 19.3.x / protocol 8 | 21  | Catalogue only; no adapter/build |
| `mc1_21_7` | `1.21.7` | `1.21.7-R0.1-SNAPSHOT` | Jade 19.3.x / protocol 8 | 21  | Catalogue only; no adapter/build |
| `mc1_21_8` | `1.21.8` | `1.21.8-R0.1-SNAPSHOT` | Jade 19.3.x / protocol 8 | 21  | Catalogue only; no adapter/build |
| `mc1_21_9` | `1.21.9` | `1.21.9-R0.1-SNAPSHOT` | Jade 20.1.x / protocol 9 | 21  | Catalogue only; no adapter/build |
| `mc1_21_10` | `1.21.10` | `1.21.10-R0.1-SNAPSHOT` | Jade 20.1.x / protocol 9 | 21  | Catalogue only; no adapter/build |
| `mc1_21_11` | `1.21.11` | `1.21.11-R0.1-SNAPSHOT` | Jade 21.1.x / protocol 9 | 21  | Catalogue only; no adapter/build |
| `mc26_1_2` | `26.1.2` | `26.1.2.build.74-stable` | Jade 26.1.x / protocol 9 | 25  | Configured separate target JAR; latest PR CI build/test pass, runtime untested |
| `mc26_2` | `26.2` | `26.2.build.135-stable` | Jade 26.2.x / protocol 9 | 25  | Configured separate target JAR; latest PR CI build/test pass, runtime untested |
| `mc26_3` | `26.3` | `26.3.build.273-stable` | Jade 26.3.x / protocol 9 | 25  | Configured separate target JAR; latest PR CI build/test pass, runtime untested |
| `mc26_4` | `26.4` | `26.4.build.58-alpha` | Jade 26.4.x / protocol 9 | 25  | Configured separate target JAR; latest PR CI build/test pass, runtime untested |

> Note on `26.1.x` patch versions: Paper's `apiVersioning.json` defines distinct `currentApiVersion`
> strings for patch releases (`"26.1.1"` vs `"26.1.2"`), and Paper has no `26.1` (`.0`) release.
> Target `mc26_1_2` therefore sets `api-version: '26.1.2'` and targets exact Minecraft `26.1.2`.

## How this was verified

- PaperMC Maven (`repo.papermc.io`) and Paper Fill v3 (`fill.papermc.io/v3/projects/paper`) were
  queried to verify exact dev-bundle coordinates, channels, Java 25 classfile requirements, and
  `apiVersioning.json` `currentApiVersion` values for `26.1.2`, `26.2`, `26.3` and `26.4`.
- Upstream `Snownee/Jade` branches `26.1-fabric`, `26.2-fabric`, `26.3-fabric` and `26.4-fabric`
  were diffed across `network/`, `impl/`, `addon/` and `util/`:
  - `Jade.PROTOCOL_VERSION` is `"9"` on all four branches.
  - Packet layouts (`ClientHandshakePacket`, `ServerHandshakePacket`, `RequestBlockPacket`,
    `RequestEntityPacket`, `ReceiveDataPacket`) are wire-identical across all four targets.
  - On `26.1.2` and `26.2`, `BlockHitResult` is serialized via `FriendlyByteBuf::writeBlockHitResult`
    / `readBlockHitResult`; on `26.3` and `26.4`, Mojang extracted that exact wire format into
    `BlockHitResult.STREAM_CODEC`.
- PR #6’s first Build check failed during root-project evaluation because Groovy could not resolve
  the Kotlin companion property `MOJANG_PRODUCTION`; the build script now calls the generated getter.
- An intermediate CI run reached `mc26_1_2:test` and exposed two handshake tests that assumed a
  Bukkit server existed. Protocol selection now uses the target version directly, and the latest CI
  run passes all four configured target suites.
- The initial PR build graph included 11 1.21 metadata rows as projects with placeholder target
  directories. They would have compiled the shared latest source tree against older APIs; they now
  remain metadata-only and are excluded from the Gradle project graph.
- Latest PR CI passes all four 26.x targets’ build/test and server-class artifact scan. No live runtime
  compatibility has been tested.
- No local Gradle build or JUnit run was possible: the environment has Java runtimes but no `javac`,
  and the wrapper cannot download Gradle from `services.gradle.org` here. CI is the current build/test
  evidence; no server runtime tests are implied.

## Version-specific server differences in existing 26.x `PlatformCompat`

Each target subproject supplies a small `com.darkspirit69.jadebridge.compat.PlatformCompat` class:

1. **`BlockHitResult` buffer helpers**:
   - `mc26_1_2`, `mc26_2`: `FriendlyByteBuf.readBlockHitResult()` / `writeBlockHitResult(hit)`.
   - `mc26_3`, `mc26_4`: `BlockHitResult.STREAM_CODEC.decode(buf)` / `encode(buf, hit)`.
2. **Loot table shearable-block introspection (`ShearableBlocks`)**:
   - `mc26_1_2`: `net.minecraft.advancements.criterion.ItemPredicate`, `List<LootItemCondition> conditions`
     on pools and entries, `List<LootItemCondition> terms` on `AnyOfCondition`, and
     `Either<ResourceKey<LootTable>, LootTable> contents` on `NestedLootTable`.
   - `mc26_2`: `net.minecraft.advancements.predicates.ItemPredicate`, entry-level `List<LootItemCondition> conditions`
     (matching Jade 26.2's `LootTableMineableCollector`), and `Either` `NestedLootTable.contents`.
   - `mc26_3`, `mc26_4`: `Optional<Holder<LootItemCondition>> condition` on pools and entries,
     `HolderSet<LootItemCondition> terms`, and `HolderSet<LootTable> value` on `NestedLootTable`.
3. **Jade vanilla provider differences**:
   - `minecraft:mob_breeding` on `Villager`: enabled on `26.2`, `26.3` and `26.4`; absent in Jade `26.1.x` (`mc26_1_2`).
   - `minecraft:villager_restock`: registered on `26.3` and `26.4` (added in Jade 26.3); omitted on `26.1.2` and `26.2`.
   - `minecraft:mob_spawner.cooldown` (`TrialSpawnerProvider`): gated on `TrialSpawnerState.COOLDOWN` in `26.3` and `26.4`;
     sent whenever `canSpawnInLevel && gameTime < cooldownEndsAt` in `26.1.2` and `26.2` (matching Jade 26.1/26.2 clients,
     whose `decodeFromData(...).orElse(0)` renders `0s` when absent).

## Artifact & Modrinth versioning

- **JAR filename**: `JadeBridge-<PLUGIN_VERSION>-mc<MINECRAFT_VERSION>.jar`
- **`paper-plugin.yml` `version`**: `<PLUGIN_VERSION>` (`MAJOR.MINOR.PATCH`)
- **Modrinth `version_number`**: `<PLUGIN_VERSION>+mc<MINECRAFT_VERSION>` with exact single-element
  `game_versions` (`["26.1.2"]`, `["26.2"]`, `["26.3"]`, `["26.4"]`) and `version_type: "release"`.

## Register/handshake ordering

The Jade client can get its `jade:client_handshake` to the server before its
`minecraft:register` — sent right after the vanilla join — does. Bukkit
silently drops plugin messages to channels the receiving player has not
registered, and Jade never retries its handshake, so an eager reply would be
lost. JadeBridge sends the reply immediately when the channel is already
registered, holds it until registration otherwise, and drops held replies on
disconnect. See [JADE_PROTOCOL.md](JADE_PROTOCOL.md).

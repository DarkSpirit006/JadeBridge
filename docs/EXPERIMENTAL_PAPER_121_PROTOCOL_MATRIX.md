# Experimental Paper 1.21.x adapter/protocol matrix

This is an implementation/evidence matrix for the combined experimental universal JAR. It is not a compatibility promise for normal releases and is not evidence of Jade-client rendering.

| Minecraft target | Paper server fixture | Jade source/version anchor | Wire layout implemented |
|---|---|---|---|
| 1.21.0 | `paper-1.21-130.jar` | Jade 15.1.5, `ea835b1e6c43a041966af897d98ae202a39eee42` | `server_ping_v1`; config JSON + live loot-table-derived shearable block registry IDs; block/entity sync data without provider-index suffix |
| 1.21.1 | `paper-1.21.1-133.jar` | Jade 15.11.1 (existing adapter) | `server_ping_v1` with provider IDs; legacy request layouts |
| 1.21.3 | `paper-1.21.3-83.jar` | Jade 16.0.4 (existing adapter) | `server_ping_v1` with provider IDs; legacy request layouts |
| 1.21.4 | `paper-1.21.4-232.jar` | Jade 17.2.2, `99bb9b90ff8f0b26bdf026aa83fda467b1338d7b` | `server_handshake`; config, shearable list, provider IDs; no request sync-data NBT tail |
| 1.21.5 | `paper-1.21.5-114.jar` | Jade 18.2.0, `d2531d356993274a05250fa9cf89d55c1c84928d` | Same handshake/request shape as 1.21.4 |
| 1.21.6 | `paper-1.21.6-48.jar` | Jade 19.0.1, `20facf3c3ab60e45fa7ee19d6dd0a38756c61025` | Handshake 8; list of `MobEffectInstance` values |
| 1.21.7 | `paper-1.21.7-32.jar` | Jade 19.1.1, `c5877db55ba68a649236b7d25677d85e7124c4c1`; tag publishes for Minecraft 1.21.6/7/8 | Handshake 8; list of `MobEffectInstance` values |
| 1.21.8 | `paper-1.21.8-60.jar` | Jade 19.3.2, `4f1cedf877cf35e82ae86efd6d682a10a524da60` | Handshake 8; each effect is `MobEffectInstance` + `updateTime` + `addTime` (Jade 19.2.0+ shape) |
| 1.21.9 | `paper-1.21.9-59.jar` | Jade 20.1.0, `185ebe30c91130bc8e4e2a644b7a8fd092d9ef88` | Handshake/provider IDs; block/entity sync data includes a `CompoundTag` before provider indices |
| 1.21.10 | `paper-1.21.10-130.jar` | Jade 20.x protocol line; exact 1.21.10 client artifact still needed for client validation | Same NBT-bearing request shape as 1.21.9 |
| 1.21.11 | `paper-1.21.11-133.jar` | Jade 21.1.6, `31563859c116507babfe2824fe34979a597cab5b` | Same NBT-bearing request shape; upstream identifier type rename does not alter encoded identifier strings |

The 1.21.0 Jade 15.1.5 collector follows Jade's `HarvestToolProvider.tagsUpdated` path but obtains Paper's datapack-backed loot tables from `MinecraftServer.reloadableRegistries().getLootTable(ResourceKey)`. The ordinary `MinecraftServer.registryAccess()`/`ServerLevel.registryAccess()` view contains the base registries and does not include `minecraft:loot_table`; using it throws on `registryOrThrow(Registries.LOOT_TABLE)`. Collection runs during adapter enable after server resources load and is recomputed on `ServerResourcesReloadedEvent`. A missing known stone loot table fails the collection rather than downgrading to an empty shearable list.

The 1.21.4–1.21.8 adapters are separate compile targets because Paper/NMS signatures are verified per target bundle; they share the protocol codec era only where the pinned Jade sources have matching request/handshake shapes. The 1.21.9–1.21.11 modules use separate decoders for the NBT-bearing sync-data era.

The 1.21.7 target uses `fabric-19.1.1` (`c5877db55ba68a649236b7d25677d85e7124c4c1`): upstream `gradle.properties:6-12` declares `supported_version=1.21.6/7/8`, and `build.gradle:145-152` publishes `1.21.8`, `1.21.6`, and `1.21.7`. By contrast, `fabric-19.0.1` (`20facf3c3ab60e45fa7ee19d6dd0a38756c61025`) publishes only its `1.21.6` archive target. The two tags' block/entity request sources, `VanillaPlugin` provider registration order, status-effect/growth providers, and handshake/receive-data packet codecs are byte-identical; correcting the adapter's copied `19.0.1` labels to `19.1.1` is therefore metadata reconciliation only, with no wire-layout or provider-index change.

## Implemented provider subset

The legacy-era adapters advertise and serve the provider subset represented in their code: block object name, entity mob growth, and visible potion effects. The 1.21.0 protocol has no provider-ID list; it emits the Jade 15.1.5 data keys for the subset handled by the adapter. On 1.21.8, Jade 19.3.2 adds `updateTime` and `addTime` to each effect value; vanilla Paper lacks Jade's mixin-maintained timestamps, so this adapter tracks visible effects on requests and infers updates from extensions and amplifier changes using wall-clock milliseconds, matching Jade's timestamp units. `addTime` is the first request-observed time for an effect, not necessarily its true application time; a removal and reapplication entirely between requests is also undetectable. Player disconnect and adapter shutdown clear tracked state. Because Paper does not expose Jade's exact effect-update callbacks, timestamp parity and client presentation remain unverified. This is not the full Jade vanilla provider catalog. Remaining provider coverage and all client-visible behavior require client tests.

## Evidence boundaries

On PR #6 commit `ebdf387`, Build run [49316646429](https://github.com/DarkSpirit006/JadeBridge/actions/runs/49316646429) passed Gradle build/tests, experimental-JAR checks, and all 15 real-Paper smoke cases. The pinned Paper fixtures are recorded in `.github/workflows/build.yml`; all smoke cells use the same combined-JAR SHA-256 `12120beaf4a45029c3259d10b1208fe46f885bfe6e15c1ba9e96de935407a626`. The smoke script checks plugin selection/registration and clean adapter/server shutdown. It does not run a Jade client. Per-target manual client evidence and expected data are tracked in [`JADE_CLIENT_VALIDATION.md`](JADE_CLIENT_VALIDATION.md).

The run on `dfd02f5` failed at compile because a reflection helper still needed `java.lang.reflect.Method`; that import was restored in `1ce4449`. Commit `08b4606` then exposed missing bootstrap classes on adapter test runtime classpaths; `6ba6822` fixed those dependencies, and the subsequent full CI run passed. `gh run view --log` currently returns `EOF` from GitHub's log receiver. The workflow failure path prints target metadata and a 160-line server-log tail into the failing CI step and job summary, so a smoke failure remains copyable from the Actions page even if artifact downloads fail.

No Jade client was installed in these smoke tests. They do not prove a client receives a handshake, sends block/entity requests, decodes responses, or renders tooltips. The adapters advertise and serve only the provider subset present in their implementation; they are not full Jade provider parity. No Purpur, Folia, Spigot, or CraftBukkit server was tested. The four normal release artifacts and release workflow remain separate and unchanged; this matrix does not qualify the experimental artifact as a 1.2.0 release.

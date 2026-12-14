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
| 1.21.7 | `paper-1.21.7-32.jar` | Jade 19.1.1; tag supports Minecraft 1.21.6/7/8 | Handshake 8; list of `MobEffectInstance` values |
| 1.21.8 | `paper-1.21.8-60.jar` | Jade 19.3.2, `4f1cedf877cf35e82ae86efd6d682a10a524da60` | Handshake 8; each effect is `MobEffectInstance` + `updateTime` + `addTime` (Jade 19.2.0+ shape) |
| 1.21.9 | `paper-1.21.9-59.jar` | Jade 20.1.0, `185ebe30c91130bc8e4e2a644b7a8fd092d9ef88` | Handshake/provider IDs; block/entity sync data includes a `CompoundTag` before provider indices |
| 1.21.10 | `paper-1.21.10-130.jar` | Jade 20.x protocol line; exact 1.21.10 client artifact still needed for client validation | Same NBT-bearing request shape as 1.21.9 |
| 1.21.11 | `paper-1.21.11-133.jar` | Jade 21.1.6, `31563859c116507babfe2824fe34979a597cab5b` | Same NBT-bearing request shape; upstream identifier type rename does not alter encoded identifier strings |

The 1.21.4–1.21.8 adapters are separate compile targets because Paper/NMS signatures are verified per target bundle; they share the protocol codec era only where the pinned Jade sources have matching request/handshake shapes. The 1.21.9–1.21.11 modules use separate decoders for the NBT-bearing sync-data era.

## Implemented provider subset

The legacy-era adapters advertise and serve the provider subset represented in their code: block object name, entity mob growth, and visible potion effects. The 1.21.0 protocol has no provider-ID list; it emits the Jade 15.1.5 data keys for the subset handled by the adapter. On 1.21.8, Jade 19.3.2 adds `updateTime` and `addTime` to each effect value; vanilla Paper lacks Jade's mixin-maintained timestamps, so this adapter tracks visible effects on requests and infers updates from extensions and amplifier changes using wall-clock milliseconds, matching Jade's timestamp units. `addTime` is the first request-observed time for an effect, not necessarily its true application time; a removal and reapplication entirely between requests is also undetectable. Player disconnect and adapter shutdown clear tracked state. Because Paper does not expose Jade's exact effect-update callbacks, timestamp parity and client presentation remain unverified. This is not the full Jade vanilla provider catalog. Remaining provider coverage and all client-visible behavior require client tests.

## Evidence boundaries

PR Build run [49274858675](https://github.com/DarkSpirit006/JadeBridge/actions/runs/49274858675), for commit `9418c12`, passed the Gradle build/tests, experimental-JAR checks, and all 15 real-Paper smoke cases in the current workflow. Coverage includes 1.21.0, 1.21.1, 1.21.3–1.21.11, and 26.1.2/26.2/26.3/26.4. The test JARs are exact pinned Paper fixtures recorded in `.github/workflows/build.yml`; the same `JadeBridge-experimental-universal.jar` is tested across them. This verifies compilation/tests, class packaging, plugin selection/registration and clean shutdown. Run [49280223252](https://github.com/DarkSpirit006/JadeBridge/actions/runs/49280223252) on `f29e526` passed build/artifact steps but failed real-Paper smoke; log and artifact downloads returned `EOF`. After adding failure-tail output, run [49282837370](https://github.com/DarkSpirit006/JadeBridge/actions/runs/49282837370) on `dcc7588` again passed build/artifact steps but failed real-Paper smoke. The failure logs and smoke artifact still cannot be retrieved from this environment (`results-receiver.actions.githubusercontent.com` / artifact blob download returned `EOF`), so the actual cause and failing matrix target remain unknown. The updated workflow prints a 160-line server log tail and metadata to the failed-step output and job summary, but those outputs are also not accessible through the current API route here.

No Jade client was installed in these smoke tests. They do not prove a client receives a handshake, sends block/entity requests, decodes responses, or renders tooltips. The adapters advertise and serve only the provider subset present in their implementation; they are not full Jade provider parity. No Purpur, Folia, Spigot, or CraftBukkit server was tested. The four normal release artifacts and release workflow remain separate and unchanged; this matrix does not qualify the experimental artifact as a 1.2.0 release.

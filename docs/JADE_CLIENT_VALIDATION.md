# Jade client integration validation plan

## Evidence boundary

The CI run on PR #6 at `1ce4449` compiled/tests the protocol adapters and performed Paper startup/activation/shutdown smoke tests on the 15 targets below. It did **not** run a Jade client. Therefore, for every target, build and Paper lifecycle are evidence-backed, while client handshake, live block request, live entity request, and visible tooltip remain **not tested**. Unit tests for byte layouts and request policy are not client interoperability evidence.

The latest Paper smoke artifact (PR Build 49316646429, commit `ebdf387`) has SHA-256 `12120beaf4a45029c3259d10b1208fe46f885bfe6e15c1ba9e96de935407a626`. Keep the exact hash for the artifact used in any client test report; if the JAR changes, rerun the entire selected matrix with the replacement hash.

## Automated test coverage in the repository

The target-specific Gradle tests are source-level protocol/provider tests, not real network/client tests. Every 1.21 module from `compat-mc1_21_1` through `compat-mc1_21_11` has request and response codec tests, a handshake/session registry test, an entity provider policy test, and a request policy test. These exercise valid fields, truncation/trailing/oversized/unknown/duplicate provider input, advertised provider order, and deterministic admission/range/session rules. The boundary cases include malformed payloads, missing handshake/channel state, separate block/entity rate windows, unloaded targets (policy rejects without a chunk-load call), reach, disconnect/reconnect cleanup, and provider permissions where applicable. Public mob-growth/effect providers intentionally remain public, matching the pinned Jade provider metadata.

`compat-mc1_21_0` uses Jade 15.1.5's no-provider-index request shape and now has standalone response-codec tests for legacy top-level block/entity NBT fields, in addition to request, handshake, collector, and admission-policy tests. Its selected providers do not declare a permission gate. The 26.x target projects compile the shared root protocol/provider suites against each target; these cover handshake, request parsing, response trimming, provider registration, storage encoding, visibility, rate/session policy, and the shared positive/negative gamemaster permission decision used by both debug loot-table providers. The permission test exercises the common decision seam, not a live NMS `ServerPlayer`/permission set. These tests also do not assert an actual Paper event invokes the codec, a Jade client accepts the packet, or a tooltip renders.

## Capability and manual profile by Jade protocol era

The selected provider set is intentionally small on historical adapters. Provider IDs not listed below are not advertised by those adapters and should be treated as unsupported server-provided data; this is not full Jade provider parity.

| Paper target / matching Jade profile | Handshake and request era | Providers JadeBridge advertises/answers | Representative expected wire value and tooltip data |
|---|---|---|---|
| 1.21.0 / Jade 15.1.5 | `server_ping_v1`; legacy block request has no provider-index suffix | Legacy block name; entity growth; visible potion effects | Block NBT has top-level `given_name`; entity NBT has `GrowingTime` (ticks) and/or `mob_effects` list. Renamed chest should show its custom name; baby cow should show remaining growth; visible effect should show its type and remaining duration. |
| 1.21.1 / Jade 15.11.1 | `server_ping_v1`; byte-array stream providers | `jade:object_name`; `minecraft:mob_growth`; `minecraft:potion_effects` | Object-name component bytes; growth VarInt ticks; potion-effect list. Expected visible data as above. |
| 1.21.3 / Jade 16.0.4 | `server_ping_v1` with primitive config map and provider IDs | Same three providers | Same three values; also validates Jade 16 ping/provider ordering. |
| 1.21.4 / Jade 17.2.2 | server handshake protocol 7 | Same three providers | Same values using protocol-7 handshake and legacy request layout. |
| 1.21.5 / Jade 18.2.0 | server handshake protocol 7; 1.21.5 block-entity provider registration era | Same three providers | Same values; custom name on a renamed chest and baby entity/effect data. |
| 1.21.6 / Jade 19.0.1; 1.21.7 / Jade 19.1.1 | server handshake protocol 8 | Same three providers | Potion effect stream is a list of `MobEffectInstance` values (no `addTime`/`updateTime` fields in these Jade versions). |
| 1.21.8 / Jade 19.3.2 | server handshake protocol 8 | Same three providers | Each potion effect has a `MobEffectInstance`, `updateTime`, and `addTime`; Paper timestamps are request-observed approximations, not Jade callback-equivalent timestamps. |
| 1.21.9 / Jade 20.1.0; 1.21.10 / Jade 20.x | protocol 9; modern request includes client `CompoundTag`, omits block state | Same three providers | Stream component for object name; growth VarInt; modern potion effect value. This profile also catches request-envelope regressions. |
| 1.21.11 / Jade 21.1.6 | protocol 9; modern request | Same three providers | Same selected values. Jade's 21.x Redstone stream provider is not advertised by this adapter. |
| 26.1.2, 26.2, 26.3, 26.4 / matching Jade 26.x client | protocol 9 | The provider subset in `JADE_FEATURE_MATRIX.md` (including object name, item storage, mob growth, potion effects, ownership/breeding, and other entries supported by that exact target) | Use a renamed chest with contents for `minecraft:item_storage`; a nearby baby animal and visible effect for entity providers. Only assert providers listed for the selected target. |

## Bukkit-kind manual profile: spigot-26.4 cell (protocol 9, descriptorEra 26_4)

This section covers the B3 bukkit lane only — one target, `spigot-26.4`, artifactKind
`BUKKIT_FAMILY`, descriptorEra `26_4`, matching Jade protocol era 9 with the pinned Jade
26.4.2 Fabric client (pin recorded in `BUKKIT_B3_BASELINE.md`). The server build is the
ACTIVE skeleton (`JadeBridge-experimental-bukkit-b1-skeleton.jar`, SHA-256
`6bc66a3455c7f6e245a85f84cc3c62c68e18887cd8050e74690ad59c786302fe`): it registers the five
Jade channels and completes lifecycle activation, but its inbound listener is deliberately
fail-closed and does not service handshake or request frames (lifecycle-only evidence). The
provider table below is the cited reference the request-servicing increment will be checked
against; it is not a claim that this build serves data.

### Channels and activation evidence

| Direction | Channel (protocol era 9) |
|---|---|
| client → server | `jade:client_handshake`, `jade:request_block`, `jade:request_entity` |
| server → client | `jade:server_handshake`, `jade:receive_data` |

Server-log activation evidence — all three lines must be present before any client step:

1. `Experimental JadeBridge adapter active for Minecraft 26.4 on SPIGOT`
2. `Spigot 26.4 Jade adapter registered: lifecycle evidence only; no Jade-client verification`
3. `Jade channels registered: jade:client_handshake, jade:request_block, jade:request_entity, jade:server_handshake, jade:receive_data`

### Expected provider set (the 8 era26_4 pure providers: 3 block, 5 entity)

The bukkit artifact advertises only this catalog — **not** the full Paper 26.x subset in
`JADE_FEATURE_MATRIX.md`. Wire IDs are sequential within each lane (block 0–2, entity 0–4);
repeated registrations keep the first instance/wire ID (see `BUKKIT_B2_PREP.md`). Expected
values are derived from pinned Jade source
[`Snownee/Jade@e7e78d9fb2f03c3cef484747451de997d550102c`](https://github.com/Snownee/Jade/tree/e7e78d9fb2f03c3cef484747451de997d550102c)
(`26.4.0`, MC `26.4`) with the same citation rigor as the codec work; Bukkit-lane bindings
and gates are recorded in `BUKKIT_B2_PREP.md`.

| Lane / wire ID | UID | Expected wire value and gate (cited to the pin) |
|---|---|---|
| block 0 | `minecraft:brewing_stand` | Two VarInts `(fuel, brewTime)`: request gated on `BrewingStandBlockEntity` ([`BrewingStandProvider.java:28-30`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/BrewingStandProvider.java#L28-L30)); emits `new Data(fuel, brewTime)` ([`:34-39`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/BrewingStandProvider.java#L34-L39)) with the two-VarInt composite codec ([`:51-57`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/BrewingStandProvider.java#L51-L57)). Zero fuel/time values are emitted, not omitted. |
| block 1 | `minecraft:beehive` | One BYTE: `(byte) (isFull ? occupants : -occupants)` ([`BeehiveProvider.java:34-40`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/BeehiveProvider.java#L34-L40)), BYTE codec ([`:43-45`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/BeehiveProvider.java#L43-L45)); gated on `BeehiveBlockEntity` ([`:28-30`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/BeehiveProvider.java#L28-L30)). Full hive → positive count; not full → negated count. |
| block 2 | `minecraft:hopper_lock` | BOOL `!isEnabled` ([`HopperLockProvider.java:22-24`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/HopperLockProvider.java#L22-L24)), BOOL codec ([`:27-29`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/HopperLockProvider.java#L27-L29)); priority = object-name + 10 ([`:57-59`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/HopperLockProvider.java#L57-L59)); client appends `block.locked` only when true ([`:40-49`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/HopperLockProvider.java#L40-L49)). Bukkit lane records priority `-10090`. |
| entity 0 | `minecraft:mob_growth` | Positive VarInt ticks remaining: baby + unlocked ageable emits `-age`; tadpole emits `max(0, 24000 - age)`. Upstream gate: tadpole `!isAgeLocked()` ([`MobGrowthProvider.java:39-46`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobGrowthProvider.java#L39-L46)); value only when positive ([`:28-35`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobGrowthProvider.java#L28-L35)). **Known B2 gap:** the Bukkit row cannot observe age-lock (no official Bukkit `getAgeLock()`), and the client-side paused branch ([`:63-75`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobGrowthProvider.java#L63-L75)) may show `jade.mobgrowth.paused` either way — record which outcome occurs; see `BUKKIT_B2_PREP.md`. |
| entity 1 | `minecraft:mob_breeding` | VarInt: `-1` (`IN_LOVE`, [`MobBreedingProvider.java:26`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobBreedingProvider.java#L26)) when an animal is in love ([`:40-42`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobBreedingProvider.java#L40-L42)); else positive `getAge()` for animals/villagers ([`:36-37`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobBreedingProvider.java#L36-L37), [`:43-45`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobBreedingProvider.java#L43-L45)); allay duplication cooldown only when `0 < cooldown < Integer.MAX_VALUE` ([`:32-35`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobBreedingProvider.java#L32-L35)); otherwise no value ([`:45`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobBreedingProvider.java#L45)). VarInt codec ([`:48-51`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/MobBreedingProvider.java#L48-L51)). |
| entity 2 | `minecraft:zombie_villager` | Gate `isConverting()` ([`ZombieVillagerProvider.java:24-27`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/ZombieVillagerProvider.java#L24-L27)); VarInt `villagerConversionTime` while `> 0`, else no value ([`:29-33`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/ZombieVillagerProvider.java#L29-L33)). |
| entity 3 | `minecraft:waxed` | Zero-byte `Unit` exactly when `nextWeatheringTick == -2L` (`IGNORE_WEATHERING_TICK`) ([`WaxedProvider.java:119-126`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/WaxedProvider.java#L119-L126)); the `-1L` unset value and other ticks emit nothing; priority `-10090` (see `BUKKIT_B2_PREP.md` erratum). |
| entity 4 | `minecraft:entity_health` | Big-endian FLOAT `absorption > 0 ? absorption : 0` for every visible target, including `0F` ([`EntityHealthAndArmorProvider.java:31-39`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/EntityHealthAndArmorProvider.java#L31-L39)); request gate `isHealthVisible` ([`:42-45`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/EntityHealthAndArmorProvider.java#L42-L45)); excludes exactly `ArmorStand` and `Creaking` ([`:57-58`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/EntityHealthAndArmorProvider.java#L57-L58)); priority `-8000` ([`:54`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/EntityHealthAndArmorProvider.java#L54)); registered for `LivingEntity` at [`VanillaPlugin.java:151`](https://github.com/Snownee/Jade/blob/e7e78d9fb2f03c3cef484747451de997d550102c/src/main/java/snownee/jade/addon/vanilla/VanillaPlugin.java#L151). |

### Commands for this cell (exact)

- **Block request (renamed chest):** place a chest, rename it to `Quarry Chest` in an anvil,
  put several distinguishable items in it (include one stack greater than 99 where feasible),
  and look at it from inside normal interaction range. No console command is required.
- **Entity request (baby cow + potion effect):**

  ```
  /summon minecraft:cow ~ ~ ~ {Age:-1200}
  /effect give @e[type=minecraft:cow,sort=nearest,limit=1] minecraft:speed 30 0 false
  ```

  Expected server values once request servicing exists: approximately 1,200 remaining growth
  ticks and a visible Speed effect of about 30 seconds at application; client rounding and
  countdown are expected.

### Negative controls and expected outcomes

| Control | Expected outcome on this lifecycle-only build |
|---|---|
| Out of range | The client reach check sends no request. If a request is forced, the server holds it silently: no response frame, no chunk load, no new `SEVERE`/`ERROR` lines. |
| Unloaded chunk | No chunk-load call exists on this path. The server log must show no Jade-triggered chunk load and no new `SEVERE`/`ERROR` lines. |
| Disconnect/rejoin | Clean disconnect with no `SEVERE`/`ERROR`; rejoin succeeds with the five channels still registered (they are registered once at activation and held until shutdown); no session or rate-limit state exists to leak. |

**Expected handshake observation on this build:** the client sends `jade:client_handshake`;
no `jade:server_handshake` reply is served (inbound frames are held by a fail-closed
listener), so Jade shows no server-provided data. That is the correct current outcome for a
lifecycle-only cell and changes no claim. A tooltip rendered from client-local data without a
completed handshake must never be recorded as request-path evidence. The seven-row report
template below applies unchanged; the operator package is `B3_OPERATOR_CLIENT_SLICE.md`.

## Reproducible manual client run

Use one fresh server directory per target. Install the exact Jade client build for that Minecraft version in a licensed test client and record the full mod filename, version, and SHA-256. Keep the plugin SHA-256, Paper build/JAR SHA-256, Java feature version, client log, server log, and screenshots together. Do not reuse a different-version world/config directory.

1. Start the exact Paper target using the smoke script's matching Java version and the same experimental JAR. Confirm the expected target adapter activation and save the startup log. Server `Done` alone is not an adapter or protocol pass.
2. Start the matching Minecraft client with Jade enabled. Join once without Jade only as a negative control if convenient; then join with Jade. Record the client mod version and logs. A `Sent ... server_ping_v1` / `server_handshake` server line proves a send attempt only; the client must show a completed handshake or the expected tooltips for client evidence.
3. **Block request:** place a chest, rename it to `Quarry Chest` in an anvil, put several distinguishable items in it, and look at it from inside normal interaction range. On all historical adapters, assert that the custom name is visible. On 26.x, also compare displayed contents/counts with the chest inventory (including an item stack greater than 99 where feasible). Keep screenshots and, if using a packet capture/test harness, the decoded `jade:receive_data` values.
4. **Entity request:** summon a baby cow close to the player with `/summon minecraft:cow ~ ~ ~ {Age:-1200}` and apply a visible effect with `/effect give @e[type=minecraft:cow,sort=nearest,limit=1] minecraft:speed 30 0 false`. Hover the cow. Expected server values are approximately 1,200 remaining growth ticks and a visible Speed effect of about 30 seconds at application; client rounding/countdown is expected. The 1.21.8 `addTime`/`updateTime` values are approximate as noted above.
5. Repeat while out of range, after the target chunk is unloaded, and after player disconnect/rejoin. The server must not force-load a chunk or leak session/rate-limit state. Use a controlled test client for malformed payloads, unadvertised provider IDs, permission-gated debug providers, and request floods; ordinary tooltip interaction cannot test those cases.
6. Stop Paper normally. Record both adapter-disable and server-stop markers. A tooltip without the corresponding block/entity request evidence should not be reported as proof that the request path worked.

For 1.21.0 the response is top-level legacy NBT, not stream-provider byte arrays. For later targets, decode each requested provider only from its UID field; do not treat protocol unit tests as a replacement for a real Jade client.

## Report template

For each target, record separately:

- Build/tests: pass/fail, CI run, commit.
- Startup/adapter activation: pass/fail and exact server log marker.
- Shutdown: pass/fail and exact adapter/server stop markers.
- Jade handshake: pass/fail/not run; exact Jade client artifact and observed evidence.
- Block request: pass/fail/not run; request observed and response/provider key.
- Entity request: pass/fail/not run; request observed and response/provider key.
- Visible tooltip: pass/fail/not run; exact displayed data and screenshot path.

Never carry a pass from one target, Jade build, platform, or protocol era to another.

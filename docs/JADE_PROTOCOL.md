# The Jade wire protocol

The packet layouts below are compared with tagged Jade sources and Jade release
metadata across the supported 1.21–26.4 range. Wire format has six eras; protocol
version `9` applies only to 1.21.9 and later. The 1.21–1.21.3 releases use the
`server_ping_v1` compatibility packet rather than the later client/server
handshake. The target catalogue records each Jade reference and protocol era in
`gradle/targets.gradle`.

## Channels

| Channel | Direction | Purpose |
| --- | --- | --- |
| `jade:client_handshake` | client → server | announce protocol version |
| `jade:server_handshake` | server → client | config overrides, shearable blocks, provider ids |
| `jade:request_block` | client → server | ask for block data |
| `jade:request_entity` | client → server | ask for entity data |
| `jade:receive_data` | server → client | the answer |

`jade:show_overlay` also exists in Jade but only travels between Jade components
on one client, so a server never sees it. Outgoing plugin messages are only
delivered to players whose client registered the channel — that is how Jade
itself gates delivery, and why non-Jade clients never receive anything.

## Version eras

| Minecraft targets | Jade release reference | Handshake / config layout | SyncData request layout | Provider-value notes |
| --- | --- | --- | --- | --- |
| 1.21 | 15.1.5 | `server_ping_v1`: JSON config string, shearable block ids | legacy; block request includes `BlockState` | top-level NBT `serverData` |
| 1.21.1 | 15.8–15.11 | `server_ping_v1`: JSON config, block ids, block provider ids, entity provider ids | legacy; block request includes `BlockState` | stream provider byte arrays |
| 1.21.3 | 16.0.4 | `server_ping_v1`: primitive config map, block ids, both provider-id lists | legacy; includes provider VarInt ids | stream provider byte arrays |
| 1.21.4–1.21.5 | 17.x–18.x | handshake protocol `7` | legacy; includes block state | stream provider byte arrays |
| 1.21.6 | Jade `19.0.1` | handshake protocol `8` | legacy; includes block state | `potion_effects` carries a list of `MobEffectInstance` values |
| 1.21.7 | Jade `19.1.1` | handshake protocol `8` | legacy; includes block state | `potion_effects` carries a list of `MobEffectInstance` values |
| 1.21.8 | Jade `19.3.2` | handshake protocol `8` | legacy; includes block state | each `potion_effects` entry carries `MobEffectInstance`, `updateTime`, and `addTime` (the 19.2.0 wire cutoff) |
| 1.21.9–26.4 | Jade `20.x`–`26.x` | handshake protocol `9` | modern; omits block state and includes request `CompoundTag` | stream providers; 1.21.11 Redstone stream cutoff is Jade 21.1.x |

The Jade 16.0.4 ping layout and provider/request paths are pinned to Jade commit
`80a21e4a27b13706779d602c45f559ba6bd12861`. `compat-mc1_21_3` now includes the
legacy ping codec, block/entity request decoders, object-name/mob-growth/potion-effects
responses, reach/rate/session admission policy, and the Paper 1.21.3 adapter. The
combined artifact selects this adapter only for exact Paper 1.21.3 / Java 21+. CI
startup/lifecycle evidence is recorded in `EXPERIMENTAL_RUNTIME_SMOKE.md`; it does
not establish client handshake or tooltip behavior.

Jade 19.0.1 (1.21.6) and 19.1.1 (1.21.7) serialize
`List<MobEffectInstance>`; Jade 19.2.0+ (including 19.3.2 for 1.21.8)
serializes `List<Effect>`, where each entry is the effect instance followed by
two 64-bit timestamps. The 1.21.8 adapter now emits the 19.3.2 wire shape and
tracks observed effect additions/extensions and amplifier changes using
wall-clock milliseconds, matching Jade's timestamp units. `addTime` starts at
first observation, so it may not equal Jade's true application timestamp; a
remove/reapply cycle entirely between requests is not observable. Player quit
and adapter shutdown clear tracked clocks. Paper does not expose Jade's exact
effect-update callbacks, so timestamp parity and client presentation still need
matching-client verification.

For Jade 21.1.6, `RedstoneProvider` is registered for comparator and calibrated
sculk sensor block entities. Its server stream value is a `VAR_INT`: comparator
output for comparators and the adjacent input signal for calibrated sensors
(upstream source: `Snownee/Jade` branch `1.21.11-fabric`, commit
`31563859c116507babfe2824fe34979a597cab5b`). The experimental Paper 1.21.11
adapter now advertises this provider and encodes those values; it omits the
sensor value when the neighbor chunk is not already loaded. The source-level
codec tests and Paper smoke results do not establish Jade-client decode or
tooltip behavior.

## Handshake

The client sends its protocol version as a UTF string (max 16 chars). On a
version mismatch the server sends the translatable chat message
`jade.protocolMismatch` and opens no session. Otherwise the server opens a
session and answers on `jade:server_handshake` with, in order:

1. **Config map** — VarInt entry count, then per entry an `Identifier` key and a
   primitive value: tag byte `0`/`1` = boolean, `2` = VarInt, `3` = float,
   `4` = UTF string, `20 + n` = small integer `n`. JadeBridge only sends entries
   configured under `config-overrides`.
2. **Shearable blocks** — VarInt count, then the raw `minecraft:block` registry
   ids (VarInt each) of every block whose loot table drops something when broken
   with shears, plus tripwire. Jade uses this list for its harvest-tool feature
   (`LootTableMineableCollector`).
3. **Block provider ids** — VarInt count, then distinct `Identifier`s.
4. **Entity provider ids** — same layout.

The provider id lists are in the server's own registration order. The client
remaps its provider `IdMapper` to that order (`IHierarchyLookup.remapIds`), so
the order only needs to stay deterministic; it does not have to match Jade's own
numbering.

**Ordering.** The client can get its handshake to the server before its
`minecraft:register` does. Bukkit silently drops plugin messages to channels the
receiving player has not registered, and Jade does not retry its handshake, so
the reply goes out immediately only if `jade:server_handshake` is already among
the player's listening channels — otherwise it is held until the registration
arrives (`PlayerRegisterChannelEvent`) and then sent. A held reply is dropped if
the player disconnects first.

## Requests

Both request types end with a VarInt provider count followed by one VarInt wire
id per provider the client wants data from. JadeBridge caps the count at 256;
requests with unknown ids or trailing bytes are dropped.

`jade:request_block`:

| Field | Codec |
| --- | --- |
| showDetails | BOOL |
| hit | `FriendlyByteBuf` block-hit layout (`26.1.2`/`26.2`) / `BlockHitResult.STREAM_CODEC` (`26.3`/`26.4`, identical wire bytes) |
| serversideRep | `ItemStack.OPTIONAL_STREAM_CODEC` — the client's pick-block item |
| data | `COMPOUND_TAG` — client-side state, contains the `SortItems` marker |
| providers | VarInt count + VarInt ids |

`jade:request_entity`:

| Field | Codec |
| --- | --- |
| showDetails | BOOL |
| entityId | VAR_INT |
| partIndex | VAR_INT — ender dragon part, `-1` otherwise |
| hitVec | VECTOR3F |
| data | `COMPOUND_TAG` |
| providers | VarInt count + VarInt ids |

## Responses

Answers travel on `jade:receive_data` as a single `COMPOUND_TAG`:

- block answers carry `x` / `y` / `z` (ints);
- entity answers carry `EntityId` (int);
- every data provider that produced data appends its value **under its uid
  string key** as a `ByteArrayTag` holding the raw codec bytes — Jade's
  `StreamServerDataProvider` convention. The vanilla `next_entity_drop`
  provider writes plain int tags instead (`NextEggIn`, `NextScuteIn`,
  `NextSniffIn`);
- `minecraft:item_storage` uses Jade's `ViewGroup` layout: a map entry keyed by
  a container id whose value is a list of `(icon stacks, count)` groups; counts
  above 99 travel as a 99-count stack carrying the real count in
  `CUSTOM_DATA.__JadeCount`.

If the compound exceeds 16 KiB, Jade's trimming runs before sending: at most ten
rounds of removing the largest child tag, descending one level into compounds
(`ReceiveDataPacket.removeLargest`). JadeBridge ports that logic verbatim so
oversized answers degrade the same way they do with Jade's own server.

## Behavior rules

- **Sessions.** Only players that completed a handshake get answers; sessions
  are dropped on disconnect.
- **Ordering.** The server handshake may have to wait for the client's
  `minecraft:register`; see *Handshake* above.
- **Reach.** Targets are validated against `(interactionRange + deviation)²`
  measured from the player's block position. Out-of-reach or unloaded targets
  still get an answer, but with coordinates only — same as Jade's server. The
  deviation defaults to 21 blocks.
- **Targetable entities.** Removed entities, spectators, the player's own
  vehicle, non-pickable dragon bodies and invisible entities without armor get
  the coordinates-only answer.
- **Missing entities** get no answer at all.
- **Entity resolution** goes through `level.getEntity(id)` — never a scan — with
  dragon part indices resolved via `EnderDragon.getSubEntities()`.
- **Rate limits.** JadeBridge allows 20 block and 20 entity requests per player
  per second by default (configurable).
- **Size caps.** Incoming payloads over 32 KiB (vanilla's custom payload limit)
  and anything that does not decode cleanly are dropped silently.

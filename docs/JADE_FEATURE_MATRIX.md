# Feature matrix

The 26.x provider semantics below describe the shared provider implementations and were compared with Jade's `26.1-fabric`,
`26.2-fabric`, `26.3-fabric` and `26.4-fabric` sources. The experimental 1.21 adapters are separate, hand-written compatibility implementations; they currently advertise only the provider subsets listed in the historical-adapter table below, not the complete shared 26.x provider catalog. Build and Paper lifecycle evidence does not establish client-visible behavior. "Wire id" is the uid Jade's client registers the provider under.

## Block data providers (13 in the 26.x target set)

Registered in the same order Jade's plugins register theirs (core, vanilla,
universal, debug). Distinct providers receive sequential wire ids.

| Wire id | Target | Sends | Notes |
| --- | --- | --- | --- |
| `jade:object_name` | any block entity | display name `Component` | renamed containers; double chests merge to the pair name |
| `minecraft:brewing_stand` | brewing stand | fuel + remaining brew time (2 × VarInt) | |
| `minecraft:beehive` | beehive | bee count (byte), negative when the hive is not full | honey level is block state data |
| `minecraft:command_block` | command block | command (string) | gamemaster permission only; truncated to 40 chars like the client displays it |
| `minecraft:hopper_lock` | hopper | BOOL locked | locked = disabled by redstone |
| `minecraft:jukebox` | jukebox | disc `ItemStack` | |
| `minecraft:lectern` | lectern | book `ItemStack` | |
| `minecraft:redstone` | comparator, calibrated sculk sensor | signal strength (VarInt) | levers/repeaters/plain power are block state data |
| `minecraft:furnace` | any furnace | progress, total time, 3 × `ItemStack` | |
| `minecraft:shelf` | chiseled bookshelf, shelf | `ItemStack` in the slot being looked at | |
| `minecraft:mob_spawner.cooldown` | trial spawner | remaining cooldown (VarInt) | gated on `COOLDOWN` state on `26.3`–`26.4`; ungated when `cooldownEndsAt > gameTime` on `26.1.2`–`26.2` |
| `minecraft:item_storage` | any block | `ViewGroup` inventory list | chests, barrels, double chests as one view, ... |
| `jade:loot_table` | any block entity | loot table id + seed | gamemaster permission only (debug) |

## Entity data providers (current 26.x target set: 11 on `26.1.2`–`26.2`, 12 on `26.3`–`26.4`)

| Wire id | Target | Sends | Target versions & notes |
| --- | --- | --- | --- |
| `minecraft:animal_owner` | any entity | owner name `Component` | all four configured 26.x targets; online owners directly, offline via profile cache |
| `minecraft:potion_effects` | living entities | visible effects + add/update times | all four configured 26.x targets; times tracked via Bukkit's `EntityPotionEffectEvent` |
| `minecraft:mob_growth` | baby animals, tadpoles | ticks until grown (VarInt) | all four configured 26.x targets; tadpole age read reflectively |
| `minecraft:mob_breeding` | animals, allays (+ villagers on `26.2`+) | breeding cooldown (VarInt), `-1` = in love | `26.1.2`: animals & allays; `26.2`–`26.4`: also villagers |
| `minecraft:villager_restock` | villagers | restocks today + ticks until next restock | `26.3`–`26.4` only (added in Jade 26.3); villagers that used a trade |
| `minecraft:next_entity_drop` | chicken, armadillo, sniffer | raw `NextEggIn` / `NextScuteIn` / `NextSniffIn` ints | all four configured 26.x targets; capped at two in-game days |
| `minecraft:zombie_villager` | zombie villagers | conversion time (VarInt) | all targets |
| `minecraft:pet_armor` | mobs | body armor `ItemStack` | all four configured 26.x targets; wolves, horses, happy ghasts, ... |
| `minecraft:waxed` | copper golems | `Unit` marker when waxed | all four configured 26.x targets; priority 10 |
| `minecraft:entity_health` | living entities | absorption amount (float) | all four configured 26.x targets; current/max health and armor are synced by vanilla |
| `minecraft:item_storage` | any entity | `ViewGroup` inventory list | all four configured 26.x targets; horses, llamas, chest minecarts, armor stands, viewer ender chest; priority 1000 |
| `jade:loot_table` | any entity | loot table id | all four configured 26.x targets; gamemaster permission only (debug) |

Priorities not mentioned in the table are Jade's default 0; `entity_health`
runs first (-8000) and `item_storage` last (1000), matching Jade.

## Server providers in Jade that have nothing to serve in vanilla

`minecraft:fluid_storage`, `minecraft:energy_storage` and the progress
providers are registered for modded capabilities (Fabric transfer API). Vanilla
Minecraft has no fluid/energy containers with that API, so JadeBridge has
nothing to implement — with Jade's own server on vanilla, these providers
produce no data either.

## Client-only features (no server involvement, by design)

Health and armor icons, mob spawner contents, campfires, enchantment power,
crop progress, note blocks, TNT stability, armor stands, item frames,
paintings, player heads, horse stats, villager professions, breaking progress,
harvest tool (it uses the shearable block list from the handshake), signs,
sulfur cubes (`26.3`+), fluid/energy views. All of this is either synced through
vanilla entity/block data or computed on the client; Jade's server half doesn't
provide it and neither does JadeBridge.

## Not implementable on Paper

- The `jade:max_position_deviation` game rule: the `minecraft:game_rule`
  registry is frozen before plugins load. The deviation exists as
  `max-position-deviation` in JadeBridge's config instead (same default, 21).
- Reading private vanilla members Jade reaches through its fabric
  classtweaker: done via reflection instead (`Nms`, `ShearableBlocks`,
  `PlatformCompat`), failing soft if a member moves.

## Experimental 1.21 adapter provider subset

These are the providers actually advertised by the Paper-only 1.21 adapters in this branch. Other Jade providers are unsupported by those adapters, even when vanilla Jade can render related client-side/block-state information. The 1.21.0 adapter has no provider-ID list and emits the listed legacy top-level fields; later rows advertise only these three UIDs.

| Paper target | Jade anchor | Block providers | Entity providers | Known limits |
| --- | --- | --- | --- | --- |
| 1.21.0 | 15.1.5 | legacy `given_name` custom name | legacy `GrowingTime`, visible `mob_effects` | no server-provider IDs; no storage/brewing/beehive/other provider response |
| 1.21.1 | 15.11.1 | `jade:object_name` | `minecraft:mob_growth`, `minecraft:potion_effects` | no other server providers |
| 1.21.3 | 16.0.4 | `jade:object_name` | `minecraft:mob_growth`, `minecraft:potion_effects` | no other server providers |
| 1.21.4 | 17.2.2 | `jade:object_name` | `minecraft:mob_growth`, `minecraft:potion_effects` | no other server providers |
| 1.21.5 | 18.2.0 | `jade:object_name` | `minecraft:mob_growth`, `minecraft:potion_effects` | no other server providers |
| 1.21.6 | 19.0.1 | `jade:object_name` | `minecraft:mob_growth`, `minecraft:potion_effects` | effects use `MobEffectInstance` list |
| 1.21.7 | 19.1.1 | `jade:object_name` | `minecraft:mob_growth`, `minecraft:potion_effects` | effects use `MobEffectInstance` list |
| 1.21.8 | 19.3.2 | `jade:object_name` | `minecraft:mob_growth`, `minecraft:potion_effects` | effect timestamps are inferred from request observations |
| 1.21.9–1.21.10 | 20.1.0 / 20.x | `jade:object_name` | `minecraft:mob_growth`, `minecraft:potion_effects` | modern request NBT envelope; no other server providers |
| 1.21.11 | 21.1.6 | `jade:object_name`, `minecraft:redstone` | `minecraft:mob_growth`, `minecraft:potion_effects` | Redstone returns comparator output or calibrated-sensor input as VarInt; client-visible behavior unverified |

No row in this table has Jade-client handshake, request, decode, or visible-tooltip evidence. See [`JADE_CLIENT_VALIDATION.md`](JADE_CLIENT_VALIDATION.md) for exact manual profiles and steps.

## 1.21-era protocol/provider cutoffs (reference matrix)

This table records the target client contracts that version-specific adapters
must honor. It is intentionally explicit about wire cutoffs; it does not claim
that every Jade provider is implemented by the historical adapter subset.

| Minecraft/Jade range | Provider contract changes |
| --- | --- |
| 1.21 / Jade 15.1.5 | Block providers use legacy top-level NBT (`BrewingStand`, `Bees`, `Full`, `Signal`, `HopperLocked`, furnace progress, owner and cooldown keys); no stream-provider byte-array envelope. |
| 1.21.1–1.21.4 / Jade 15.x–17.x | Stream providers encode under their uid as byte arrays. Vanilla block providers register against `Block` subclasses; Redstone uses comparator/calibrated-sensor block entities; ObjectName uses `BlockEntity`. |
| 1.21.5 / Jade 18.x | Vanilla block data registration moves to `BlockEntity` subclasses. `NextSniffIn` and Happy Ghast/PetArmor support are version-gated. |
| 1.21.6–1.21.8 / Jade 19.2.0+ | Status effects switch from `List<MobEffectInstance>` to `List<Effect>` with `updateTime` and `addTime`; Jade 19.0.1–19.1.1 still has the older list. |
| 1.21.9–1.21.10 / Jade 20.x | Animal owner uses `Component`; bookshelf provider is renamed `shelf` and supports Shelf; `ITEM_NAME` object-name fallback, copper golem wax and entity health arrive. |
| 1.21.11 / Jade 21.1.x | Redstone switches from top-level `Signal` NBT (including Jade 21.0.1) to `minecraft:redstone` stream VarInt. |
| 26.1+ / Jade 26.x | Debug loot-table providers are registered. `__JadeCount`, in-love breeding state, and loot table keys follow the exact 26.1–26.3 cutoffs documented in the 26.x tables. |

Registration note: in Jade 1.21–1.21.4 the listed vanilla block providers target
`Block` classes, while 1.21.5+ uses `BlockEntity` classes. `RedstoneProvider`
remains registered on `ComparatorBlockEntity` and
`CalibratedSculkSensorBlockEntity`; `ObjectNameProvider` remains on
`BlockEntity`; universal `ItemStorageProvider` targets `Block` and `Entity`.
`DebugPlugin` is absent through 1.21.11 and appears in 26.1+.

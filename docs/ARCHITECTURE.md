# Architecture

## Layout

```
gradle/targets.gradle                  central Minecraft target catalogue and protocol eras
src/main/tiers/<compatibilityTier>/java/ shared version-era overrides (tier roots)
src/main/java/com/darkspirit69/jadebridge/
├── JadeBridge.java                    lifecycle: target check, channels, listeners, shearable blocks
├── JadeBridgeBootstrap.java           Brigadier command lifecycle
├── JadeProtocol.java                  channel names, protocol version, size caps
├── Settings.java                      config.yml
├── command/                           /jadebridge subcommands
├── protocol/                          one class per wire message + request handlers
├── provider/                          provider SPI, registry, vanilla implementations
│   ├── block/                         13 block providers
│   └── entity/                        11–12 entity providers (villager_restock on 26.3+)
├── session/                           handshake state, rate limiting, counters
├── update/                            compatibility-aware Modrinth release checker & notifier
└── util/                              reflection, reach check, effect times, shearable blocks
targets/
├── mc26_1_2/src/main/java/.../compat/PlatformCompat.java
├── mc26_2/src/main/java/.../compat/PlatformCompat.java
├── mc26_3/src/main/java/.../compat/PlatformCompat.java
└── mc26_4/src/main/java/.../compat/PlatformCompat.java
```

Each `:targets:mc*` Gradle subproject is configured to compile shared `src/main/java`, its
`compatibilityTier` source root, and target-specific sources against its pinned Paperweight Userdev
bundle. The 26.x targets have target-specific `PlatformCompat` implementations. The 1.21 target
projects and their Jade protocol eras are now catalogued, but their NMS/provider tier overrides and
legacy packet handlers remain incomplete and are not release-ready. The configured packaging path
expands `paper-plugin.yml`, relocates bStats, and emits `JadeBridge-<version>-mc<minecraft>.jar`;
`collectTargetJars` and `generateModrinthReleaseManifest` enumerate every catalogue entry.

The NMS surface is deliberately narrow: the request handlers touch
`ServerPlayer`/`ServerLevel`, providers read block entities and entities, and
everything else goes through the Bukkit/Paper API. There is no ProtocolLib and
no packet interception — Jade's channels arrive as plugin messages.

## Message flow

1. Boot: `onEnable` verifies `Bukkit.getServer().getMinecraftVersion()` against
   `PlatformCompat.targetMinecraftVersion()`, registers the three incoming and
   two outgoing channels, the listeners and the command; `ServerLoadEvent` (and
   datapack reloads) trigger the shearable block collection.
2. A Jade client joins and sends `jade:client_handshake`.
   `HandshakeHandler` validates the version string; on a match it opens a
   session and answers with `ServerHandshake.encode(...)`: config overrides,
   shearable block ids, provider ids.
3. The client sends `jade:request_block` / `jade:request_entity` while the
   player looks around. `BlockRequestHandler` / `EntityRequestHandler`:
   - require a session and a rate-limit token,
   - decode the payload strictly (trailing bytes, unknown providers and
     oversized counts reject the whole request),
   - resolve the target — block via `getBlockState`/`getBlockEntity` (only if
     the chunk is loaded and owned by the current region, see Threading below),
     entity via `level.getEntity(id)` with an ownership check on the parent
     before any state is read, dragon parts resolved through their parent,
   - run the reach and (for entities) the canBeTarget check; failures still
     answer, but with coordinates only,
   - collect data: providers registered for the target's class hierarchy,
     intersected with the providers the client asked for, each writing into a
     fresh scratch buffer copied into the response tag under its uid,
   - send through `ReceiveData`, which applies Jade's 16 KiB trimming.
4. Disconnect (`PlayerQuitEvent`) drops the session.

## Compatibility-aware update checking

`UpdateService` and `ModrinthReleaseClient` query Modrinth's
`GET /v2/project/jadebridge/version?game_versions=["<exact_mc>"]&include_changelog=false`
endpoint using `Bukkit.getServer().getMinecraftVersion()`. Every candidate entry
is locally validated for:

- `version_type == "release"`,
- exact membership of the server's Minecraft version in `game_versions` (never prefix/minor matching),
- compatible server loader (`paper`, `purpur`, or `folia`),
- valid `MAJOR.MINOR.PATCH` or `MAJOR.MINOR.PATCH+mc<exact_mc>` `version_number` (`VersionComparator`
  ignores `+mc...` build metadata for SemVer precedence and rejects prerelease or mismatched suffixes),
- safe Modrinth version ID and HTTPS primary JAR URL on Modrinth's CDN.

Results and in-flight requests are cached per exact Minecraft version (6 hours when a compatible
release exists, 15 minutes for no-release or failed checks) and delivered via Paper's global region
scheduler and per-player entity scheduler.

## Provider registry

`ProviderRegistry` mirrors Jade's `PairHierarchyLookup`: registrations are
matched against the target's class hierarchy (block side: block class and block
entity class, merged), ordered base class first and stable-sorted by priority.
Distinct provider instances receive sequential wire IDs in registration order
(mirroring `IHierarchyLookup.createIdMapper`); because the client remaps to the
server's order during the handshake, they only need to be deterministic.
`VanillaProviders.create()` registers the vanilla set in the same order Jade's
plugins do.

## Threading (Paper and Folia)

Each target jar runs on Paper, Purpur and Folia. The plugin declares `folia-supported: true`
and schedules only through region-aware Paper APIs: the global region scheduler for
timers and async-callback delivery, per-player entity schedulers for permission
checks and messages. On Paper these delegate to the main thread; on Folia they
run where the data lives. The legacy `BukkitScheduler` is never called, so the
jar loads unchanged on Folia.

`jade:*` plugin messages arrive on the sending player's region thread on Folia
(server thread on Paper), so handlers may always read the player. Target reads
are ownership-checked first — `BlockRequestHandler` and `EntityRequestHandler`
answer with coordinates only / stay silent for off-region targets, and
`AnimalOwnerProvider` falls back to the profile cache for off-region owners —
so nothing is ever read from a foreign thread and no cross-region task hops are
needed.

## Security model

Every incoming payload is untrusted:

- messages outside the three incoming channels never reach the plugin; players
  without a handshake are ignored entirely;
- per-player fixed-window rate limits (default 20/s per request type);
- payloads above 32 KiB are dropped before decoding (vanilla's custom payload
  cap);
- decoders validate structure strictly: provider counts capped at 256, unknown
  provider ids and trailing bytes reject the request;
- targets must be in loaded chunks and within `(interactionRange + deviation)²`
  of the player — no chunk loading, no teleporting targets;
- entities resolve only through the level's id lookup, never by scanning;
- provider exceptions are caught per provider and logged once, so one bad
  provider cannot take down a response;
- `command_block` and the two `loot_table` debug providers are additionally
  gated on gamemaster permission, like Jade's.

## Reflection points

Reflection is confined to `Nms`, `ShearableBlocks`, and target `PlatformCompat`:

- `Nms` — `Tadpole.getTicksLeftUntilAdult()`, `Armadillo.scuteTime`,
  `Villager.lastRestockGameTime`; lookups happen once at `onLoad` and fail soft.
- `ShearableBlocks` + `PlatformCompat` — private vanilla loot table fields
  (`LootTable.pools`, `LootPool.entries`, `CompositeEntryBase.children`, and
  target-specific condition/nested-table fields across 26.1.2–26.4).

## Testing

`src/test` runs across all four Minecraft targets (55 JUnit tests per target,
220 test executions in `./gradlew clean build`): byte-level round trips for
every wire message, handshake ordering, response trimming, provider registry
and per-target vanilla provider sets, `ViewGroup` encoding, rate limiting, and
offline HTTP/SemVer tests for the compatibility-aware Modrinth update checker.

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

Only targets marked `buildable: true` in `gradle/targets.gradle` are included as normal target Gradle projects.
The four 26.x targets compile the shared `src/main/java` tree plus their target-specific
`PlatformCompat` classes against separate Paperweight Userdev bundles and produce separate normal
release JARs. Separately, the experimental combined artifact has a Java 21 bootstrap, direct legacy
adapters for Paper 1.21.1/Jade 15.11.1 and Paper 1.21.3/Jade 16.0.4, nested isolated target plugin
payloads for Paper 26.1.2/26.2/26.3, and a direct Paper 26.4 adapter. Same-artifact real-Paper
startup/selection/payload-load/clean-shutdown smoke passed for those six exact builds. Jade client
handshake, request/response, tooltip behavior, other 1.21 versions, and non-Paper families remain
unverified. This remains experimental and is not a finished universal release JAR. See
[SINGLE_JAR_AUDIT.md](SINGLE_JAR_AUDIT.md) and [COMPATIBILITY_ROADMAP.md](COMPATIBILITY_ROADMAP.md)
for evidence and remaining gates.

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
- compatible server loader (`paper` only; unverified forks are excluded),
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

## Threading (Paper; Folia not qualified)

The normal Paper descriptor declares `folia-supported: false`, and startup rejects Folia, Purpur,
Spigot, CraftBukkit, and unknown server identities. The implementation uses Paper APIs and has not
been validated for Folia region ownership. No Folia, Purpur, Spigot, or CraftBukkit runtime tests are
reported for this checkout.

The current plugin-message handler assumes callbacks occur on a thread allowed to read the player;
block/entity target reads have explicit region ownership checks. Those checks do not qualify Folia.
Multi-region, movement, disconnect, reload, concurrency, and shutdown tests remain required before
Folia can be advertised.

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

The repository contains unit tests for the current protocol, handshake ordering, trimming, provider
registry, rate limiting, and update-checking code. The latest PR Build workflow failed before this
suite could be reported as passing, and no build was run locally because Gradle distribution download
is blocked in this environment. Test counts and runtime coverage must be confirmed by a successful CI
run; no server family or version is marked runtime-tested by this document.

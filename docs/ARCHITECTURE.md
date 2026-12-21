# Architecture

## Repository layout

```
JadeBridge/
├── build.gradle                  root build: catalogue wiring, universal JAR assembly, verification gates
├── settings.gradle               one include per compat-mc<version> module, single id list
├── gradle/targets.gradle         target catalogue: versions, dev bundles, protocol eras, buildability
├── buildSrc/                     shared build logic (JVM bytecode audit)
├── src/main/java/                shared plugin implementation (lifecycle, protocol, providers)
├── src/main/tiers/               shared version-era overrides, one root per compatibility tier
├── src/compat-shared/<range>/    sources shared by several compat modules over a version range
├── compat-mc<version>/           one Gradle module per supported Minecraft version
├── bukkit-core/                  platform-support registry and shared compat surface
├── compat-bootstrap/             Java 21 universal bootstrap: adapter selection and payloads
├── tools/wire-bot/               protocol bot used by automated wire validation
├── scripts/                      CI smoke helpers
├── docs/                         architecture, validation, and registry notes
└── .github/workflows/            build and release automation
```

Naming rule: every supported Minecraft version has exactly one `compat-mc<version>` Gradle module
(`compat-mc1_21_4`, `compat-mc26_4`, …), and version-identical sources shared by several modules
live in `src/compat-shared/<range>/`, wired into those modules by the root build.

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
compat-mc26_1_2/src/main/java/.../compat/PlatformCompat.java
compat-mc26_2/src/main/java/.../compat/PlatformCompat.java
compat-mc26_3/src/main/java/.../compat/PlatformCompat.java
compat-mc26_4/src/main/java/.../compat/PlatformCompat.java
```

Every supported version is a `compat-mc<version>` module included by the single id list in
`settings.gradle`. The four rows marked `buildable: true` in `gradle/targets.gradle` are driven
by the root build: they compile the shared `src/main/java` tree plus their target-specific
`PlatformCompat` classes against separate Paperweight Userdev bundles; the 26.1.2, 26.2, and 26.3
target JARs are embedded in the universal JAR as isolated nested payloads, and 26.4 compiles into it
directly. The universal JAR also carries a Java 21 bootstrap, direct legacy adapters for Paper
1.21.1/Jade 15.11.1 and Paper 1.21.3/Jade 16.0.4, and direct Paper adapters for 1.21.0 and
1.21.4–1.21.11. Same-artifact real-Paper startup/selection/payload-load/clean-shutdown smoke passes
for all 16 matrix versions on every PR build, and a separate derivative-fixture job boots 24 more
cells: the registry qualifies 40 qualified cells (16 Paper, 16 Purpur, 8 Folia), each claim worded
lifecycle smoke; not client-verified. Jade client handshake, request/response, and tooltip
behavior remain unverified for every version; Spigot, CraftBukkit, and unknown identities remain
fail-closed and untested.

The NMS surface is deliberately narrow: the request handlers touch
`ServerPlayer`/`ServerLevel`, providers read block entities and entities, and
everything else goes through the Bukkit/Paper API. There is no ProtocolLib and
no packet interception — Jade's channels arrive as plugin messages.

## Message flow

1. Boot: `onEnable` verifies `Bukkit.getServer().getMinecraftVersion()` against
   `PlatformCompat.targetMinecraftVersions()`, registers the three incoming and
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

## Threading (qualified cells; Spigot/CraftBukkit not qualified)

All descriptors declare `folia-supported: true`, and startup accepts only the 40 qualified cells
(16 Paper, 16 Purpur, and 8 Folia exact tuples); Spigot, CraftBukkit, unknown identities, and any
family/version combination without a registry tuple are rejected fail-closed. Folia cells are
gated on the checked-in threading audit (`docs/FOLIA_THREADING_AUDIT.md`), which verdicts every
player/world/entity read, provider callback, plugin-message handler, scheduled response, reload
path, quit/disable path, session cleanup, and profile-cache/EffectTimes usage, together with the
structural region-ownership fixes and off-server race tests. Those are lifecycle claims only —
lifecycle smoke; not client-verified. No Spigot or CraftBukkit runtime tests are reported for
this checkout, and no Jade client has run against any derivative cell (client evidence
comes from the paper-26.4 wire bot).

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
registry, rate limiting, and update-checking code. Every PR runs the full Gradle build and test suite
in CI (the workflow reports the core/native test split), followed by the 16-cell real-Paper smoke
matrix and the separate 24-cell derivative-fixture smoke matrix — 40 boot-level cells total,
lifecycle smoke; not client-verified. Test counts and runtime coverage are confirmed by the CI run;
no server family or version is marked runtime-tested by this document.

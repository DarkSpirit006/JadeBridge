# Folia threading audit

Checked-in before `folia-supported` flipped to `true`. Every player/world/entity read,
provider callback, plugin-message handler, scheduled response, reload path, quit/disable
path, pending-handshake/session cleanup, and profile-cache/EffectTimes usage in the
universal runtime is listed below with its thread/region assumption, the scheduler used,
a verdict, and either the structural fix or the accepted residual. Verdicts use three
values: **safe-by-API-contract**, **unverified** (assumption stated, accepted residual),
and **off-region-risk** (fixed in this change). Claims here are lifecycle-audit claims
only — lifecycle smoke; not client-verified; no Jade client has run against any Folia cell
(client evidence is C5).

## Folia facts this audit relies on (source-cited)

1. **No main thread.** Folia's README: "There is no main thread anymore, as each region
   effectively has its own 'main thread' that executes the entire tick loop"
   (`PaperMC/Folia` README, fetched 2026-12-15).
2. **The Bukkit scheduler throws on Folia.** `CraftScheduler.handle` is patched with
   `if (true) throw new UnsupportedOperationException(); // Folia - region threading`
   (`folia-server/paper-patches/features/0001-Region-Threading-Base.patch` in
   `PaperMC/Folia`, branch `ver/26.3.x`). Any `Bukkit.getScheduler().runTask*` call that
   executes on Folia throws; `Bukkit.isPrimaryThread()` does not identify the player's
   owning region, so it cannot gate such calls.
3. **Folia requires the descriptor flag.** `PluginDescriptionFile` parses
   `folia-supported` from `plugin.yml` and the server refuses plugins not marked true
   (`folia-api/paper-patches/features/0003-Require-plugins-to-be-explicitly-marked-as-Folia-sup.patch`).
4. **Ownership checks are the API.** `Bukkit.isOwnedByCurrentRegion(...)` maps to Folia's
   `TickThread.isTickThreadFor(world/chunk/entity)` (same patch), and Folia's schedulers
   run a task "on the thread that owns the location or entity"; on regular Paper those
   schedulers run on the main thread (Folia README, "Maven information" section).
5. **Folia plugin-message dispatch assumption (unverified, accepted residual):** incoming
   `onPluginMessageReceived` callbacks are assumed to arrive on the player's owning region
   thread (Folia's regionized packet handling), matching the pre-existing javadoc contract
   in `JadeMessageListener`. No checked-in Folia source line pins this dispatch, so it is
   recorded as *unverified* — the structural guards below make cross-region reads safe
   regardless of the arriving thread, and no code path calls the Bukkit scheduler from
   these handlers anymore.

## Plugin-message handlers

| Path | Thread/region assumption | Scheduler used | Verdict | Fix / residual |
|---|---|---|---|---|
| `JadeMessageListener.onPluginMessageReceived` (`src/main/.../protocol/JadeMessageListener.java:39`) | Dispatch on the player's owning region thread (fact 5) | none (inline) | unverified (dispatch), safe-by-contract for reads | Cross-region reads guarded in the request handlers below; dispatch assumption accepted residual (fact 5). |
| `BlockRequestHandler.handle/respond` (`src/main/.../protocol/BlockRequestHandler.java:58,91`) | Caller thread may read player; block reads only in owned region | none (inline) | safe-by-API-contract | `Bukkit.isOwnedByCurrentRegion(world, x>>4, z>>4, 1)` before any block-state/block-entity read (`BlockRequestHandler.java:95`). |
| `EntityRequestHandler.respond` (`src/main/.../protocol/EntityRequestHandler.java:88`) | Caller thread may read player; target entity reads only in owning region | none (inline) | safe-by-API-contract (accepted residual on lookup) | `isOwnedByCurrentRegion(parent)` before any target field read (`EntityRequestHandler.java:94`). Residual: the `ServerLevel.getEntity(id)` lookup precedes the guard (global entity index read only, no field access). |
| `LegacyPluginMessageRouter.route` (fixed) (`compat-bootstrap/.../legacy/LegacyPluginMessageRouter.java:19`) | Work must run on the player's owning region, not "the primary thread" | **was** `Bukkit.isPrimaryThread()` + `Bukkit.getScheduler().runTask` → **off-region-risk** (throws on Folia, fact 2) | **fixed** | Now dispatches through a caller-supplied executor (`LegacyPluginMessageRouter.java:30`); adapters supply `regionSafeExecutor`. |
| `Paper1216Adapter.onPluginMessageReceived` + `regionSafeExecutor` (`compat-mc1_21_6/.../Paper1216Adapter.java:165,181`) | Inline when `isOwnedByCurrentRegion(player)`, else the player's region scheduler | `player.getScheduler().run` (region-bound; main thread on Paper) | safe-by-API-contract (fixed) | Covers the whole 1.21.4–1.21.11 hierarchy and the 1.21.1/1.21.3 ping adapters by inheritance. Plugin-scoped tasks are cancelled on disable/quit (shutdown-safe). |
| `Paper1210LegacyAdapter.onPluginMessageReceived` (`compat-mc1_21_0/.../Paper1210LegacyAdapter.java:175,187`) | Same as above | same as above | safe-by-API-contract (fixed) | Was the same `isPrimaryThread`/`runTask` pattern; now region-owned inline, else player scheduler. |

## Cross-region hover reads (entity/block responses)

| Path | Thread/region assumption | Scheduler used | Verdict | Fix / residual |
|---|---|---|---|---|
| `Paper1216Adapter.respondWithBlockData` (`compat-mc1_21_6/.../Paper1216Adapter.java:244`) | Requested chunk may be in another region | none (inline) | **was off-region-risk → fixed** | Chunk-ownership guard added before `getBlockState`/`getBlockEntity`/chest menu display-name creation (which would create menu state off-region). Early return matches the existing unreachable-chunk behavior. |
| `Paper1216Adapter.handleEntityRequest` (`compat-mc1_21_6/.../Paper1216Adapter.java:306`) | Requested entity may be in another region | none (inline) | **was off-region-risk → fixed** | `isOwnedByCurrentRegion(target)` added right after lookup, mirroring `EntityRequestHandler.java:94`. |
| `Paper1210LegacyAdapter.handleBlock` (`compat-mc1_21_0/.../Paper1210LegacyAdapter.java:211`) | Same block pattern | none | **was off-region-risk → fixed** | Chunk-ownership guard before any block read. |
| `Paper1210LegacyAdapter.handleEntity` (`compat-mc1_21_0/.../Paper1210LegacyAdapter.java:253`) | Same entity pattern | none | **was off-region-risk → fixed** | `isOwnedByCurrentRegion(entity)` before any target read. |

## Provider callbacks and caches

| Path | Thread/region assumption | Scheduler used | Verdict | Fix / residual |
|---|---|---|---|---|
| Block/entity providers (`BlockRequestHandler.java:110`, `EntityRequestHandler.java:117`, adapters' `respondWith*`) | Run only after the ownership guards above | none (inline) | safe-by-API-contract | Guarded execution context; provider failures are caught per provider. |
| `AnimalOwnerProvider` (`src/main/.../provider/entity/AnimalOwnerProvider.java:62`) | Reads entity only when owned | none | safe-by-API-contract | Own `isOwnedByCurrentRegion(entity)` check. |
| `PlayerNames.lookup` async fetch (`src/main/.../provider/entity/PlayerNames.java:32`) | Background executor never touches player/world | `Util.backgroundExecutor()` | safe-by-API-contract | Completion writes only through `ProfileCache` tokens; null/stale/closed tokens ignored. |
| `ProfileCache` (`bukkit-core/.../profile/ProfileCache.java:30-77`) | Any thread | n/a (monitor) | safe-by-API-contract | All methods `synchronized`; per-fetch tokens reject stale completions. |
| `EffectTimes.onPotionEffect` (`src/main/.../util/EffectTimes.java:33`) | `EntityPotionEffectEvent` fires on the entity's owning region | none (event) | safe-by-API-contract | Feeds `EffectClock`, whose every method is `synchronized` (`bukkit-core/.../effect/EffectClock.java:24-70`), so cross-region readers are serialized. |
| `HandshakeDeferral` (`bukkit-core/.../protocol/HandshakeDeferral.java:14`) | Any thread (message vs quit vs register-channel) | n/a | safe-by-API-contract + race test | `ConcurrentHashMap`; new `HandshakeDeferralRaceTest` proves flush/quit/clear races never double-send or leak. |

## Scheduled responses, events, and lifecycle

| Path | Thread/region assumption | Scheduler used | Verdict | Fix / residual |
|---|---|---|---|---|
| Handshake reply (`HandshakeHandler.java:62,97,104`) | Sent on the calling (owning-region) thread; deferral flushed on `PlayerRegisterChannelEvent` (owning region) | none | safe-by-API-contract | Quit discards the pending reply (`JadeMessageListener.java:63`); no timer, no cross-region send. |
| Admin update notify (`JadeBridge.java:173,175`) | Global region for the sweep, then the player's own region | `getGlobalRegionScheduler().runDelayed` + `player.getScheduler().run` | safe-by-API-contract | Region-bound per player. |
| Join update prompt (`JadeBridge.java:272`) | Player's region, re-checks `isOnline` | `player.getScheduler().runDelayed` | safe-by-API-contract | Cancelled with the plugin on disable. |
| UpdateService (`src/main/.../update/UpdateService.java:39,69,80`) | UI/command work on global region; player messages on the player's region | `getGlobalRegionScheduler().run`, `player.getScheduler().run` | safe-by-API-contract | Async fetch completion only re-enters through those schedulers. |
| Reload (`JadeBridge.java:238`, `JadeBridgeCommand.java:90`) | Command source thread (region) | none | safe-by-api-contract | `settings.load` + `sessions.clearCounters()`; live sessions keep establishment-time limits by design (`SessionManager.java:24`), counters are `LongAdder`, sessions are `ConcurrentHashMap` — no live-session invalidation race. |
| Quit (`JadeBridge.java:257`) | Owning region event | none | safe-by-API-contract | `sessions.remove` (CHM) + `providers.runtime().playerQuit` (synchronized cache close-out). |
| Disable (`JadeBridge.java:191`) | Shutdown thread | none | safe-by-API-contract | Closes update notifier, provider runtime, shearable snapshot, clears sessions; Bukkit/Folia cancel plugin-scoped scheduled tasks (including queued player-scheduler responses) and auto-unregister channels, so a shutdown with a queued response cancels it rather than firing it. |
| Adapter enable/disable + join/register/quit events (`Paper1216Adapter.java:97-147`, `Paper1216PingAdapter.java:26-77`, `Paper1210LegacyAdapter.java:66-131`) | Enable runs during plugin enable (bootstrap thread); events on owning regions | none | safe-by-API-contract | Handshake/policy state lives in `synchronized` cores (`JoinChannelHandshakeState.java:16-58`) or `ConcurrentHashMap` sets (`RegisteredChannelHandshakeState.java:9`, `LegacyRequestPolicyCore.java:12`); disable unregisters channels, `HandlerList`, and clears state. |
| Shearable collection + `ServerResourcesReloadedEvent` (`Paper1210LegacyAdapter.java:110,141`) | Event thread; idempotent rebuild | none | safe-by-API-contract | `volatile` snapshot + `synchronized` double-checked rebuild; failure refuses to advertise an empty list. |
| `PlatformFacade.runSync/runAsync/requirePrimaryThread` (`bukkit-core/.../bukkit/PlatformFacade.java:35-49`) | n/a | n/a | no runtime path | Interface-only: no implementation or call site exists in main source, so no Folia-unsafe hop can route through it. |

## Payload preflight note (not a threading path, recorded for completeness)

The embedded `JadeBridgeRuntime` payload's fixed-target preflight runs with the host
brand visible (`JadeBridge.java:106-113`). Because the payload is a Paper-NMS artifact
already qualified by the bootstrap's registry gate, the preflight evaluates it as
`PAPER`; the registry — not the brand — is what allowed the exact Purpur/Folia tuple.
`JadeBridgePreflightTest`'s Paper-only preflight contract is unchanged.

## Residuals (accepted, stated)

1. **Plugin-message dispatch thread (fact 5)** — unverified against checked-in Folia
   source; mitigated by ownership guards on every cross-region read and by removing all
   Bukkit-scheduler hops from these paths.
2. **`ServerLevel.getEntity` lookup before the ownership guard** — lookup-only access to
   the global entity index; no entity field is read before the guard.
3. **Offline-player reads in already-scheduled work** — a response scheduled before a
   disconnect runs the same pre-existing Paper semantics; Folia cancels
   player-scheduler tasks when the player entity is removed.
4. **No multi-region stress run exists** — off-server race tests
   (`HandshakeDeferralRaceTest`, `LegacyPluginMessageRouterTest`) cover the shared state
   machines; live multi-region behavior is lifecycle-smoke only, not client-verified (C5).

## Structural fixes shipped in this change (summary)

- `LegacyPluginMessageRouter` + both adapter hops: no `Bukkit.getScheduler()` anywhere;
  region-owned inline, otherwise `player.getScheduler().run`.
- Ownership guards added at four cross-region read sites (two block, two entity).
- `folia-supported: true` in `plugin.yml`, `paper-plugin.yml`, and the generated embedded
  payload descriptors.
- Race tests: `HandshakeDeferralRaceTest`, `LegacyPluginMessageRouterTest`.

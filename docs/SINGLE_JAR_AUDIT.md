# Single-JAR compatibility audit (PR #6)

## Outcome

PR #6 is **not complete**, and this checkout does not demonstrate one JAR working
across Minecraft 1.21–26.4. The 1.21 rows previously added to the Gradle build
catalogue had no adapter implementations, while every project compiled the same
26.4-oriented NMS source. That is not a supported multi-version design. The
catalogue remains for research, but only the four existing 26.x implementations
are in the Gradle build/release graph. No 1.21 artifact is emitted.

The four version-target JARs remain the normal build/release outputs. CI also builds `build/experimental/JadeBridge-experimental-universal.jar`: a Java 21
Bukkit entry point plus lazily selected Paper 1.21.1 and Paper 26.4 adapters. The 1.21.1
adapter currently implements Jade 15.11.1 legacy ping, custom block names, and the public
`minecraft:mob_growth` entity provider; it does not have full legacy provider parity. The 26.4 adapter
reuses the current modern provider/request core. This is an experimental build artifact only. The selector deliberately rejects
all other versions and Spigot/CraftBukkit, Purpur, and Folia. No adapter startup, clean shutdown,
Jade handshake, request, or visible tooltip has been verified on a real server/client.

## PR / build audit

PR #6 was open against `main`. Its first Build check failed during root-project evaluation. To
recover the cause despite the Actions log archive being unreachable, CI was instrumented to surface
the Gradle `What went wrong` block as a check annotation. It reported:

```text
A problem occurred evaluating root project 'JadeBridge'.
No such property: MOJANG_PRODUCTION for class:
io.papermc.paperweight.userdev.ReobfArtifactConfiguration
```

The Kotlin companion property had been accessed using Groovy property syntax. The configuration now
calls the generated static getter explicitly. The hosted log archive itself still redirects to an
unreachable signed-log host, but the root cause is visible in the check annotation.

After that configuration fix, CI compiled the configured 26.x source and reached JUnit. Two
`HandshakeDeferTest` cases failed because protocol lookup consulted `Bukkit.getServer()`; the
registry-only unit test environment intentionally has no Bukkit server, so the handler returned
without sending. Protocol selection now uses the exact target's `PlatformCompat` version, which is
also the runtime version enforced by plugin startup. The Java-21-preflight implementation commit
`34f574d3d24ccdac073bca0f5ef6d46ff6328396` passed PR Build run `49061564600`, including all four
configured target builds/tests, Java 21 preflight compile/package validation, duplicate-class and
server/API artifact scans, release manifest generation, and artifact upload.

A separate deterministic build-graph defect was also visible: the 11 new 1.21 rows were included
as projects in `build`, `check`, artifact collection, and release metadata despite having only
placeholder directories. If reached, they would compile the shared 26.4 source set against older
NMS and Paper APIs (for example, later `Identifier`, `ShelfBlockEntity`, `CopperGolem`, and loot API
symbols are absent in 1.21). This was identified statically; the first CI run failed before task
execution, so no claim is made that CI actually compiled those rows. They are now marked
`buildable: false` and excluded from Gradle project inclusion, build, artifacts, and release metadata.

## Current source audit

### Paper-only or Folia-specific surface

- `paper-plugin.yml` is the sole descriptor and names a Paper `PluginBootstrap`.
  `JadeBridgeBootstrap` uses Paper's lifecycle command registration.
- `JadeBridgeCommand` imports Paper Brigadier command APIs.
- Main code uses Paper's `ServerResourcesReloadedEvent`, Paper logger/plugin
  metadata accessors, Folia global and player/entity schedulers, and
  `Bukkit.isOwnedByCurrentRegion`.
- Consequently, the entry point and several shared classes link Paper/Folia
  types. This is not a Spigot/CraftBukkit-compatible Bukkit-only plugin today.
- Folia checks are present in request handling before world/entity reads, and
  player plugin messages are handled on the sender's region. Those checks do
  not establish correctness for all cross-region callbacks, shutdown races,
  or all server implementations; no Folia runtime matrix was exercised here.

### NMS and CraftBukkit

NMS imports are pervasive, not confined to adapters: request codecs/handlers,
provider APIs and implementations, contexts, registry setup, item storage,
reach checks, potion effect tracking, loot-table traversal, and profile lookup
all refer to `net.minecraft.*`. CraftBukkit appears directly in player access
and potion conversion (`CraftPlayer`, `CraftPotionEffectType`). Newer shared
source includes post-1.21 symbols and therefore cannot be treated as a common
source set for 1.21.

`paperweight.paperDevBundle(...)` is a compile-time server dependency; the
project does not intentionally shade the server implementation. The CI build runs
`verifyNoServerClassesInPluginJar` against each shaded target artifact and passed
on the latest PR head. This automated package-prefix scan is evidence that the
listed server packages were not bundled; no manual local JAR inspection was done.

### Current security and behavior to preserve

The existing shared implementation includes per-session request rate limits,
strict payload size/count/trailing-byte checks, unknown-provider rejection,
reach and loaded-chunk checks, permission-gated command/loot data, provider
exception isolation, session cleanup, bounded receive-data trimming, and
Folia ownership checks. A rewrite must retain these invariants. Existing
concurrent maps cover session/rate-limit/profile caches and pending handshakes;
`EffectTimes` uses synchronized weak maps. These are code observations, not a
complete Folia stress-test result.

## Compatibility facts and status

### Exact-target status matrix

The build catalogue intentionally separates “compile/test evidence” from server compatibility.
A successful Paperweight compile does not make Paper runtime-tested, and does not transfer to a
fork with different mappings or lifecycle behavior.

| Exact Minecraft target | Java requirement | Paper dev bundle | Jade line / protocol era | Runtime mapping evidence | Build and unit tests | Paper runtime | Purpur | Folia | Spigot / CraftBukkit |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1.21 | 21 | `1.21-R0.1-SNAPSHOT` metadata only | Jade 15.1.5 / legacy ping v1 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.1 | 21 | `1.21.1-R0.1-SNAPSHOT` | Jade 15.x / legacy ping v1 | Experimental combined JAR loaded; startup/selection/shutdown smoke passed (Paper build 133 / Java 21) | compat module CI compile/tests passed; not a normal target JAR | startup/lifecycle smoke passed; Jade client path untested | untested | untested | untested; no remapped artifact |
| 1.21.3 | 21 | `1.21.3-R0.1-SNAPSHOT` | Jade 16.x / legacy ping v1 | No selectable adapter; unsupported-version rejection smoke passed (Paper build 83 / Java 21) | Dormant prototype module CI compile/tests passed; not a normal target JAR | fail-closed startup/shutdown smoke passed; prototype not loaded | untested | untested | untested; no remapped artifact |
| 1.21.4 | 21 | `1.21.4-R0.1-SNAPSHOT` metadata only | Jade 17.x / handshake 7 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.5 | 21 | `1.21.5-R0.1-SNAPSHOT` metadata only | Jade 18.x / handshake 7 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.6 | 21 | `1.21.6-R0.1-SNAPSHOT` metadata only | Jade 19.3.x / handshake 8 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.7 | 21 | `1.21.7-R0.1-SNAPSHOT` metadata only | Jade 19.3.x / handshake 8 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.8 | 21 | `1.21.8-R0.1-SNAPSHOT` metadata only | Jade 19.3.x / handshake 8 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.9 | 21 | `1.21.9-R0.1-SNAPSHOT` metadata only | Jade 20.x / handshake 9 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.10 | 21 | `1.21.10-R0.1-SNAPSHOT` metadata only | Jade 20.x / handshake 9 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.11 | 21 | `1.21.11-R0.1-SNAPSHOT` metadata only | Jade 21.1.x / handshake 9 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 26.1.2 | 25 | `26.1.2.build.74-stable` | Jade 26.1.x / handshake 9 | Paperweight Mojang-production compile mapping; runtime untested | CI build + tests + jar scan passed | untested | untested | untested | unavailable/unverified; no remapped artifact |
| 26.2 | 25 | `26.2.build.135-stable` | Jade 26.2.x / handshake 9 | Paperweight Mojang-production compile mapping; runtime untested | CI build + tests + jar scan passed | untested | untested | untested | unavailable/unverified; no remapped artifact |
| 26.3 | 25 | `26.3.build.273-stable` | Jade 26.3.x / handshake 9 | Paperweight Mojang-production compile mapping; runtime untested | CI build + tests + jar scan passed | untested | untested | untested | unavailable/unverified; no remapped artifact |
| 26.4 | 25 | `26.4.build.58-alpha` | Jade 26.4.x / handshake 9 | Experimental combined JAR loaded; startup/selection/shutdown smoke passed (Paper build 67 / Java 25); release target JAR runtime untested | CI build + tests + jar scan passed | experimental universal JAR startup/lifecycle passed; Jade client path untested | untested | untested | unavailable/unverified; no remapped artifact |
| 1.21.2, 26.1, 26.1.1 | — | no stable matching target in the audited catalogue; 26.1.1 was alpha-only | — | unavailable/excluded | unavailable/excluded | unsupported by this project | unsupported | unsupported | unsupported |

For 1.21.1 and 26.4 the Paper runtime cells describe only the experimental combined JAR, not the four-target release artifacts. The smoke checks establish loader startup, selection/rejection, and clean shutdown; they do not establish Jade handshake or provider/tooltip behavior. “Unavailable/unverified” for Spigot-family combinations means this project has no mapped artifact or reproducible test evidence; it is not a claim that every upstream server version is unavailable.
The current sole descriptor is Paper-specific. `plugin.yml`, Bukkit command registration, and
Spigot-compatible remapped adapter artifacts are not implemented.

### Jade wire eras (protocol research; not an implementation claim)

| Minecraft | Jade reference | Client/server exchange | Request/data contract | Research status |
| --- | --- | --- | --- | --- |
| 1.21 | 15.1.5 | `server_ping_v1`, JSON config and shearable block list | Legacy block request; top-level NBT provider values | source checked; not implemented |
| 1.21.1 | 15.8–15.11 | `server_ping_v1`, config, blocks, provider id lists | legacy `SyncData`; stream providers | source checked; not implemented |
| 1.21.3 | 16.0.4 | `server_ping_v1`, primitive config map and provider ids | legacy request plus provider VarInt ids | source checked; not implemented |
| 1.21.4–1.21.5 | 17.x–18.x | handshake `7` | legacy block-state field | source checked; not implemented |
| 1.21.6–1.21.8 | 19.3.x | handshake `8` | legacy block-state field; effects include two timestamps in 19.2.0+ | source checked; not implemented |
| 1.21.9–1.21.10 | 20.x | handshake `9` | modern request drops block-state field and carries request data | source checked; not implemented |
| 1.21.11 | 21.1.x | handshake `9` | Redstone moves to streamed VarInt in 21.1.2+ | source checked; not implemented |
| 26.1.2–26.4 | 26.x | handshake `9` | modern request/provider era; NMS signatures differ by minor | code exists in four target projects; latest PR CI build/tests passed |

Important exact cutoffs from the upstream source audit: Jade 19.0.1–19.1.1 still
sent `List<MobEffectInstance>`; Jade 19.2.0+ adds `updateTime` and `addTime` per
effect. Jade 21.0.1 still writes Redstone as top-level `Signal` NBT; 21.1.2+
uses the `minecraft:redstone` stream provider. Debug loot-table providers are
absent through Jade 21.1.6 and present in Jade 26.1+. The 1.21.5 switch from
block-class to block-entity-class provider registration and the 1.21.9 changes
(`animal_owner` Component, shelf, `ITEM_NAME`) are also not implemented in the
current source tree.

Upstream references pinned during the audit:

- Jade branch snapshots: [`1.21-fabric` at `41cc9019`](https://github.com/Snownee/Jade/tree/41cc9019eb10e0b6d692292fe46e31418ac87b81),
  [`1.21.4-fabric` at `99bb9b90`](https://github.com/Snownee/Jade/tree/99bb9b90ff8f0b26bdf026aa83fda467b1338d7b),
  [`1.21.5-fabric` at `d2531d35`](https://github.com/Snownee/Jade/tree/d2531d356993274a05250fa9cf89d55c1c84928d),
  [`1.21.6-fabric` at `4f1cedf8`](https://github.com/Snownee/Jade/tree/4f1cedf877cf35e82ae86efd6d682a10a524da60),
  [`1.21.9-fabric` at `185ebe30`](https://github.com/Snownee/Jade/tree/185ebe30c91130bc8e4e2a644b7a8fd092d9ef88),
  [`1.21.11-fabric` at `31563859`](https://github.com/Snownee/Jade/tree/31563859c116507babfe2824fe34979a597cab5b),
  [`26.1-fabric` at `e66ed2f7`](https://github.com/Snownee/Jade/tree/e66ed2f7bc17b60a76219e6f914d7ff3fb667661),
  [`26.2-fabric` at `747effed`](https://github.com/Snownee/Jade/tree/747effeddcea3094b940772c7963c272bb2a07df),
  [`26.3-fabric` at `7c57c36d`](https://github.com/Snownee/Jade/tree/7c57c36d4fd01ee8e0236329d485824b61f75865),
  and [`26.4-fabric` at `e7e78d9f`](https://github.com/Snownee/Jade/tree/e7e78d9fb2f03c3cef484747451de997d550102c).
- The effect-time cutoff was identified in Jade commit
  [`e1381f3714`](https://github.com/Snownee/Jade/commit/e1381f3714) (2025-08-08).
- Paper's archived branches include [`ver/1.21.1` at `3cb8529b`](https://github.com/PaperMC/Paper-Archive/tree/ver/1.21.1)
  and [`ver/1.21.4` at `bb4cc9bd`](https://github.com/PaperMC/Paper-Archive/tree/ver/1.21.4).
- Paperweight's mapping modes and runtime mapping notes are documented in the
  [Paperweight Userdev guide](https://docs.papermc.io/paper/dev/userdev/).

### Minecraft/server availability and verification status

The Gradle catalogue preserves exact Paper dev-bundle coordinates for the four
26.x build targets. 1.21.x Paper bundle coordinates are retained as research
metadata only. `1.21.2` and base version `26.1` were excluded in the source
audit because no matching stable target was found; `26.1.1` was alpha-only at
the audit cutoff. This table is not evidence that any server binary was
successfully downloaded or booted in this turn.

| Version family | Java floor used by catalogue | Paper | Purpur | Folia | Spigot / CraftBukkit | Current status |
| --- | --- | --- | --- | --- | --- | --- |
| 1.21–1.21.11 (listed patch targets only) | 21 | Paper bundle metadata was researched | not tested | not tested | no build or runtime mapping proof | unsupported by current artifacts |
| 26.1.2, 26.2, 26.3, 26.4 | 25 | four Paper dev-bundle targets compile/test in CI | not tested | not tested | not verified | build/test + package scan passed; separate target JARs; runtime untested |
| 1.21.2, 26.1, 26.1.1 | — | no stable matching target in the audited catalogue | — | — | — | unavailable/excluded at the audit cutoff |

“Not tested” is not a compatibility claim. Spigot/CraftBukkit availability and
runtime mappings must be verified against their own distribution/build tools;
Paper dev bundles do not prove Spigot compatibility.

## Single-JAR architecture assessment

A conventional single compile against one Paper dev bundle is not viable for
this source tree. It binds the plugin to one NMS signature set and mapping
namespace. The current `MOJANG_PRODUCTION` setting is appropriate for the
Mojang-mapped Paper runtime path, but does not by itself produce a Spigot-mapped
plugin. Paper documents Spigot/reobfuscated and Mojang-production output as
different mapping choices.

A partial combined-JAR prototype now exists with two narrowly selected adapters:

- `compat-bootstrap` compiles with Java 21 against `org.spigotmc:spigot-api:1.21.1-R0.1-SNAPSHOT`.
  Its `plugin.yml` names a Bukkit `JavaPlugin` entry point. The entry class references the
  adapter contract and selector, not Paper or NMS; it calls `Class.forName` only after exact
  version/platform/Java selection.
- The allow-list selects exact Minecraft `1.21.1` on Paper / Java 21+ and exact Minecraft `26.4`
  on Paper / Java 25+. The version-specific adapters are compiled separately so the normal target
  JARs do not gain experimental bootstrap classes. The 26.4 adapter reuses the modern handshake,
  provider registry, block/entity request handlers, settings, permissions, reach checks, and request
  limits. The 1.21.1 path uses distinct Jade 15.11.1 legacy codecs for `jade:object_name` block data
  and the public `minecraft:mob_growth` entity provider. The ping advertises only those two providers
  and an empty shearable-block list.
- Gradle merges the Java 21 bootstrap JAR and the 26.4 target JAR (minus the old Paper descriptor
  and old Paper entry point) with the separate 26.4 adapter class into
  `build/experimental/JadeBridge-experimental-universal.jar`. It is uploaded by CI but is not in
  the normal four-target release manifest.
- Paper 26.4 is compiled using this repo's Paperweight `MOJANG_PRODUCTION` path. The merged file
  uses `plugin.yml`, not `paper-plugin.yml`. The combined JAR passed Paper 26.4 build 67 / Java 25
  loader startup and adapter-registration smoke; Jade NMS request behavior remains untested. This
  does not establish Spigot/CraftBukkit mapping compatibility.
- The entry point checks the Bukkit `getBukkitVersion()` and `getVersion()` strings rather than
  Paper's `getMinecraftVersion()` extension. Unit tests cover version parsing, exact selection,
  rejection of Java 21 for the 26.4 adapter, and a class-loader spy that ensures rejected choices
  do not request the adapter class. The build checks Java 21 main class / Java 25 adapter class
  file majors, duplicate class entries, and server/API package exclusion.
- The 1.21.1 adapter handles a distinct Jade 15.x `server_ping_v1` packet family, custom block name,
  and public entity providers `minecraft:mob_growth` and `minecraft:potion_effects`. It does not
  implement the complete 15.x provider set. Paper 1.21.1 build 133 / Java 21 combined-JAR startup,
  adapter selection, and shutdown smoke passed; Jade request behavior and Spigot/CraftBukkit mapping
  are untested.

Paper lifecycle smoke now loads both selected adapters: the universal JAR passed startup/selection/shutdown on Paper 1.21.1 and 26.4, and fail-closed rejection/shutdown on Paper 1.21.3. This is still not a complete Jade vertical slice: no Jade client handshake, request/response, or visible tooltip has been demonstrated.

## Verification performed in this environment

- PR #6 remains open on the permitted Arena branch. The latest real-server smoke run is Build
  `49229786936` on commit `b42aa02`; all three server smoke checks passed.
- Earlier CI failures were configuration/dependency issues (Gradle task classpath, Maven Central
  rate limit, and using Paper-only `getMinecraftVersion()`); each was corrected before the passing run.
- CI build includes the four existing target builds/tests, bootstrap and adapter prototype tests,
  combined-JAR construction, classfile/duplicate/server-class checks, and the real Paper smoke step.
  The smoke tests validate adapter loader startup/selection and shutdown only.
- The workspace shell has no `java` executable, so tests run in GitHub Actions. CI run `49229786936`
  captured Paper/Mojang/plugin hashes and uploaded per-server logs/metadata; the experimental plugin
  SHA-256 is `2a122e097a931ea3ecd7b7146d0344109056fdd8217b547ebb633044d4b2a49a`. Jade client
  handshake, requests, tooltips, and Folia ownership remain untested.
- Paper loader startup and adapter registration succeeded for the combined JAR on the tested Paper builds.
  Jade protocol behavior, the Paper 1.21.3 prototype, Spigot/CraftBukkit mappings, Purpur loader behavior,
  and Folia threading remain unresolved. The four existing per-target JARs remain the only normal release outputs.

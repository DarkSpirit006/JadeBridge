# Single-JAR compatibility audit (PR #6)

## Outcome

PR #6 is **not complete** as a 1.2.0 single-artifact release. The four normal
26.x release outputs remain unchanged. The experimental combined JAR is now a
single installable outer file with Java 21 adapters for Paper 1.21.1 and 1.21.3,
separate nested target plugin payloads for Paper 26.1.2, 26.2, and 26.3, and the
existing direct Paper 26.4 adapter. The nested 26.x payloads are loaded only
after exact version/platform/Java selection, through Paper's isolated plugin
classloader; their class files remain resources in the outer JAR.

The same combined JAR passed real-server startup, exact adapter/payload load,
and clean shutdown on Paper 1.21.1 / Java 21, 1.21.3 / Java 21, 26.1.2 / Java
25, 26.2 / Java 25, 26.3 / Java 25, and 26.4 / Java 25 (Build `49253985296`,
commit `5015404`). These are loader/lifecycle results only. No matching Jade
client handshake, request, response, or visible tooltip has been tested. Other
1.21 versions and non-Paper server families remain fail-closed. Do not publish
or describe this experimental artifact as a finished 1.2.0 release.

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
| 1.21.1 | 21 | `1.21.1-R0.1-SNAPSHOT` | Jade 15.x / legacy ping v1 | Experimental combined JAR: Paper adapter selected/registered, startup and shutdown passed (build 133 / Java 21) | codec/policy tests + universal JAR package checks passed; not a normal target JAR | startup/lifecycle passed; client protocol untested | untested | untested | untested; no remapped artifact |
| 1.21.3 | 21 | `1.21.3-R0.1-SNAPSHOT` | Jade 16.0.4 / legacy ping v1 | Experimental combined JAR: Jade16 adapter registered, startup and shutdown passed (build 83 / Java 21) | block/entity codecs, policy fixtures, adapter compile and package checks passed; not a normal target JAR | startup/lifecycle passed; client protocol untested | untested | untested | untested; no remapped artifact |
| 1.21.4 | 21 | `1.21.4-R0.1-SNAPSHOT` metadata only | Jade 17.x / handshake 7 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.5 | 21 | `1.21.5-R0.1-SNAPSHOT` metadata only | Jade 18.x / handshake 7 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.6 | 21 | `1.21.6-R0.1-SNAPSHOT` metadata only | Jade 19.3.x / handshake 8 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.7 | 21 | `1.21.7-R0.1-SNAPSHOT` metadata only | Jade 19.3.x / handshake 8 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.8 | 21 | `1.21.8-R0.1-SNAPSHOT` metadata only | Jade 19.3.x / handshake 8 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.9 | 21 | `1.21.9-R0.1-SNAPSHOT` metadata only | Jade 20.x / handshake 9 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.10 | 21 | `1.21.10-R0.1-SNAPSHOT` metadata only | Jade 20.x / handshake 9 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 1.21.11 | 21 | `1.21.11-R0.1-SNAPSHOT` metadata only | Jade 21.1.x / handshake 9 | no adapter; mapping unverified | not built | untested | untested | untested | untested; no adapter |
| 26.1.2 | 25 | `26.1.2.build.74-stable` | Jade 26.1.x / handshake 9 | Experimental combined JAR nested payload loaded/enabled/shutdown passed (Paper build 74 / Java 25); release JAR runtime untested | CI build/tests + embedded payload verification passed | universal JAR startup/lifecycle passed; Jade client untested | untested | untested | unavailable/unverified; no remapped artifact |
| 26.2 | 25 | `26.2.build.135-stable` | Jade 26.2.x / handshake 9 | Experimental combined JAR nested payload loaded/enabled/shutdown passed (Paper build 135 / Java 25); release JAR runtime untested | CI build/tests + embedded payload verification passed | universal JAR startup/lifecycle passed; Jade client untested | untested | untested | unavailable/unverified; no remapped artifact |
| 26.3 | 25 | `26.3.build.273-stable` | Jade 26.3.x / handshake 9 | Experimental combined JAR nested payload loaded/enabled/shutdown passed (Paper build 277 / Java 25); release JAR runtime untested | CI build/tests + embedded payload verification passed | universal JAR startup/lifecycle passed; Jade client untested | untested | untested | unavailable/unverified; no remapped artifact |
| 26.4 | 25 | `26.4.build.58-alpha` | Jade 26.4.x / handshake 9 | Experimental combined JAR loaded; startup/selection/shutdown smoke passed (Paper build 67 / Java 25); release target JAR runtime untested | CI build + tests + jar scan passed | experimental universal JAR startup/lifecycle passed; Jade client path untested | untested | untested | unavailable/unverified; no remapped artifact |
| 1.21.2, 26.1, 26.1.1 | — | no stable matching target in the audited catalogue; 26.1.1 was alpha-only | — | unavailable/excluded | unavailable/excluded | unsupported by this project | unsupported | unsupported | unsupported |

For all six tested targets, the Paper runtime cells describe only the experimental combined JAR, not the four normal release artifacts. The smoke checks establish loader startup, selection, payload registration, and clean shutdown; they do not establish Jade handshake or provider/tooltip behavior. “Unavailable/unverified” for Spigot-family combinations means this project has no mapped artifact or reproducible test evidence; it is not a claim that every upstream server version is unavailable.
The normal release descriptor is Paper-specific. The experimental outer artifact uses a Bukkit
`plugin.yml` bootstrap, but that does not make the nested Mojang-mapped target payloads Spigot-compatible;
Spigot/CraftBukkit remapped artifacts and runtime behavior are not implemented.

### Jade wire eras (protocol research; not an implementation claim)

| Minecraft | Jade reference | Client/server exchange | Request/data contract | Research status |
| --- | --- | --- | --- | --- |
| 1.21 | 15.1.5 | `server_ping_v1`, JSON config and shearable block list | Legacy block request; top-level NBT provider values | source checked; not implemented |
| 1.21.1 | 15.8–15.11 | `server_ping_v1`, config, blocks, provider id lists | legacy `SyncData`; stream providers | implemented in experimental adapter; client behavior untested |
| 1.21.3 | 16.0.4 | `server_ping_v1`, primitive config map and provider ids | legacy request plus provider VarInt ids | implemented in experimental adapter; client behavior untested |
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
the audit cutoff. The coordinates themselves are not runtime evidence; the
separate matrix below records exact Paper smoke results and their limits.

| Version family | Java floor used by catalogue | Paper | Purpur | Folia | Spigot / CraftBukkit | Current status |
| --- | --- | --- | --- | --- | --- | --- |
| 1.21.1, 1.21.3 | 21 | experimental combined JAR startup/selection/shutdown passed on Paper 133 / 83 | not tested | not tested | no build or runtime mapping proof | loader/lifecycle evidence only; client behavior untested |
| 26.1.2, 26.2, 26.3, 26.4 | 25 | experimental combined JAR nested/direct payload startup/load/shutdown passed on Paper 74 / 135 / 277 / 67; normal target JAR runtime untested | not tested | not tested | not verified | build/test + package scan passed; four normal target JARs remain distinct |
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

The experimental combined JAR has a Java 21 Bukkit bootstrap and exact allow-list. It selects direct Java 21 legacy adapters for Paper 1.21.1 and 1.21.3, direct Java 21-readable adapter classes for Paper 26.4, and a shared Java 21 wrapper for exact Paper 26.1.2/26.2/26.3 payloads. Those three full target plugin payloads are nested JAR resources and are loaded only for their matching version / Java 25 selection by Paper's plugin manager, under separate target plugin classloaders. This avoids duplicate application classes in the outer artifact and avoids the outer Paper remapper scanning Java 25 target bytecode on Java 21.

The outer artifact verifier checks Java 21 classfile ceilings, unique top-level classes, absence of bundled server/API packages, and presence of nested descriptors/entry points. CI real-server smoke for Build `49253985296` confirms Paper can load and stop all six selected target paths. The nested payload approach uses exact built target plugin classes; it is not evidence that any protocol/provider path or Jade client UI works. Reload-in-place and the six targets' provider behavior need additional tests.

The 1.21.1 adapter implements Jade 15.11.1 legacy ping, object-name block data, mob-growth and visible potion-effect entity data. The 1.21.3 adapter implements the pinned Jade 16.0.4 legacy ping and corresponding object-name, mob-growth, and visible potion-effect data with bounded codecs, per-player rate limits, reach/loaded-chunk checks, and fail-closed malformed payload handling. Their Jade client behavior remains unverified. The four normal release artifacts and release workflow remain separate pending release qualification.

## Verification performed in this environment

- PR #6 remains open on the permitted Arena branch. The latest full real-server smoke run is Build
  `49253985296` on commit `5015404`; all six implemented Paper target smoke checks passed.
- Earlier CI failures were configuration/dependency issues (Gradle task classpath, Maven Central
  rate limit, and using Paper-only `getMinecraftVersion()`); each was corrected before the passing run.
- CI build includes all four normal target builds/tests, bootstrap and legacy codec/provider tests,
  isolated nested-payload packaging, outer artifact classfile/duplicate/server-class checks, and six
  real Paper smoke cases. The smoke tests validate adapter/payload loader startup and shutdown only.
- The workspace shell has no `java` executable, so tests run in GitHub Actions. CI run `49253985296`
  captured Paper/Mojang/plugin hashes and uploaded per-server logs/metadata; the experimental plugin
  SHA-256 is `b3164c2ab75b85fa8a267ec0d3dca8f6000191fa38a5a8b20fbb9293869e1750`. Jade client
  handshake, requests, tooltips, and Folia ownership remain untested.
- Paper loader startup/registration passed for the six tested Paper builds. Jade protocol behavior, reload-in-place, other 1.21 versions, Spigot/CraftBukkit mappings, Purpur loader behavior, and Folia ownership remain unqualified. The four existing per-target JARs remain the only normal release outputs.

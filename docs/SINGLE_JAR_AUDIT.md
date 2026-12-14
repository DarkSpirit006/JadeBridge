# Single-JAR compatibility audit (PR #6)

> **Evidence freshness:** The last fully successful full Paper matrix remains Build `49274858675` (commit `9418c12`). Build `49280223252` (`f29e526`) and the current Build `49282837370` (`dcc7588`) both passed build/artifact steps but failed the real-Paper smoke step. Logs and smoke artifacts could not be retrieved from this environment (`EOF`); the current workflow now prints a 160-line server log tail and metadata to the failed-step output and job summary, but those outputs are also inaccessible through the current API route. The actual failure and failing target remain unknown. CI build/tests did pass on `dcc7588`; full same-JAR Paper smoke did not.

## Outcome

PR #6 is **not complete** as a 1.2.0 single-artifact release. The four normal
26.x release outputs remain unchanged. The experimental combined JAR is one
outer artifact with separate Java 21 adapter modules for Paper 1.21.0, 1.21.1,
1.21.3–1.21.11; isolated nested target plugin payloads for Paper 26.1.2, 26.2,
and 26.3; and the direct Paper 26.4 adapter. The nested 26.x payloads are
loaded only after exact version/platform/Java selection through Paper's
isolated plugin classloader; their class files remain resources in the outer
JAR. Minecraft 1.21.2, 26.1, and 26.1.1 remain excluded.

PR Build run `49274858675` on commit `9418c12` passed Gradle build/tests,
experimental-JAR/package checks, and all 15 exact Paper server smoke cases:
1.21.0, 1.21.1, 1.21.3–1.21.11 / Java 21 and 26.1.2–26.4 / Java 25. These
checks establish adapter/payload selection, loader startup, and clean shutdown
only. No matching Jade client handshake, request, response, or visible tooltip
has been tested. Purpur, Folia, Spigot, and CraftBukkit remain fail-closed and
unqualified. Do not publish or describe this experimental artifact as a
finished 1.2.0 release.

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

The first build-graph audit found that adding catalogue-only 1.21 rows as ordinary Gradle projects would compile the wrong shared source set against older NMS/Paper APIs. That initial approach was replaced with exact-version adapter modules and pinned Paper bundles. The current PR-head CI build compiles and tests all 11 1.21 adapters; their classfiles are included only in the experimental combined JAR, not the four normal release artifacts.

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

| Exact Minecraft target | Java requirement | Paper dev bundle | Jade line / protocol era | Adapter/payload selection evidence | Build and unit tests | Paper lifecycle/client evidence | Purpur | Folia | Spigot / CraftBukkit |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1.21 | 21 | `1.21-R0.1-SNAPSHOT` | Jade 15.1.5 / legacy ping v1 | experimental combined JAR selected/started/stopped on Paper 130 / Java 21 | target compile/tests and combined-JAR package checks passed | Paper lifecycle smoke passed; client handshake/requests/tooltips untested | untested | untested | untested; no remapped artifact |
| 1.21.1 | 21 | `1.21.1-R0.1-SNAPSHOT` | Jade 15.11.1 / legacy ping v1 | experimental combined JAR selected/started/stopped on Paper 133 / Java 21 | target compile/tests and combined-JAR package checks passed | Paper lifecycle smoke passed; client behavior untested | untested | untested | untested; no remapped artifact |
| 1.21.3 | 21 | `1.21.3-R0.1-SNAPSHOT` | Jade 16.0.4 / legacy ping v1 | experimental combined JAR selected/started/stopped on Paper 83 / Java 21 | target compile/tests and combined-JAR package checks passed | Paper lifecycle smoke passed; client behavior untested | untested | untested | untested; no remapped artifact |
| 1.21.4 | 21 | `1.21.4-R0.1-SNAPSHOT` | Jade 17.2.2 / handshake 7 | experimental combined JAR selected/started/stopped on Paper 232 / Java 21 | target compile/tests and combined-JAR package checks passed | Paper lifecycle smoke passed; client behavior untested | untested | untested | untested; no remapped artifact |
| 1.21.5 | 21 | `1.21.5-R0.1-SNAPSHOT` | Jade 18.2.0 / handshake 7 | experimental combined JAR selected/started/stopped on Paper 114 / Java 21 | target compile/tests and combined-JAR package checks passed | Paper lifecycle smoke passed; client behavior untested | untested | untested | untested; no remapped artifact |
| 1.21.6 | 21 | `1.21.6-R0.1-SNAPSHOT` | Jade 19.0.1 / handshake 8 | experimental combined JAR selected/started/stopped on Paper 48 / Java 21 | target compile/tests and combined-JAR package checks passed | Paper lifecycle smoke passed; client behavior untested | untested | untested | untested; no remapped artifact |
| 1.21.7 | 21 | `1.21.7-R0.1-SNAPSHOT` | Jade 19.1.1 / handshake 8 | experimental combined JAR selected/started/stopped on Paper 32 / Java 21 | target compile/tests and combined-JAR package checks passed | Paper lifecycle smoke passed; client behavior untested | untested | untested | untested; no remapped artifact |
| 1.21.8 | 21 | `1.21.8-R0.1-SNAPSHOT` | Jade 19.3.2 / handshake 8 | experimental combined JAR selected/started/stopped on Paper 60 / Java 21 | target compile/tests and combined-JAR package checks passed | Paper lifecycle smoke passed; client behavior untested | untested | untested | untested; no remapped artifact |
| 1.21.9 | 21 | `1.21.9-R0.1-SNAPSHOT` | Jade 20.1.0 / handshake 9 | experimental combined JAR selected/started/stopped on Paper 59 / Java 21 | target compile/tests and combined-JAR package checks passed | Paper lifecycle smoke passed; client behavior untested | untested | untested | untested; no remapped artifact |
| 1.21.10 | 21 | `1.21.10-R0.1-SNAPSHOT` | Jade 20.x / handshake 9 | experimental combined JAR selected/started/stopped on Paper 130 / Java 21 | target compile/tests and combined-JAR package checks passed | Paper lifecycle smoke passed; client behavior untested | untested | untested | untested; no remapped artifact |
| 1.21.11 | 21 | `1.21.11-R0.1-SNAPSHOT` | Jade 21.1.6 / handshake 9 | experimental combined JAR selected/started/stopped on Paper 133 / Java 21 | target compile/tests and combined-JAR package checks passed | Paper lifecycle smoke passed; client behavior untested | untested | untested | untested; no remapped artifact |
| 26.1.2 | 25 | `26.1.2.build.74-stable` | Jade 26.1.x / handshake 9 | Experimental combined JAR nested payload loaded/enabled/shutdown passed (Paper build 74 / Java 25); release JAR runtime untested | CI build/tests + embedded payload verification passed | universal JAR startup/lifecycle passed; Jade client untested | untested | untested | unavailable/unverified; no remapped artifact |
| 26.2 | 25 | `26.2.build.135-stable` | Jade 26.2.x / handshake 9 | Experimental combined JAR nested payload loaded/enabled/shutdown passed (Paper build 135 / Java 25); release JAR runtime untested | CI build/tests + embedded payload verification passed | universal JAR startup/lifecycle passed; Jade client untested | untested | untested | unavailable/unverified; no remapped artifact |
| 26.3 | 25 | `26.3.build.273-stable` | Jade 26.3.x / handshake 9 | Experimental combined JAR nested payload loaded/enabled/shutdown passed (Paper build 277 / Java 25); release JAR runtime untested | CI build/tests + embedded payload verification passed | universal JAR startup/lifecycle passed; Jade client untested | untested | untested | unavailable/unverified; no remapped artifact |
| 26.4 | 25 | `26.4.build.58-alpha` | Jade 26.4.x / handshake 9 | Experimental combined JAR loaded; startup/selection/shutdown smoke passed (Paper build 67 / Java 25); release target JAR runtime untested | CI build + tests + jar scan passed | experimental universal JAR startup/lifecycle passed; Jade client path untested | untested | untested | unavailable/unverified; no remapped artifact |
| 1.21.2, 26.1, 26.1.1 | — | no stable matching target in the audited catalogue; 26.1.1 was alpha-only | — | unavailable/excluded | unavailable/excluded | unsupported by this project | unsupported | unsupported | unsupported |

For all 15 tested Paper targets, the runtime cells describe only the experimental combined JAR, not the four normal release artifacts. The smoke checks establish loader startup, selection, payload registration, and clean shutdown; they do not establish Jade handshake or provider/tooltip behavior. “Unavailable/unverified” for Spigot-family combinations means this project has no mapped artifact or reproducible test evidence; it is not a claim that every upstream server version is unavailable.
The normal release descriptor is Paper-specific. The experimental outer artifact uses a Bukkit
`plugin.yml` bootstrap, but that does not make the nested Mojang-mapped target payloads Spigot-compatible;
Spigot/CraftBukkit remapped artifacts and runtime behavior are not implemented.

### Jade wire eras (implementation and evidence are separate)

| Minecraft | Jade reference | Exchange/request contract implemented | Implementation/test status | Runtime evidence |
| --- | --- | --- | --- | --- |
| 1.21.0 | 15.1.5 | `server_ping_v1`; JSON config and live shearable-block list; legacy block/entity request shape | adapter, codecs, policy and collector tests pass; selected providers only | Paper 130 startup/selection/shutdown; client untested |
| 1.21.1 | 15.11.1 | `server_ping_v1` with provider IDs and legacy `SyncData` | adapter/codecs/policies pass; selected providers only | Paper 133 startup/selection/shutdown; client untested |
| 1.21.3 | 16.0.4 | `server_ping_v1`, primitive config map, provider IDs | adapter/codecs/policies pass; selected providers only | Paper 83 startup/selection/shutdown; client untested |
| 1.21.4–1.21.5 | 17.2.2 / 18.2.0 | `server_handshake` protocol 7; legacy block-state request | separate exact-version modules and codecs/tests pass | Paper builds 232 / 114 startup/selection/shutdown; clients untested |
| 1.21.6–1.21.8 | 19.0.1–19.3.2 | handshake protocol 8; exact-era request/effect codec shapes | separate exact-version modules and codecs/tests pass | Paper builds 48 / 32 / 60 startup/selection/shutdown; clients untested |
| 1.21.9–1.21.10 | 20.1.0 / 20.x | handshake protocol 9; NBT-bearing request sync data | separate exact-version modules and codecs/tests pass | Paper builds 59 / 130 startup/selection/shutdown; clients untested |
| 1.21.11 | 21.1.6 | handshake protocol 9; NBT-bearing request/provider era | exact-version module and codecs/tests pass | Paper 133 startup/selection/shutdown; client untested |
| 26.1.2–26.4 | 26.x | handshake protocol 9; per-target provider/NMS differences | existing four target projects and payload packaging pass | Paper builds 74 / 135 / 277 / 67 startup/selection/shutdown; clients untested |


Important exact cutoffs from the upstream source audit: Jade 19.0.1–19.1.1 still
sent `List<MobEffectInstance>`; Jade 19.2.0+ adds `updateTime` and `addTime` per
effect. Jade 21.0.1 still writes Redstone as top-level `Signal` NBT; 21.1.2+
uses the `minecraft:redstone` stream provider. Debug loot-table providers are
absent through Jade 21.1.6 and present in Jade 26.1+. The legacy and modern adapters still expose only selected provider subsets. The 1.21.5 switch from
block-class to block-entity-class provider registration and 1.21.9 additions
(`animal_owner` Component, shelf, `ITEM_NAME`) need individual parity review; they are not established by the smoke tests.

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

The Gradle catalogue retains the 11 non-buildable-as-normal-JAR Paper 1.21.x
metadata rows alongside the four normal 26.x target builds. Separate experimental
compatibility projects build the 11 exact 1.21 adapters for the combined artifact.
`1.21.2`, base version `26.1`, and `26.1.1` remain excluded. Exact Paper fixtures and
run evidence are listed in the experimental protocol matrix; these are not
Spigot-family mapping claims.

| Version family | Java floor | Paper | Purpur | Folia | Spigot / CraftBukkit | Current status |
| --- | --- | --- | --- | --- | --- | --- |
| 1.21.0, 1.21.1, 1.21.3–1.21.11 | 21 | experimental combined JAR startup/selection/shutdown passed on all 11 exact Paper fixtures | not tested | not tested | no build or runtime mapping proof | build/tests/package/lifecycle pass; client behavior untested |
| 26.1.2, 26.2, 26.3, 26.4 | 25 | experimental combined JAR nested/direct payload startup/load/shutdown passed on all four Paper fixtures; normal target JAR runtime untested | not tested | not tested | not verified | build/test + package scan passed; four normal target JARs remain distinct |
| 1.21.2, 26.1, 26.1.1 | — | no stable matching target in the audited catalogue | — | — | — | unavailable/excluded |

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

The experimental combined JAR has a Java 21 Bukkit bootstrap and exact allow-list. It selects direct Java 21 adapters for Paper 1.21.0, 1.21.1, and 1.21.3–1.21.11; direct Java 21-readable adapter classes for Paper 26.4; and a shared Java 21 wrapper for exact Paper 26.1.2/26.2/26.3 payloads. Those three full target plugin payloads are nested JAR resources and are loaded only for their matching version / Java 25 selection by Paper's plugin manager, under separate target plugin classloaders. This avoids duplicate application classes in the outer artifact and avoids the outer Paper remapper scanning Java 25 target bytecode on Java 21.

The outer artifact verifier checks Java 21 classfile ceilings, unique top-level classes, absence of bundled server/API packages, and presence of nested descriptors/entry points. CI real-server smoke for Build `49274858675` confirms Paper can load and stop all 15 selected target paths. The nested payload approach uses exact built target plugin classes; it is not evidence that any protocol/provider path or Jade client UI works. Reload-in-place and the 15 targets' provider behavior need matching-client tests.

The 1.21.0 adapter implements Jade 15.1.5 legacy ping and a matching-source live shearable-block collector; 1.21.1 and 1.21.3 implement their respective legacy ping eras. The 1.21.4–1.21.11 modules implement handshake/request eras with selected object-name, mob-growth, and visible potion-effect provider paths, bounded codecs, and fail-closed request policies. Jade-client behavior remains unverified. The four normal release artifacts and release workflow remain separate pending release qualification.

## Verification performed in this environment

- PR #6 remains open on the permitted Arena branch. The latest full real-server smoke run is Build
  `49274858675` on commit `9418c12`; all 15 Paper target smoke checks passed.
- Earlier CI failures were configuration/dependency issues (Gradle task classpath, Maven Central
  rate limit, and using Paper-only `getMinecraftVersion()`); each was corrected before the passing run.
- CI build includes the normal target builds/tests, all 11 1.21 adapter compile/test tasks, bootstrap/legacy codec-provider tests, isolated nested-payload packaging, outer artifact classfile/duplicate/server-class checks, and 15 real Paper smoke cases. On commit `dcc7588`, these build/test/package steps passed; the smoke step failed before the full matrix could be reported. The smoke tests validate adapter/payload loader startup and shutdown only.
- The workspace shell has no `java` executable, so source tests are run in GitHub Actions. PR run `49274858675` on commit `9418c12` uploaded the prior passing experimental plugin and per-server smoke logs/metadata. Artifact name `plugin-jars-3b24caa1f2dc1c792f9de9fb8e55087328c33431df330cb76c73a583039f2571` contains the JAR SHA-256 suffix. Jade client handshake, requests, tooltips, and Folia ownership remain untested.
- Paper loader startup/registration passed for the 15 tested Paper builds. Jade protocol behavior, reload-in-place, Spigot/CraftBukkit mappings, Purpur loader behavior, and Folia ownership remain unqualified. The four existing per-target JARs remain the only normal release outputs.

# Single-JAR compatibility audit (PR #6)

## Outcome

PR #6 is **not complete**, and this checkout does not demonstrate one JAR working
across Minecraft 1.21–26.4. The 1.21 rows previously added to the Gradle build
catalogue had no adapter implementations, while every project compiled the same
26.4-oriented NMS source. That is not a supported multi-version design. The
catalogue remains for research, but only the four existing 26.x implementations
are in the Gradle build/release graph. No 1.21 artifact is emitted.

The only checked-in 26.x output model is still four version-target JARs. The
single-JAR goal remains unproven; this document describes a candidate design and
its unverified pieces rather than claiming it works.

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
also the runtime version enforced by plugin startup. The latest PR Build check on commit
`3bb39bdea4366a9c0c14f5c4c32edad9b965d9e5` passed, including all four configured target builds,
tests, artifact scan, release manifest generation, and artifact upload.

A separate deterministic build-graph defect was also visible: the 11 new 1.21 projects were
included in `build`, `check`, artifact collection, and the release manifest but had only placeholder
directories. They inherited the shared 26.4 source set, which imports later NMS classes and Paper
APIs that do not exist in older server bundles (for example, newer `Identifier`,
`ShelfBlockEntity`, `CopperGolem`, and the 26.x loot API). The current change marks these catalogue
rows `buildable: false` and excludes them from Gradle project inclusion, build, CI artifacts, and
release metadata. This prevents an invalid compile path once the configuration issue is corrected.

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
project does not intentionally shade the server implementation. The current
build did not produce an inspectable JAR in this environment, so absence of
server classes from the final artifact remains to be confirmed by the added
artifact scan and CI output.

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
| 26.1.2–26.4 | 26.x | handshake `9` | modern request/provider era; NMS signatures differ by minor | code exists in four target projects; current PR build failed |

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
| 26.1.2, 26.2, 26.3, 26.4 | 25 | four Paper dev-bundle targets in build graph | not tested | not tested | not shown available/compatible by this audit | separate target-JAR build code; PR CI failed; runtime not verified here |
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

A possible one-file design would require all of the following, none yet
prototyped end-to-end:

1. A Java-21 Bukkit-only entry point and common protocol/provider model using no
   static NMS, CraftBukkit, Paper lifecycle, or Folia types.
2. Version adapters compiled separately against each exact server bundle, with
   unique adapter package/class names and a reflective/lazy selector so the JVM
   does not resolve unselected NMS symbols.
3. Separate adapter builds for Mojang-mapped Paper-family servers and
   Spigot-obfuscated runtimes, merged into one archive only after checking the
   remapped class references and avoiding class/package collisions.
4. A descriptor/command path based on Bukkit `plugin.yml` and Bukkit command
   APIs; Paper/Folia lifecycle and scheduler integrations loaded only after
   capability detection.
5. A single artifact build that inspects all entries and proves no server API,
   CraftBukkit, or Minecraft implementation classes are bundled.
6. Real startup tests on both a 1.21 server and a 26.x server before extending
   the adapter set. No such server test was possible in this environment.

A Java-21 classfile can run on Java 25, so the common layer does not inherently
need Java-25 bytecode. That alone does not solve the NMS mapping/API split.
Multi-release JARs or embedded adapter archives must not be assumed safe without
class-loading and plugin lifecycle tests; neither approach is implemented here.

## Verification performed in this environment

- PR metadata and GitHub checks inspected. Build check failed in the Gradle Build
  step; exact hosted log is unavailable due the signed log host being unreachable.
- Static source audit found the unimplemented 1.21 targets were being sent into
  the shared-source build graph; they are now excluded until adapters exist.
- Java 21 and Java 25 runtimes were obtained from `jdk4py` for local inspection,
  but those wheels provide runtime binaries without `javac`. The repository wrapper's
  executable bit has been fixed; its Gradle 9.9.3 download still fails because
  `services.gradle.org` terminates TLS from this environment.
- The latest PR CI workflow completed successfully for the four configured 26.x targets. Its `check`
  lifecycle includes JUnit and the `verifyNoServerClassesInPluginJar` scan; artifact discovery and
  upload also succeeded. This is build/test evidence, not server runtime evidence.
- No local Gradle run, manual JAR inspection, or live Paper/Purpur/Folia/Spigot/CraftBukkit server,
  Jade client, disconnect, multi-region, or shutdown test was performed. CI uploaded four distinct
  target JARs, not a universal JAR.
- The 1.21 targets, Bukkit-only entry point, Spigot mapping output, and single-JAR design remain
  unimplemented/unverified.

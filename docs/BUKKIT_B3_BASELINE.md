# B3 real-server baseline: spigot-26.4 and craftbukkit-26.4 (PASS 1)

Status: PASS 1 evidence for the two Bukkit-family real-server baseline cells.
This document is the single evidence location for B3 (the prep history in
`docs/BUKKIT_B2_PREP.md` stays prep-only; its note that the real non-Paper paths
"remain unexecuted until the input checklist ... is supplied and verified" is
superseded here for exactly these two cells).

Scope enforced this pass: **no tuple registration, no pilot, no client work.**
Both cells must prove, per the B3 contract: pinned-hash boot → plugin load →
fail-closed denial → zero channels → clean stop.

## Pinned operator inputs (SHA-256 verified before first boot)

| Input | Spigot 26.4 | CraftBukkit 26.4 |
| --- | --- | --- |
| Source URL | `https://raw.githubusercontent.com/DarkSpirit006/paper-server-jars/main/Spigot/spigot-26.4.jar` | `https://raw.githubusercontent.com/DarkSpirit006/paper-server-jars/main/CraftBukkit/craftbukkit-26.4.jar` |
| SHA-256 | `779450d3e7d4c1412dd3347941df60de5d775856124e4a992fa4aa701edf6028` | `3ee2e0dfa2e0ff2247365ad9083ba2cb6d476dd06f076ff1b217d5b2c5e0cf02` |
| Size | 87,546,722 bytes | 87,218,813 bytes |
| Git blob | `a8313c2fcb2c2e9f3a3850071fc5177cbbfcd97e` | `9d266eae91704b9e71c17b8597135789309e306f` |
| Repo commit | `eaeae4890dea63ce4774f720f95871abecd5c81f` (file added here) | `10f870d3ce86ef422993d8b2a7d1d16b38449c33` (file added here) |
| Embedded `versions.list` inner JAR | `spigot-26.4-R0.1-SNAPSHOT.jar`, sha256 `99615a87ba668129724c6a0806a7a4caee64ff6d92a68e808e742c020801af33` | `craftbukkit-26.4-R0.1-SNAPSHOT.jar`, sha256 `e7b7e2a322e2f9e673a3774376fcba990c65e476c9599b0f4f5cec8aa83c00ee` |
| API artifact | `spigot-api-26.4-R0.1-SNAPSHOT` (`bcd93430…`) | `spigot-api-26.4-R0.1-SNAPSHOT` |
| Built | 2026-12-14 | 2026-12-14 |
| Runtime Java | 25 (class major 69) | 25 (class major 69) |

Both files are present at the single repo HEAD used by CI, so the workflow fetches
one ref and re-checks both SHA-256 values before any boot; the smoke script
re-verifies each SHA-256 again before starting the JVM (mismatch = cell failure;
an unpinned JAR is never booted).

**BuildTools/BuildData/Bukkit/CraftBukkit/Spigot revision numbers: unknown.** They
were not supplied with the pins and are not recorded in the artifacts beyond the
content hashes above. Provenance for this pass is: content hash + repo commit +
embedded `R0.1-SNAPSHOT` evidence. If a revision number surfaces later it can be
appended here; this is not blocking.

## Bootstrap library verification verdict

**The bootstrap self-verifies; the per-library pre-verification branch was not
triggered.** Both JARs are first-run bootstrap JARs
(`Main-Class: org.bukkit.craftbukkit.bootstrap.Main`) carrying
`META-INF/libraries.list` (81 lines Spigot / 78 lines CraftBukkit, format
`<sha256> *<name>.jar`) and `META-INF/versions.list` (inner-JAR hashes in the
table above). Bytecode inspection of `org.bukkit.craftbukkit.bootstrap.Main`
shows SHA-256 extraction verification end to end:

- `MessageDigest.getInstance("SHA-256")` + `DigestOutputStream` while extracting,
- failure text `Expected file %s to have hash %s, but got %s%n` followed by
  `Failed to extract server libraries, exiting`,
- `checkAndExtractJar` / `readAndExtractDir` / `extractJar` for both library and
  version entries, honoring `bundlerMainClass` / `bundlerRepoDir` /
  `bundlerReadOnly`, then URLClassLoader → `ServerMain` → `org.bukkit.craftbukkit.Main`.

Runtime corroboration: each cell's log contains the pinned inner-JAR extraction
line (`Unpacking spigot-26.4-R0.1-SNAPSHOT.jar …` / `Unpacking
craftbukkit-26.4-R0.1-SNAPSHOT.jar …`) before startup; a hash mismatch would have
aborted before `Done (`. Top-level pinned JARs are still SHA-256-checked by the CI
fetch step and again by the smoke script before the first boot.

## Observed runtime identities (bytecode-proven)

`CraftServer` constructor: `bukkitVersion = Versioning.getBukkitVersion()` (reads
`META-INF/maven/org.spigotmc/spigot-api/pom.properties` → `version`) and
`serverVersion = CraftServer.class.getPackage().getImplementationVersion()` (the
inner JAR manifest). `getName() = console.getServerModName()`;
`getVersion() = serverVersion + " (MC: " + console.getServerVersion() + ")"` where
`MinecraftServer.getServerModName()` is the BuildTools flavor constant and
`getServerVersion() = SharedConstants.getCurrentVersion().name()`.

| Getter | Spigot cell | CraftBukkit cell |
| --- | --- | --- |
| `Bukkit.getName()` | `Spigot` (constant in `MinecraftServer.getServerModName`) | `CraftBukkit` (constant) |
| `Bukkit.getVersion()` | `4678-Spigot-5a3158f-c0953e4 (MC: 26.4)` | `4678-Bukkit-c0953e4 (MC: 26.4)` |
| `Bukkit.getBukkitVersion()` | `26.4-R0.1-SNAPSHOT` | `26.4-R0.1-SNAPSHOT` |
| Manifest `Implementation-Version` | `4678-Spigot-5a3158f-c0953e4` | `4678-Bukkit-c0953e4` |

Server brand/version log lines (captured per cell):

```
This server is running Spigot version 4678-Spigot-5a3158f-c0953e4 (MC: 26.4) (Implementing API version 26.4-R0.1-SNAPSHOT)
This server is running CraftBukkit version 4678-Bukkit-c0953e4 (MC: 26.4) (Implementing API version 26.4-R0.1-SNAPSHOT)
```

Neither JAR contains a `git-Spigot-`/`git-CraftBukkit-` string anywhere (verified
by full-stream search), while `BukkitCoordinateParser` accepts only
`^git-Spigot-<7-40 hex>[…] \(MC: x.y[.z])$` / `^git-CraftBukkit-…$`.

## Preflight verdict (exact, fail-closed)

Because the official identity does not satisfy the exact-coordinate grammar,
`BukkitCoordinateParser.parse` rejects before adapter selection, and
`BukkitBootstrap.reject` logs `SEVERE [JadeBridgeBukkit] <reason>` then disables
the plugin (`disableSelf()` → `pluginManager.disablePlugin`). No channel code is
ever reached (the Bukkit side registers no channels; only the Paper universal JAR
registers the five `jadebridge*` channels).

Exact denial lines asserted by the cells (substring-stable, level-agnostic):

```
[JadeBridgeBukkit] Unknown or custom server identity 'Spigot' / '4678-Spigot-5a3158f-c0953e4 (MC: 26.4)'; only exact official Spigot or CraftBukkit coordinates are eligible.
[JadeBridgeBukkit] Unknown or custom server identity 'CraftBukkit' / '4678-Bukkit-c0953e4 (MC: 26.4)'; only exact official Spigot or CraftBukkit coordinates are eligible.
```

This is a denial of adapter activation with no coordinate-level evidence for
(spigot, 26.4) or (craftbukkit, 26.4) — the identity does not even parse to a
coordinate, so nothing can be selected, registered, or opened. The selector's
`No qualified Bukkit-family adapter is registered for …` verdict is *not* reached
in this pass; reaching it requires the pass-2 grammar reconciliation below.

Zero-channel evidence per cell: the denial line, the plugin self-disable line
(`Disabling JadeBridgeBukkit v…` — CraftBukkit unregisters a plugin's channels on
disable), and absence of any activation marker
(`Experimental JadeBridge adapter active …`, `adapter registered;`,
`target payload enabled …`). Clean shutdown: exit 0 + `Stopping server`, and no
`SEVERE`/`ERROR` log lines other than the expected `[JadeBridgeBukkit]` denial.

## Per-cell results (CI)

**Confirmed green:** run
[`50039337894`](https://github.com/DarkSpirit006/JadeBridge/actions/runs/50039337894)
(`pull_request` event, head `21c6ed6`) — step "Run real Bukkit-family baseline
smoke cells (spigot-26.4, craftbukkit-26.4)" → success, alongside all prior
steps (build, audits, skeleton + dry-runs, 15 Paper cells, CodeFactor).

Two sequential cells on Java 25 (`$JAVA_HOME_25_X64`), run by
`scripts/smoke-experimental-platform.sh` with `SERVER_BOOTSTRAP_KIND=direct-jar`,
`EXPECT_ADAPTER=disabled`, `EULA_ACCEPTED=yes`. Each cell asserts every line
below by exact grep (the step fails if any is missing), and the full capture is
written to `build/smoke/<cell>/runtime-evidence.txt` (uploaded in the
`runtime-smoke-logs-50039337894` artifact) plus the job step summary:

`spigot-26.4` (pinned bootstrap JAR sha256
`779450d3e7d4c1412dd3347941df60de5d775856124e4a992fa4aa701edf6028`):

```
Unpacking spigot-26.4-R0.1-SNAPSHOT.jar to …/bundler/versions/spigot-26.4-R0.1-SNAPSHOT.jar
This server is running Spigot version 4678-Spigot-5a3158f-c0953e4 (MC: 26.4) (Implementing API version 26.4-R0.1-SNAPSHOT)
[JadeBridgeBukkit] Enabling JadeBridgeBukkit vpr.7
[JadeBridgeBukkit] Unknown or custom server identity 'Spigot' / '4678-Spigot-5a3158f-c0953e4 (MC: 26.4)'; only exact official Spigot or CraftBukkit coordinates are eligible.
[JadeBridgeBukkit] Disabling JadeBridgeBukkit vpr.7
Done (…)! … Stopping server
```

`craftbukkit-26.4` (pinned bootstrap JAR sha256
`3ee2e0dfa2e0ff2247365ad9083ba2cb6d476dd06f076ff1b217d5b2c5e0cf02`):

```
Unpacking craftbukkit-26.4-R0.1-SNAPSHOT.jar to …/bundler/versions/craftbukkit-26.4-R0.1-SNAPSHOT.jar
This server is running CraftBukkit version 4678-Bukkit-c0953e4 (MC: 26.4) (Implementing API version 26.4-R0.1-SNAPSHOT)
[JadeBridgeBukkit] Enabling JadeBridgeBukkit vpr.7
[JadeBridgeBukkit] Unknown or custom server identity 'CraftBukkit' / '4678-Bukkit-c0953e4 (MC: 26.4)'; only exact official Spigot or CraftBukkit coordinates are eligible.
[JadeBridgeBukkit] Disabling JadeBridgeBukkit vpr.7
Done (…)! … Stopping server
```

Per cell, additionally asserted: `activation_markers=absent` (no
`Experimental JadeBridge adapter active …`, no `adapter registered;`, no
`target payload enabled …`), the `test-metadata.txt` identity/version/Java
checks (`expect=disabled`, plugin SHA matches), and zero `SEVERE`/`ERROR` log
lines other than the expected `[JadeBridgeBukkit]` denial. Both cells exited 0
(plugin JAR SHA-256
`070070f3f731144fb1911fd019fe3ac5196c4700e57d389eab28df845b0759ae`).

CI note: the run's fetch step initially failed because upstream
`paper-server-jars` restructured its tree (root `paper-*.jar`/`mojang_*.jar`
moved under `Paper/`/`Mojang/`); commit `21c6ed6` repointed the checkout, the
pinned SHA-256 list, and the 15 `run_smoke` arguments to the new paths. All 23
pinned paper/mojang SHA-256 values were re-verified byte-for-byte under the new
layout before the green run — the 15 Paper cells remain on identical artifacts.

The JVM dry-run probes for both families stay in place and still assert
`BUKKIT_DRY_RUN_RESULT platform=… expectation=disabled actual=disabled`.

## Pass-2 checklist (documentation only this pass)

1. **Parser identity-grammar reconciliation (blocker for registration).** The
   pinned official 26.4 identities (`4678-Spigot-5a3158f-c0953e4`,
   `4678-Bukkit-c0953e4`) do not match the `git-Spigot-`/`git-CraftBukkit-`
   grammar the parser was written against (the JVM dry-runs use synthetic
   `git-Spigot-<hex>` identities). Before any tuple can be registered, widen or
   replace the grammar to recognize the real pinned identities, with tests — a
   pass-2 change, out of scope for PASS 1 (no production Java touched here).
2. **Registration tuple form** (after item 1): coordinate shape
   `(spigot|craftbukkit, 26.4, 26.4-R0.1-SNAPSHOT, java ≥ 21)` through
   `QUALIFIED_ADAPTERS` — currently `Map.of()` (15 `addPaper` entries unchanged).
3. **Spigot-vs-craftbukkit family detection.** Not built this pass (both deny
   today). Research starting point for pass 2: `org.spigotmc.*` class presence in
   the running server (the current flavor signals are the
   `MinecraftServer.getServerModName()` constant and the version-string prefix
   `4678-Spigot-…` vs `4678-Bukkit-…`).
4. **Pilot run-book pointer:** `docs/BUKKIT_B2_PREP.md` (JVM dry-run recipe and
   input checklist) + `docs/BUKKIT_ARTIFACT_FEASIBILITY.md` (artifact design and
   operator run-book sections).
5. **Client slice requirements** for a pilot, including a Jade 26.4 client
   artifact — no client work this pass; no claims beyond lifecycle smoke.
6. **Provenance addendum:** append BuildTools/BuildData revision numbers if they
   surface (unknown today; see pinned-inputs note).

## Invariants attested for this increment

- `PlatformSupportRegistry` still has exactly 15 `addPaper` entries;
  `QUALIFIED_ADAPTERS = Map.of()`; zero production descriptors; no claims.
- `scripts/smoke-experimental-paper.sh` byte-identical (sha256
  `1021e14392cfa0693fa97d58fc0208ad4fdb02cb0c7e7dd5946d57f8d235193d`); the 15
  Paper cells untouched; Paper artifact remains
  `e362ec9dbe746a32dd9a5dea5b193f34a6d921924136ad350612bd5f48a2f841`.
- No production Java touched: the delta is scripts/CI/docs only, so both artifact
  hashes are unchanged from PR #7 (Bukkit skeleton
  `070070f3f731144fb1911fd019fe3ac5196c4700e57d389eab28df845b0759ae`).
- PR #6 evidence stays at `e4765044f92253e768ba57f7188544bc8e723dcd`; historical
  line references in `docs/BUKKIT_ARTIFACT_FEASIBILITY.md` and the PR #6 sections
  of runtime/protocol docs untouched.

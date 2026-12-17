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

---

## Pass-2a results (B3 Bukkit qualification; PR #7 branch `arena/23562536-jadebridge`)

Pass-2a registers the two owner-approved Bukkit-family tuples at lifecycle level, flips both
real-server cells to ACTIVE assertions, and extends the JVM probes to prove both activation
and default-deny. No Jade client ran anywhere in this pass.

### Confirmed tuple form and javaFloor

| Field | Value | Derivation |
| --- | --- | --- |
| artifactKind | `BUKKIT_FAMILY` | B3 scope; paper-family cells untouched |
| families | `SPIGOT`, `CRAFTBUKKIT` | `BukkitAdapterSelector` — exactly two entries |
| minecraftVersion | `26.4` | exact match; no prefix/wildcard behavior |
| apiRevision | `26.4-R0.1-SNAPSHOT` | exact `MC-R0.x-SNAPSHOT` parser requirement |
| javaFloor | **21** | max(class-file major of skeleton = 65 → Java 21, `options.release=21`; exact-target `spigot-api-26.4-R0.1-SNAPSHOT` `org/bukkit/Bukkit.class` major **61** → Java 21; bootstrap JAR is Java 8 → below both) = **21** |
| descriptorEra | `jade-protocol-9` | skeleton descriptor era; the descriptor resource does not exist (fail-closed) |
| className | `com.darkspirit69.jadebridge.bukkit.JadeBridgeBukkitPlugin` | data only; `Class.forName` is forbidden by the bytecode audit |

The pinned `spigot-api-26.4-R0.1-SNAPSHOT.jar` (sha256
`bcd93430d90f84b7c4dc735ed95c16da90cff3e64bc5c4157f3fa9d8b4a927f4`) was recovered from the
pinned Spigot bootstrap's embedded `META-INF/libraries/` and is byte-identical to the pass-1
pin. The exact-target server jars run class-file major 69 (Java 25 runtime only — not a
floor input). Registry gate: BUKKIT tuples require build, artifact, startup, and shutdown
evidence; the four client-facing categories stay `NOT_TESTED` and are never inferred.

### Parser grammar decision

`BukkitCoordinateParser` classifies by `Bukkit.getName()` **first**, then applies only the
family-matched grammar (cross-pairing such as CraftBukkit + `git-Spigot-…` now denies):

- `SPIGOT`: `git-Spigot-<hex>` **or** `<digits>-Spigot-<hex> (MC: <ver>)`
- `CRAFTBUKKIT`: `git-CraftBukkit-<hex>` **or** `<digits>-Bukkit-<hex> (MC: <ver>)`
- build segment: `[0-9a-f]{7,40}` optionally `-<hex>`; MC component must equal the exact
  target (`MC-R0.x-SNAPSHOT` for the registered coordinate, otherwise "does not exactly
  target" denial)
- anything else (Purpur/Paper/Folia/unknown names, other grammars, garbage, truncated) fails
  closed with the existing verdict texts

Tests: `BukkitCoordinateParserTest` — the two captured Spigot 26.4 identity strings
(`4678-Spigot-5a3158f-c0953e4 (MC: 26.4)`, `4678-Bukkit-c0953e4 (MC: 26.4)`) as literals,
legacy `git-…` forms, ineligible derivatives, cross-family pairings, garbage, and
truncated-build negatives; `BukkitBootstrapTest` — cross-check, unknown-name, mismatch, and
absence-denial rows; `BukkitRejectionProbe` — JVM CI probe rows for both flavors.

### Family detection (fail-closed cross-check)

`BukkitBootstrap` derives the family from the flavor constant only (`"Spigot"` → SPIGOT,
`"CraftBukkit"` → CRAFTBUKKIT; anything else = unknown-identity denial) and cross-checks it
against `org.spigotmc.SpigotConfig` presence via `PlatformFacade.serverClassPresent`:
SPIGOT requires the class present, CRAFTBUKKIT requires it absent — mismatch denies before
selection. The pinned Spigot inner jar contains the `org.spigotmc` package; the CraftBukkit
inner jar contains zero `org.spigotmc` classes (pass-1 bytecode observation). Paper/Purpur
names are never absorbed.

### Registered claims (exactly two)

| Server coordinate | Claim |
| --- | --- |
| Spigot 26.4 (bukkit) | Spigot 26.4 (bukkit): adapter active — lifecycle evidence, no Jade-client verification |
| CraftBukkit 26.4 (bukkit) | CraftBukkit 26.4 (bukkit): adapter active — lifecycle evidence, no Jade-client verification |

Rows live in the README compatibility table ("Bukkit-family claims") and in
`docs/PLATFORM_SUPPORT_REGISTRY.md` ("Registered claims"); `BukkitClaimsConsistencyTest`
keeps both equal to the registry's BUKKIT tuples, mechanically.

### CI cell assertions (pass-2a)

Both cells run with `EXPECT_ADAPTER=active`: pre-boot SHA-256 gates unchanged (pass-1 pins),
plus `adapter_active_line`, `adapter_registered_line`, `channel_registration_line`
(`Jade channels registered: jade:client_handshake, …`), absence of any fail-closed verdict,
zero `SEVERE`/`ERROR` lines, no self-disable before `Stopping server`, and clean stop.
Negative probes moved to Purpur (`EXPECT_ADAPTER=disabled` gate) and JVM dry-runs now cover
both states: spigot/craftbukkit 26.4 `active` (selection + lifecycle activation, five
channels) and spigot/craftbukkit 26.3 `disabled` (default-deny).

### Client pin (task 6) — BLOCK-REPORTED

An official Jade build for MC 26.4 **could not be pinned with a verifiable SHA-256** from
this environment, so no client artifact is pinned here and pass-2b stays blocked on client
sourcing:

- `gh api repos/Snownee/Jade/releases` → **0 releases** (the repository publishes no GitHub
  release assets at all; tags such as `neoforge-26.4.1`/`neoforge-26.4.2` carry no assets).
- Jade's primary distribution is Modrinth; `api.modrinth.com` / `modrinth.com` / CurseForge
  are outside this environment's allowed hosts (fetch attempt failed) and Modrinth publishes
  SHA-1/SHA-512 only — never SHA-256 — so even page metadata would not satisfy the pin rule.
- No published checksums file for a Jade 26.4 artifact was located on any reachable host.

This block does not fail pass-2a (per the owner decision); it gates pass-2b only.

### Pass-2b checklist (client vertical slice)

- [x] Unblock client sourcing — **DONE (pass-2b prep)**: operator's agent verified the pin
      below locally (SHA-256 + Modrinth-published SHA-512/SHA-1 all match); recorded verbatim
      in the "Pass-2b client pin" section.
- [x] Pin the client JAR beside the server JARs in the B3 doc (same provenance discipline) —
      **DONE**: see "Pass-2b client pin" below.
- [ ] Stand up the Fabric client harness against each active cell (real handshake,
      `request_block`, `request_entity`, server response decode, tooltip render) — package
      ready (`B3_OPERATOR_CLIENT_SLICE.md` + `scripts/operator-slice.sh`); session NOT_RUN.
- [ ] Promote handshake/requests/visibleBehavior evidence from `NOT_TESTED` only if those
      runs pass; otherwise the lifecycle-only claims stand unchanged.
- [ ] No claim wording changes without client-run evidence.

### Pass-2b client pin (recorded input; verified by the operator's agent)

Local SHA-256 and the Modrinth-published SHA-512/SHA-1 all match. Recorded verbatim:

- **Jade-mc26.4-Fabric-26.4.2.jar**, 1,115,076 bytes
  https://cdn.modrinth.com/data/nvQzSEkH/versions/kLlEF7fh/Jade-mc26.4-Fabric-26.4.2.jar
  sha256 `2b50fed8891b32b71cda6a062ae6d0b328f650392d2df8986072637f4c43c522`
  sha512 `c645d9cce35f86179fd3b0822b846d68458fe19bfbda43d54268df3cf0a9d5fc8b990af78f2ce38806b238f450bf443d36d5b82aaa86fce81ac5533b5f8dd772`
  sha1 `ee5a5e6d6ca905e869075f9d9f654dad4b505675`
  Modrinth: project `nvQzSEkH`, version `kLlEF7fh`, "[Fabric 26.4.X] 26.4.2"
- Alternate recorded (not required): `Jade-mc26.4-NeoForge-26.4.2.jar`, version `HIAiPuI0`,
  sha512 `53a2d35388abaaa24af984ac6ce0ffae937790809b605c7f33ebe3e80b6a795816620b509869444c23fc787d6522020142018546ae0ab3c9842d7a2e3d5a40ff`
- Lineage caveat: source-pin `e7e78d9f` vs release tag not mechanically resolvable; **the
  hash pin is the authority**.

Companion pins for the session: Fabric loader **0.20.1**
(<https://github.com/FabricMC/fabric-loader/releases/tag/0.20.1>) via the official
<https://fabricmc.net/use/installer/>, vanilla client **26.4** via the official launcher, and
the pass-2a server inputs (`spigot-26.4.jar` `779450d3…6028`, skeleton `6bc66a34…02fe`).

### Pass-2b run-book audit (`docs/JADE_CLIENT_VALIDATION.md`)

Covered before this increment (verified, not re-authored):

- Protocol-9 era row for 26.1.2–26.4 (Paper subset pointer to `JADE_FEATURE_MATRIX.md`).
- Reproducible manual run steps 1–6, including the `Quarry Chest` anvil rename, the exact
  `/summon minecraft:cow ~ ~ ~ {Age:-1200}` and
  `/effect give @e[type=minecraft:cow,sort=nearest,limit=1] minecraft:speed 30 0 false`
  commands, and the mention of out-of-range / unloaded-chunk / disconnect-rejoin repeats.
- The seven-row report template and the never-carry-a-pass-across-eras rule.

Gaps found and added this increment (new `## Bukkit-kind manual profile: spigot-26.4 cell
(protocol 9, descriptorEra 26_4)` section):

- No bukkit-kind section at all (the doc was Paper-only) → added, scoped to the single
  spigot-26.4 target with artifactKind `BUKKIT_FAMILY` and descriptorEra `26_4`.
- Provider set pointed at the full Paper 26.x subset → added the exact **8 era26_4 pure
  providers** (3 block: `minecraft:brewing_stand`, `minecraft:beehive`,
  `minecraft:hopper_lock`; 5 entity: `minecraft:mob_growth`, `minecraft:mob_breeding`,
  `minecraft:zombie_villager`, `minecraft:waxed`, `minecraft:entity_health`) with wire IDs.
- No channel names → added all five (`jade:client_handshake`, `jade:request_block`,
  `jade:request_entity`, `jade:server_handshake`, `jade:receive_data`) plus the three
  server-log activation markers.
- No per-provider expected values with Jade-source citations → added, cited line-by-line to
  `Snownee/Jade@e7e78d9f` (same rigor as the codec work), including the known tadpole
  age-lock B2 gap and the health `0F`-emission and waxed `-2L` errata.
- Negative controls lacked explicit expected outcomes → added a three-row expected-outcome
  table for this lifecycle-only build.
- No statement of the current-build handshake expectation → added (unanswered handshake is
  the correct lifecycle-only outcome; client-local tooltips are not request-path evidence).

Operator package: **`docs/B3_OPERATOR_CLIENT_SLICE.md`** (self-contained: client setup,
one-command server run, hash-before/after, artifact paths, seven-row template) plus
**`scripts/operator-slice.sh`** (interactive hash-gated harness; CI assertion path
`scripts/smoke-experimental-platform.sh` unchanged).

### Pass-2b session checklist (status: NOT_RUN)

No client session has been executed. All operator rows stay NOT_RUN until a recorded session.

| # | Item | Status |
|---|---|---|
| 1 | Client sourcing + hash pin recorded | DONE (pass-2b prep) |
| 2 | Operator machine ready (Java 25, launcher 26.4, Fabric 0.20.1 profile) | NOT_RUN |
| 3 | Jade SHA-256 verified before install | NOT_RUN |
| 4 | Server hash-before + boot + three activation markers | NOT_RUN |
| 5 | Client join + handshake observation recorded | NOT_RUN |
| 6 | Block request (Quarry Chest) recorded | NOT_RUN |
| 7 | Entity request (baby cow + Speed) recorded | NOT_RUN |
| 8 | Negative controls ×3 recorded | NOT_RUN |
| 9 | Hash-after both JARs unchanged | NOT_RUN |
| 10 | Report filled + evidence bundle retained | NOT_RUN |

### Pass-2a CI results (run 50070730840, commit `d0fbe8461c9f231d7802c9efd593bb782bc8ff59`)

Run: <https://github.com/DarkSpirit006/JadeBridge/actions/runs/50070730840> — **success**
(all steps green; CodeFactor "No issues found").

- **Paper artifact** (`JadeBridge-experimental-bukkit-paper-26.4.jar`):
  `b002da46faa8066fff013c25a2415fe8c886d69cc276fefa7713a1bf3efa3cc8`
  (pass-1 was `e362ec9dbe746a32dd9a5dea5b193f34a6d921924136ad350612bd5f48a2f841`).
  Delta source: `bukkit-core` production changes shaded into the Paper JAR — the
  `PlatformFacade` seam (`serverClassPresent`, `registerJadeChannels`, `unregisterJadeChannels`)
  and `PlatformSupportRegistry` (BUKKIT lifecycle gate + the two `addBukkit` entries, 15→17).
  All **15 Paper cells stayed green on the new hash** (per-cell notices emitted).
- **Bukkit artifact** (`JadeBridge-experimental-bukkit-b1-skeleton.jar`):
  `6bc66a3455c7f6e245a85f84cc3c62c68e18887cd8050e74690ad59c786302fe`
  (pass-1 was `070070f3f731144fb1911fd019fe3ac5196c4700e57d389eab28df845b0759ae`).
  Delta source: `bukkit-plugin` production changes — parser, bootstrap (cross-check +
  activation), selector (two registered tuples), plugin `onDisable` deactivate, facade impl.
- **Both B3 cells green, ACTIVE**:
  `spigot-26.4 … adapter active … lifecycle only, no Jade-client test` (pinned bootstrap
  `Spigot/spigot-26.4.jar` sha256 `779450d3e7d4c1412dd3347941df60de5d775856124e4a992fa4aa701edf6028`)
  and `craftbukkit-26.4 … adapter active …` (pinned bootstrap
  `CraftBukkit/craftbukkit-26.4.jar` sha256 `3ee2e0dfa2e0ff2247365ad9083ba2cb6d476dd06f076ff1b217d5b2c5e0cf02`)
  — both pre-boot SHA-256 gates unchanged from pass-1 pins.
- JVM probes green: rejection probe (activation + default-deny rows), harness dry-runs
  (spigot/craftbukkit 26.4 active and 26.3 disabled), bytecode audit,
  `Registered Bukkit-family adapters: 2`, claims-vs-registry consistency test,
  `New B1 pure-core JUnit classes: 18`.
- Negative input gates green (Paperclip, purpur active-adapter, missing JAR, EULA, SHA-256).

### Pass-2a artifact hashes (final)

| Artifact | Pass-2a SHA-256 | Pass-1 SHA-256 |
| --- | --- | --- |
| Paper combined JAR | `b002da46faa8066fff013c25a2415fe8c886d69cc276fefa7713a1bf3efa3cc8` | `e362ec9dbe746a32dd9a5dea5b193f34a6d921924136ad350612bd5f48a2f841` |
| Bukkit skeleton JAR | `6bc66a3455c7f6e245a85f84cc3c62c68e18887cd8050e74690ad59c786302fe` | `070070f3f731144fb1911fd019fe3ac5196c4700e57d389eab28df845b0759ae` |

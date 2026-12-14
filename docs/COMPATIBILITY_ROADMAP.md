# Compatibility research and staged implementation plan

**Status:** implementation/evidence roadmap. Paper 1.21.0, 1.21.1, 1.21.3–1.21.11 and 26.1.2–26.4 now have exact experimental adapters, build/tests, and Paper startup/lifecycle smoke evidence on PR #6. This does not claim Jade-client behavior or non-Paper compatibility. Keep unsupported combinations fail-closed until their gates below pass.

## Executive finding

“Every version” is not one compatibility switch. JadeBridge currently combines at least four independent compatibility axes:

1. **Minecraft server symbols and mappings:** the shared provider/request implementation contains extensive `net.minecraft.*` and direct CraftBukkit references. Eleven separate experimental 1.21 compatibility projects and the four normal 26.x targets compile against exact Paperweight bundles; the 1.21 catalogue rows remain non-buildable as normal target JARs. A Paper/Mojang-mapped compile is not proof of Spigot runtime mappings.
2. **Jade wire contract:** the target catalogue spans multiple wire eras, including legacy `server_ping_v1`, handshakes 7/8/9, and provider/data differences within an era. Version selection cannot safely map every server to one codec.
3. **Plugin loader and API surface:** the regular descriptor is Paper-specific and shared sources use Paper lifecycle, command, reload, logger, and scheduler APIs. The experimental Bukkit bootstrap and its direct/nested Mojang-mapped payload paths have passed build/tests and Paper loader/lifecycle smoke on 15 exact builds; this does not produce a Spigot-remapped artifact or establish client protocol behavior.
4. **Threading and lifecycle:** Folia support needs region ownership correctness for every read and callback, not just presence of Folia scheduler calls. Shutdown/disconnect races and cross-region work need runtime tests.

Therefore broad support must be delivered as a **verified matrix**, not by relaxing `AdapterSelector`. A single experimental JAR can remain the goal for Paper targets where classfile/API/mapping constraints permit it; it is not an assumption for Spigot/CraftBukkit or every historical server.

### Previously advertised server-family claims

The PR base (`bb43f6e`) README claimed the same target JARs supported Paper, Purpur, and Folia, and its descriptor set `folia-supported: true`. The current PR intentionally retracts those claims: startup now selects only exact Paper identity, the normal descriptor sets `folia-supported: false`, and Purpur/Folia fail closed. This is a compatibility-claim regression relative to `main`, not evidence that a measured working runtime regressed—the base claim had no matching Purpur/Folia qualification matrix. Keep the fail-closed behavior until exact-family runtime/client gates pass. No equivalent prior Spigot/CraftBukkit support claim was found.

## Research baseline from this checkout

- `gradle/targets.gradle` retains 15 rows: 11 non-buildable-as-normal-JAR 1.21.x catalogue entries (1.21.0, 1.21.1, and 1.21.3–1.21.11) plus four normal buildable 26.x targets (26.1.2, 26.2, 26.3, 26.4). The 11 separate experimental `compat-mc1_21_*` projects compile/test those 1.21 adapters for the combined artifact. 1.21.2, 26.1, and 26.1.1 remain excluded. “All catalogue versions” must not be interpreted as all Minecraft releases.
- Normal CI still builds the four distinct 26.x release JARs. The separate experimental combined artifact has a Java 21 Bukkit bootstrap, direct adapter modules for all 11 covered 1.21 rows, nested exact-target payloads for 26.1.2/26.2/26.3, and a direct 26.4 adapter. The 1.21 adapters serve selected Jade handshake/request/provider behavior; they do not claim full provider parity or verified Jade-client behavior. PR Build run `49274858675` passed build/tests, packaging and Paper lifecycle smoke for 15 exact fixtures on the same experimental JAR.
- The selector is deliberately Paper-only. 1.21 adapters target Java 21; 26.1.2–26.4 target Java 25. The experimental classfile cap is Java 21 (major 65) for older Paper remappers. The 1.21.0 legacy ping now computes the shearable block list from live loot-table registry data; this remains unverified against a real Jade client.
- The Jade 16.0.4 `server_ping_v1` adapter and all Paper 1.21.4–1.21.11 handshake-era adapters have bounded codecs/policies and provider subset implementations with unit coverage. The 1.21.11 adapter now advertises Jade 21.1.6 `minecraft:redstone` and encodes comparator output / calibrated-sensor input as the upstream VarInt stream. CI verifies build/test and lifecycle; it does not test client channel negotiation, requests, or tooltip output.
- The supplied Purpur 26.4 / Java 25 log identifies build `26.4-2663-HEAD@5b02f8e`, reaches server startup and plugin discovery, then fail-closed selection on `PURPUR`. It is not an adapter-startup failure or Purpur support evidence; the JAR and SHA-256 were not supplied. The first pilot is narrowed to this exact build, Java 25.0.5.1, and its matching runtime inputs.
- PR Build `49316646429` on `ebdf387` passed Gradle build/tests, experimental JAR packaging, and all 15 same-JAR Paper lifecycle/selection/load/shutdown smoke cases. JAR SHA-256: `12120beaf4a45029c3259d10b1208fe46f885bfe6e15c1ba9e96de935407a626`. This is startup/lifecycle evidence only, not Jade-client or tooltip evidence. See `JADE_CLIENT_VALIDATION.md` for the distinct unverified stages.
- CodeFactor's PR #6 check passed and the PR page reports no issues for the PR scan. The branch page still reports 25 total issues, 0 new, 0 fixed; no claim is made that those branch-wide findings were fixed.
- Commit `08b4606` failed adapter tests because the common bootstrap classes were missing from test runtime classpaths; `6ba6822` added the dependency to all 11 adapter modules, and the later build/smoke passed. The local workspace has no `java` executable, so local Gradle/server runs are unavailable; GitHub Actions supplied Java 21/25. No Jade client interaction was tested.
- Protocol era summary: 1.21.0 uses Jade 15.1.5 legacy ping; 1.21.1 uses Jade 15.x legacy ping; 1.21.3 uses 16.0.4 legacy ping; 1.21.4–1.21.5 use protocol 7; 1.21.6–1.21.8 use protocol 8; 1.21.9–1.21.10 use protocol 9; 1.21.11 and later 26.x have further provider/NMS differences. Full cutoffs and pinned upstream references are in `EXPERIMENTAL_PAPER_121_PROTOCOL_MATRIX.md`, `SINGLE_JAR_AUDIT.md`, and `JADE_PROTOCOL.md`.

## Compatibility matrix to build toward

The matrix is the cross product of each *buildable catalogue target* and a server family, but each cell has its own result. A family is not considered supported because a sibling family or version passed.

| Track | Initial target(s) | Key independent work | Do not claim until |
| --- | --- | --- | --- |
| Paper legacy | 1.21.0, 1.21.1, 1.21.3–1.21.11 | Exact-target compile and codecs/providers now exist; validate protocol against matching Jade clients and fill remaining provider gaps | Per-exact-target build; clean startup/shutdown; Jade ping/handshake and representative block/entity requests validated |
| Paper modern | 26.4, 26.1.2, 26.2, 26.3 | Experimental merged-JAR loading and per-target builds pass; preserve Java 25 floor and classfile cap | Same experimental JAR tested on each claimed Paper version; handshake and provider output validated per target |
| Purpur | Pilot one exact build: 26.4 build `26.4-2663-HEAD@5b02f8e` (reported in the historical operator log) | Treat Purpur as a distinct family; compare API/loader behavior and run the exact build. Do not alias to Paper or relax the Paper-only selector until verified. | Supply the actual server JAR and its SHA-256, the matching Mojang runtime JAR identified by that server's embedded Paperclip metadata (if required), Java 25.0.5.1, and the current combined JAR. Only after build, startup/disable/shutdown and Jade handshake/request evidence pass may this exact tuple be enabled. |
| Folia | Start with one exact target and version | Audit every player/world/entity access, ownership transition, async/global/entity scheduler callback, disconnect, reload and shutdown path; add stress and multi-region scenarios | Real Folia run for each claimed target with concurrent players across regions, requests during movement/disconnect/reload/shutdown, no off-region access or hangs, and successful Jade requests |
| Spigot/CraftBukkit | Start with one exact target only if mapping/API path is viable | Add Bukkit-only descriptor/bootstrap/commands or isolate Paper APIs; produce proper Spigot-mapped/reobfuscated artifacts; resolve CraftBukkit/NMS signatures independently; verify distribution/build-tool availability and licensing | Build against exact Spigot/CraftBukkit mapping and actual server; startup, shutdown and Jade behavior verified. Paperweight Mojang mapping is not sufficient evidence. |

For a version or family not in the catalogue, first add a researched target record (Java floor, server API/dependency coordinates, Jade reference/protocol, mappings, artifact source/license) before creating an adapter. Do not infer that a stable server artifact exists from a version number.

## Exact server artifacts needed for non-Paper qualification

The current Paper control matrix uses these pinned fixtures (and matching Paperclip Mojang inputs) from `.github/workflows/build.yml`: `paper-1.21-130.jar`, `paper-1.21.1-133.jar`, `paper-1.21.3-83.jar`, `paper-1.21.4-232.jar`, `paper-1.21.5-114.jar`, `paper-1.21.6-48.jar`, `paper-1.21.7-32.jar`, `paper-1.21.8-60.jar`, `paper-1.21.9-59.jar`, `paper-1.21.10-130.jar`, `paper-1.21.11-133.jar`, `paper-26.1.2-74.jar`, `paper-26.2-135.jar`, `paper-26.3-277.jar`, and `paper-26.4-67.jar`. Existing workflow also pins the matching `mojang_<version>.jar` inputs.

No non-Paper JAR is present in this workspace or current smoke workflow. The complete version grid that would need a separate JAR for each of Purpur, Folia, Spigot, and CraftBukkit is **1.21.0, 1.21.1, 1.21.3, 1.21.4, 1.21.5, 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11, 26.1.2, 26.2, 26.3, 26.4** (Java 21 for 1.21.x, Java 25 for 26.x). That is 60 exact distribution/version cells if every build exists. The eight endpoint cells below remain the future pilot set, but begin with only the available Purpur 26.4 build; no other platform JAR is required to start that first investigation:

| Minecraft target | Purpur JAR needed | Folia JAR needed | Spigot JAR needed | CraftBukkit JAR needed | Java |
|---|---|---|---|---|---:|
| 1.21.11 | exact Purpur 1.21.11 build | exact Folia 1.21.11 build | exact Spigot 1.21.11 build | exact CraftBukkit 1.21.11 build | 21 |
| 26.4 | build `26.4-2663-HEAD@5b02f8e` | exact Folia 26.4 build | exact Spigot 26.4 build | exact CraftBukkit 26.4 build | 25 |

For the Purpur pilot, the exact target is `26.4-2663-HEAD@5b02f8e`, Java `25.0.5.1`. The earlier operator log confirms the build identifier but contains no server-JAR SHA-256, and no Purpur JAR is present here. Provide the actual JAR and its SHA-256, plus the Java 25.0.5.1 runtime. If this exact JAR uses Paperclip, also provide its matching Mojang JAR named by its embedded `META-INF/download-context`; the smoke harness verifies the hash. If it uses another bootstrap, provide the startup/runtime inputs documented for that distribution. Use the current combined plugin JAR and a clean isolated server directory. Do not infer filenames or hashes; do not change the fail-closed Purpur selector before exact-build tests.

For each cell attach/provide the actual JAR plus its exact distribution version/build identifier and SHA-256. For Spigot/CraftBukkit, include the exact BuildTools-generated server artifact and BuildTools/mapping revision used; for Paperclip-based distributions include the matching declared Mojang input. I am not inventing fork build IDs or assuming those exact builds exist. Keep all server binaries outside Git. If either endpoint is unavailable, report that cell as unavailable and continue the ones supplied. These two endpoints are a pilot only; to claim support across the current 15-version catalogue, the same four-family set is required at every catalogue version (up to 60 non-Paper JARs, with unavailable builds explicitly excluded rather than inferred).

## Ordered stages and exit criteria

### Stage 0 — Freeze claims and establish reproducible evidence

- Keep the experimental selector allow-list restricted to the 15 exact Paper targets that passed current smoke; fail closed for Purpur, Spigot/CraftBukkit, Folia, and unimplemented versions.
- Preserve the four existing release builds and keep the combined artifact experimental. Do not modify release outputs to imply runtime support.
- Track build, unit tests, JAR checks, startup, clean shutdown, handshake, block request, entity request, and tooltip/provider output as separate statuses for every exact matrix cell.
- Record PR-head Build run `49274858675` on commit `9418c12` as build/test/package/startup evidence only; it does not satisfy any Jade-client behavior gate.

**Exit:** a maintained matrix and a clean distinction between evidence types; no broad allow-list change.

### Stage 1 — Finish one narrow Paper vertical slice

The same experimental JAR now passes clean Paper startup, exact adapter selection/loading, and shutdown for Paper 1.21.0, 1.21.1, 1.21.3–1.21.11 (Java 21) and Paper 26.1.2–26.4 (Java 25). The 1.21 modules remain outside the normal release-target graph, and the four normal target JARs have not been independently runtime-smoked in this run. Still outstanding: test each adapter with a matching Jade client and verify representative requests/provider output.

**Exit per target:** CI compile/unit/package checks pass; on a clean server directory the plugin loads without linkage errors, registers expected channels, and disables cleanly on shutdown; a compatible Jade client completes the correct handshake; at least one block and entity request yields expected provider data/tooltip. The current run satisfies build/tests/package and loader/lifecycle portions only. A log that reaches `onEnable` is not behavior evidence.

### Stage 2 — Expand Paper by protocol/mapping tier

The experimental JAR now packages and passes loader/lifecycle smoke for exact Paper 26.1.2, 26.2, and 26.3 nested payloads, alongside direct 26.4 and version-specific adapters for the 1.21.0/1.21.1/1.21.3–1.21.11 catalogue entries. Remaining work is client handshake/request/provider validation, closing provider-parity gaps, and any untested release path. Shared codec eras are used only where server signatures and Jade wire sources align; distinct handshake eras are not collapsed into protocol 9. The packaged 26.x payloads also need matching Jade-client handshake and provider-request validation.

**Exit per cell:** independent target build/tests, artifact inspection, runtime boot/shutdown, the era-appropriate handshake, and block/entity provider requests. Current 1.21 lifecycle smoke used Java 21 only; test Java 25 separately before claiming that runtime floor for those targets. Validate the exact JAR on each claimed target; one target's result cannot stand in for another.

### Stage 3 — Purpur qualification

Do not treat a Purpur product/version string as proof of Paper compatibility. Compare APIs and loader behavior for exact builds. If diagnostic experimentation is warranted, keep it explicitly operator-opt-in, clearly warning that it can crash/disable the plugin and is not supported; remove or retain that probe based on measured risk. Never default-enable the Paper adapter for Purpur just because both are Paper-derived.

**Exit per cell:** live Purpur boot, clean shutdown, handshake and provider request tests on that exact target, followed by retained regression CI. Only then add that exact Purpur tuple to supported selection/documentation.

### Stage 4 — Folia threading qualification

Before claiming Folia compatibility, map each code path to a scheduler/region owner. Specifically validate plugin-message callback thread assumptions; player reads; block/entity reads; provider callbacks; cross-region transitions; scheduled responses; world reload; quit; disable; and pending handshake cleanup. Correctness should be structurally enforced by APIs/ownership checks where possible, with tests for races.

**Exit per cell:** real Folia server tests under multi-region load, clean completion of requests and shutdown, no off-region access diagnostics/deadlocks, and expected Jade outputs. The descriptor now sets `folia-supported: false`; scheduler calls do not satisfy this gate.

### Stage 5 — Spigot/CraftBukkit feasibility and adapter

Decide whether the user means Spigot, CraftBukkit, or both as separately tested distributions. Inventory Paper-only dependencies and NMS mapping names; isolate platform lifecycle/commands/schedulers; decide whether supported behavior can be built from Bukkit APIs or needs dedicated mapped code. Confirm exact server availability and permitted build/distribution path before downloading or generating any server JAR. Do not bypass download restrictions or commit server artifacts.

**Exit per cell:** independently reproducible mapped build and an actual server boot/request test. If a common universal artifact cannot safely contain the necessary variants, document the limitation and ship distinct family artifacts rather than claiming one universal JAR.

### Stage 6 — Catalogue completion and release policy

For each row, keep exact Minecraft version, Java floor, server family, API/mapping coordinate, Jade version/protocol, compile/test result, artifact identifier, and runtime evidence. Omitted versions remain unsupported until researched and added. Release metadata and update checking must match the tested loader/version cells. Keep the experimental label until the project owner explicitly changes status after the runtime gates.

## Test/evidence checklist for every exact cell

Record these fields separately (never collapse them into a single “works” checkbox):

1. **Build:** target and dependency coordinates, JDK, Gradle/CI run, compile result.
2. **Artifact:** descriptor, entry point, classfile majors, mapping/remapping path, forbidden server packages, SHA-256.
3. **Startup:** server distribution/build, exact MC version, Java runtime, plugin enable/disable log, channel/listener registration, errors/linkage warnings.
4. **Shutdown:** clean disable/stop with no leaked tasks, exceptions, or deadlocks.
5. **Handshake:** exact Jade client/mod version and protocol/legacy ping result, channel registration ordering, mismatch handling.
6. **Requests:** block and entity requests separately, representative providers, reach/unloaded/permission checks, response size behavior.
7. **Visible behavior:** client-observed tooltip/provider values, not merely a sent plugin message.
8. **Threading:** for Folia, region placement, movement, concurrent requests, disconnect/reload/disable races and diagnostic output.

Use a fresh, separate server directory per Minecraft version. Use only operator-provided or otherwise permitted server artifacts; no server JAR belongs in Git. Do not report a test that was not actually run on a real server/client.

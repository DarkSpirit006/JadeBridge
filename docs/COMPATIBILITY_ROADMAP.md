# Compatibility research and staged implementation plan

**Status:** research/plan only. This document does not mark any additional Minecraft version or server family as supported, and does not change the runtime selector. Keep unsupported combinations fail-closed until their gates below pass.

## Executive finding

“Every version” is not one compatibility switch. JadeBridge currently combines at least four independent compatibility axes:

1. **Minecraft server symbols and mappings:** the shared provider/request implementation contains extensive `net.minecraft.*` and direct CraftBukkit references. The four 26.x target JARs are built against separate Paperweight bundles; the 1.21 catalogue rows are not Gradle build targets. A Paper/Mojang-mapped compile is not proof of Spigot runtime mappings.
2. **Jade wire contract:** the target catalogue and protocol audit identify six wire eras, including three `server_ping_v1` layouts, protocol 7, protocol 8, and protocol 9. Protocol 9 itself has later provider/data differences. Version selection cannot safely map every server to one codec.
3. **Plugin loader and API surface:** the regular descriptor is Paper-specific and shared sources use Paper lifecycle, command, reload, logger, and scheduler APIs. The experimental Bukkit bootstrap and its direct/nested Mojang-mapped payload paths have passed Paper loader/lifecycle smoke on six exact builds; this does not produce a Spigot-remapped artifact or establish client protocol behavior.
4. **Threading and lifecycle:** Folia support needs region ownership correctness for every read and callback, not just presence of Folia scheduler calls. Shutdown/disconnect races and cross-region work need runtime tests.

Therefore broad support must be delivered as a **verified matrix**, not by relaxing `AdapterSelector`. A single experimental JAR can remain the goal for Paper targets where classfile/API/mapping constraints permit it; it is not an assumption for Spigot/CraftBukkit or every historical server.

## Research baseline from this checkout

- `gradle/targets.gradle` has 15 rows: 11 non-release 1.21 catalogue entries and four normal buildable targets (26.1.2, 26.2, 26.3, 26.4). Experimental adapters now cover Paper 1.21.1 and 1.21.3, but those remain outside the normal target-JAR graph. 1.21.2, 26.1, and 26.1.1 are explicitly excluded in the current audit (no stable target identified there; 26.1.1 was alpha-only at the audit cutoff). “All catalogue versions” must not silently include those excluded versions or be interpreted as all Minecraft releases.
- Normal CI builds four distinct 26.x JARs. Their build/unit-test status does not establish server startup or Jade behavior. The experimental combined artifact has a Java 21 Bukkit bootstrap and Paper adapters for 1.21.1 and 1.21.3, nested exact-target payloads for 26.1.2/26.2/26.3, and a direct 26.4 adapter. Its 1.21 adapters implement selected Jade legacy ping, block-name, mob-growth, and potion-effect paths; full provider parity and Jade client behavior remain untested. CI smoke on the same combined JAR verifies startup, exact selection/payload loading, and clean shutdown for these six Paper builds.
- The selector is deliberately Paper-only. Paper 1.21.1 accepts Java 21 and newer; Paper 26.4 requires Java 25 or newer. The experimental classfile cap is Java 21 (major 65) for older Paper remappers. The 1.21.1 ping advertises `jade:object_name`, `minecraft:mob_growth`, and `minecraft:potion_effects`, plus an empty shearable-block list; do not interpret that as full legacy feature parity.
- The Jade 16.0.4 `server_ping_v1` codec and Paper 1.21.3 adapter cover entity request decoding, mob-growth/status-effect response encoding, reach/rate/session policies, and tests against Paper 1.21.3 APIs. This adapter is selected and loaded by the experimental JAR; CI verifies loader/lifecycle only, not client protocol behavior.
- The supplied Purpur 26.4 / Java 25 log shows server boot and plugin discovery, then fail-closed selection on platform `PURPUR` and plugin disable. It is not an adapter-startup failure and does not test the Paper 26.4 adapter on Purpur.
- Latest full smoke run is Build `49253985296` on commit `5015404`; all six server lifecycle/selection/payload-load checks passed. The run records the experimental JAR hash and uploads per-server logs/metadata. This is runtime startup/lifecycle evidence, not Jade client or tooltip evidence.
- The local workspace has no `java` executable, so local Gradle/server runs are unavailable. GitHub Actions supplies Java 21/25 and completed real Paper startup/selection/shutdown smoke on the six exact targets above. No Jade client interaction was tested.
- Protocol era summary: 1.21 uses Jade 15.1.5 legacy ping; 1.21.1 uses 15.8–15.11 legacy ping; 1.21.3 uses 16.0.4 legacy ping; 1.21.4–1.21.5 use protocol 7; 1.21.6–1.21.8 use protocol 8 (including effect timestamp changes); 1.21.9–26.4 use protocol 9, with 1.21.11 and later 26.x provider/NMS differences. Full cutoffs and pinned upstream references are in `SINGLE_JAR_AUDIT.md` and `JADE_PROTOCOL.md`.

## Compatibility matrix to build toward

The matrix is the cross product of each *buildable catalogue target* and a server family, but each cell has its own result. A family is not considered supported because a sibling family or version passed.

| Track | Initial target(s) | Key independent work | Do not claim until |
| --- | --- | --- | --- |
| Paper legacy | 1.21.1 (then each other listed 1.21 entry) | Complete/build the legacy Jade codec/provider adapter; isolate matching NMS signatures and Paper APIs; preserve Java 21+ compatibility | Per-exact-target build; clean startup/shutdown; Jade legacy ping and representative block/entity requests validated |
| Paper modern | 26.4 incident target, then 26.1.2, 26.2, 26.3 | Verify the experimental merged JAR loader/remapping; build/select exact target adapters; preserve Java 25 floor and classfile cap | Same experimental JAR tested on each claimed Paper version; handshake and provider output validated per target |
| Purpur | Start with 26.4 only after Paper 26.4 gate | Treat as a distinct family; check API/loader differences and fork runtime behavior; no blanket alias to Paper | Exact Purpur version/Java startup, disable/enable behavior, clean shutdown, Jade handshake and requests. If temporarily probing, make it explicit, opt-in, and non-support diagnostic only; do not expose as normal supported selection. |
| Folia | Start with one exact target and version | Audit every player/world/entity access, ownership transition, async/global/entity scheduler callback, disconnect, reload and shutdown path; add stress and multi-region scenarios | Real Folia run for each claimed target with concurrent players across regions, requests during movement/disconnect/reload/shutdown, no off-region access or hangs, and successful Jade requests |
| Spigot/CraftBukkit | Start with one exact target only if mapping/API path is viable | Add Bukkit-only descriptor/bootstrap/commands or isolate Paper APIs; produce proper Spigot-mapped/reobfuscated artifacts; resolve CraftBukkit/NMS signatures independently; verify distribution/build-tool availability and licensing | Build against exact Spigot/CraftBukkit mapping and actual server; startup, shutdown and Jade behavior verified. Paperweight Mojang mapping is not sufficient evidence. |

For a version or family not in the catalogue, first add a researched target record (Java floor, server API/dependency coordinates, Jade reference/protocol, mappings, artifact source/license) before creating an adapter. Do not infer that a stable server artifact exists from a version number.

## Ordered stages and exit criteria

### Stage 0 — Freeze claims and establish reproducible evidence

- Keep the experimental selector allow-list restricted to the six tested Paper targets; fail closed for Purpur, Spigot/CraftBukkit, Folia, and all unimplemented versions.
- Preserve the four existing release builds and keep the combined artifact experimental. Do not modify release outputs to imply runtime support.
- Track build, unit tests, JAR checks, startup, clean shutdown, handshake, block request, entity request, and tooltip/provider output as separate statuses for every exact matrix cell.
- Record PR-head CI run `49132652898` against commit `80a4733` only as CI Build evidence; it does not satisfy any real-server or Jade-client test gate.

**Exit:** a maintained matrix and a clean distinction between evidence types; no broad allow-list change.

### Stage 1 — Finish one narrow Paper vertical slice

The same experimental JAR now passes clean Paper startup, exact adapter selection/loading, and shutdown on Paper 1.21.1 / Java 21, 1.21.3 / Java 21, and Paper 26.1.2–26.4 / Java 25. The 1.21.1 and 1.21.3 paths remain outside the normal release-target graph, and the four normal target JARs have not been runtime-smoked independently. Still outstanding: run the 1.21.1 path on Java 25 if retaining that Java floor, and test each adapter with a matching Jade client.

**Exit per target:** CI compile/unit/package checks pass; on a clean server directory the plugin loads without linkage errors, registers expected channels, and disables cleanly on shutdown; a compatible Jade client completes the correct handshake; at least one block and entity request yields expected provider data/tooltip. Save logs and environment details. The current run satisfies the loader/lifecycle portion only. A log that reaches `onEnable` is not behavior evidence.

### Stage 2 — Expand Paper by protocol/mapping tier

The experimental JAR now packages and passes loader/lifecycle smoke for exact Paper 26.1.2, 26.2, and 26.3 nested payloads, alongside direct 26.4 and legacy adapters for 1.21.1/1.21.3. Remaining version work is to implement other catalogue 1.21 targets as their own compile/test target or a justified shared compatibility tier. Shared tiers require proof of identical signatures and wire/provider contracts; distinct Jade handshake eras must not be collapsed into protocol 9. The packaged 26.x target payloads still need matching Jade-client handshake and provider-request validation.

**Exit per cell:** independent target build/tests, artifact inspection, runtime boot/shutdown, the era-appropriate handshake, and block/entity provider requests. Run Java 21 and Java 25 for Paper 1.21.1. Validate exact JAR on each claimed target; one target's result cannot stand in for another.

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

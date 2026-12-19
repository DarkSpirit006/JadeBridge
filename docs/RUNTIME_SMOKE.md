# Universal JAR runtime smoke procedure

This document contains the smoke procedure and CI runtime results for the universal JAR. Every PR build runs the same-JAR Paper lifecycle matrix for 1.21.0, 1.21.1, 1.21.3–1.21.11, and 26.1.2–26.4, plus a separate derivative-fixture matrix of 23 cells (15 Purpur on the same versions, 8 Folia without 26.4) — 38 qualified boot-level cells in total; see the current-results sections below. These are loader/lifecycle results only—not Jade-client handshake, provider-request, or tooltip evidence; every derivative claim is worded "lifecycle smoke; not client-verified". The smoke script does not fetch binaries itself; CI obtains pinned Paper, Purpur, Folia, and Mojang inputs only from the operator-supplied GitHub repository.

## Real Paper startup, selection, remapping, and shutdown

Requirements: a clean, separate test directory per Minecraft version, Python 3, `sha256sum`, a local Paper server JAR, its Paperclip-declared Mojang JAR, the universal JAR at `build/universal/JadeBridge-universal.jar`, and a JDK of the exact requested feature version. Supply the Mojang JAR with `PAPERCLIP_MOJANG_JAR`; the script verifies it against the server's embedded `META-INF/download-context` and preloads it into `cache/<declared-filename>` before startup. Do not reuse a 26.4 server directory/configuration for 1.21.1; Paper reported newer-config-version warnings in the supplied cross-version log. The script starts Paper offline on loopback port 25565, accepts the Minecraft EULA only after an explicit `EULA_ACCEPTED=yes`, turns on JadeBridge debug logging, and disables bStats for the test.

The universal JAR has exact active selections for all 15 matrix versions: Paper 1.21.0, 1.21.1, and 1.21.3–1.21.11 / Java 21+, and Paper 26.1.2, 26.2, 26.3, and 26.4 / Java 25+. The registry-gated derivative path additionally selects Purpur on those same 15 versions and Folia on 1.21.4, 1.21.5, 1.21.6, 1.21.8, 1.21.11, 26.1.2, 26.2, and 26.3 (there is no Folia 26.4); any other family/version/Java combination fails closed. Outer classes are capped at Java 21 major 65 so older Paper remappers can inspect the bootstrap; the 26.x target payloads are embedded as nested plugin JAR resources and only the selected payload is extracted and loaded by the server's plugin manager/classloader after Java/version checks. CI smoke has passed startup/selection/shutdown on all 15 exact Paper builds, and the derivative-fixture job runs the same script with `EXPECT_PLATFORM` naming the family marker for its 23 cells. Jade protocol behavior is still unverified by a real client.

For the Paper Minecraft 1.21.1 / Java 21 path:

```sh
EULA_ACCEPTED=yes \
JAVA_BIN=/absolute/path/to/jdk-21/bin/java \
PAPER_SERVER_JAR=/absolute/path/to/paper-1.21.1.jar \
PAPERCLIP_MOJANG_JAR=/absolute/path/to/mojang_1.21.1.jar \
EXPERIMENTAL_PLUGIN_JAR="$PWD/build/universal/JadeBridge-universal.jar" \
EXPECTED_MINECRAFT=1.21.1 EXPECTED_JAVA=21 EXPECT_ADAPTER=active \
SMOKE_OUTPUT_DIR="$PWD/build/smoke/paper-1.21.1-run-1" \
./scripts/smoke-experimental-paper.sh
```

For the Paper Minecraft 1.21.1 / Java 25 alternative, use the same Paper server JAR and universal plugin file in another fresh output directory, with `JAVA_BIN` set to the Java 25 executable and `EXPECTED_JAVA=25`. The selector accepts the Java 21 adapter on Java 25+.

For the Paper Minecraft 26.4 / Java 25 path, use the identical universal plugin file and a fresh output directory:

```sh
EULA_ACCEPTED=yes \
JAVA_BIN=/absolute/path/to/jdk-25/bin/java \
PAPER_SERVER_JAR=/absolute/path/to/paper-26.4.jar \
PAPERCLIP_MOJANG_JAR=/absolute/path/to/mojang_26.4.jar \
EXPERIMENTAL_PLUGIN_JAR="$PWD/build/universal/JadeBridge-universal.jar" \
EXPECTED_MINECRAFT=26.4 EXPECTED_JAVA=25 EXPECT_ADAPTER=active \
SMOKE_OUTPUT_DIR="$PWD/build/smoke/paper-26.4-run-1" \
./scripts/smoke-experimental-paper.sh
```

The script checks `plugin.yml`'s main class and Java 21 class-file version before boot, confirms Paper reaches `Done`, checks the exact Minecraft version and adapter registration/activation markers, sends the console `stop` command, and requires normal server and adapter shutdown markers. It records Java version, source paths and SHA-256 hashes, server logs, and metadata under `SMOKE_OUTPUT_DIR`. Adapter registration through Paper's own plugin loader is the point at which a Paper mapping/class-loading failure is exposed; passing that marker is startup evidence, not Jade protocol evidence.

For a clean unsupported-combination check, for example Paper Minecraft 1.21.4 / Java 21, use a separate empty output directory and the same artifact:

```sh
EULA_ACCEPTED=yes \
PAPER_SERVER_JAR=/absolute/path/to/paper-1.21.4.jar \
PAPERCLIP_MOJANG_JAR=/absolute/path/to/mojang_1.21.4.jar \
EXPERIMENTAL_PLUGIN_JAR="$PWD/build/universal/JadeBridge-universal.jar" \
EXPECTED_MINECRAFT=1.21.4 EXPECTED_JAVA=21 EXPECT_ADAPTER=unsupported \
SMOKE_OUTPUT_DIR="$PWD/build/smoke/paper-1.21.4-run-1" \
./scripts/smoke-experimental-paper.sh
```

That run should reach server readiness, log the fail-closed unsupported-combination diagnostic, log neither adapter activation/registration nor an adapter load failure, and shut the server down normally. This is a runtime selection smoke check only; the Java 21 class-loader assertion for the Java 25 adapter is a test, not a runtime result from this procedure.

The script fails if the supplied server JAR is not the expected Minecraft version, if Java's feature version differs from the specified version, if the plugin fails to enable/disable as expected, or if the server does not stop normally. It deliberately leaves logs and world data in the chosen output directory. Use a new directory for each run and manually remove old test data only after reviewing it. The `server.properties` uses port 25565; ensure it is free.

## Current 15-target Paper CI results

Every PR build runs the sequential 15-target same-JAR Paper smoke against the universal JAR; the workflow records that JAR's SHA-256 in the run summary and in the `plugin-jars-<sha256>` artifact name. Each smoke script requires expected adapter activation/registration, normal server stop, and target adapter shutdown.

| Target | Java | Build/tests | Startup/activation | Shutdown | Jade client handshake / block request / entity request / visible tooltip |
|---|---:|---|---|---|---|
| 1.21.0 | 21 | Pass | Pass | Pass | Not tested |
| 1.21.1 | 21 | Pass | Pass | Pass | Not tested |
| 1.21.3 | 21 | Pass | Pass | Pass | Not tested |
| 1.21.4 | 21 | Pass | Pass | Pass | Not tested |
| 1.21.5 | 21 | Pass | Pass | Pass | Not tested |
| 1.21.6 | 21 | Pass | Pass | Pass | Not tested |
| 1.21.7 | 21 | Pass | Pass | Pass | Not tested |
| 1.21.8 | 21 | Pass | Pass | Pass | Not tested |
| 1.21.9 | 21 | Pass | Pass | Pass | Not tested |
| 1.21.10 | 21 | Pass | Pass | Pass | Not tested |
| 1.21.11 | 21 | Pass | Pass | Pass | Not tested |
| 26.1.2 | 25 | Pass | Pass | Pass | Not tested |
| 26.2 | 25 | Pass | Pass | Pass | Not tested |
| 26.3 | 25 | Pass | Pass | Pass | Not tested |
| 26.4 | 25 | Pass | Pass | Pass | Not tested |

The Actions smoke step runs each target sequentially and exits on the first failed target. A successful step therefore means all 15 scripted Paper cases passed; it is not client protocol evidence. CI log retrieval through `gh run view --log` may return `EOF`; the failure path prints target identity, metadata, and a 160-line server-log tail to the step output and job summary, and the workflow uploads the smoke logs as a failure-only artifact.

## Derivative-fixture matrix (23 cells)

The separate `derivative-smoke` job runs parallel to the build job as a matrix of 23 cells: 15 Purpur fixtures (the same Minecraft versions as the Paper matrix) and 8 Folia fixtures (1.21.4, 1.21.5, 1.21.6, 1.21.8, 1.21.11, 26.1.2, 26.2, 26.3 — the fixture repository contains no Folia 26.4, and no jar is ever inferred). Each cell builds its own reproducible universal JAR, checks the fixture jar against its pinned SHA-256, lets the smoke verify the derivative jar's `META-INF/download-context` against the supplied Mojang jar, and runs `EXPECT_ADAPTER=active` with `EXPECT_PLATFORM=PURPUR` or `FOLIA`. Evidence rows per cell record the family, exact Minecraft version, fixture jar SHA-256, the underlying Paper build as separate provenance (provenance, not a Paper cell), and the result — all lifecycle smoke; not client-verified. On success the job uploads nothing (the workflow's single success artifact remains the build job's `plugin-jars-<sha256>`); on failure it prints the metadata and a 160-line server-log tail and uploads only logs, with three-day retention.

**First green run: workflow run 204 (`a140b2b`, 2026-12-15) — all 23 cells PASS.** Universal JAR SHA-256 for that run: `a91b4dbe16b44a5cb25ac3948d3b511cfa45261e01d7dfcfb348786ac2add411` (single `plugin-jars-<sha256>` artifact). Every cell booted its pinned fixture with the adapter active; the Jade-client handshake was not tested (lifecycle smoke only). Fixture pins are authoritative in `docs/PLATFORM_SUPPORT_REGISTRY.md` and the `derivative-smoke` matrix.

| Cell | Family | Minecraft | Java | Fixture jar | Result |
| --- | --- | --- | --- | --- | --- |
| folia-1.21.11 | Folia | 1.21.11 | 21 | `Folia/folia-1.21.11-14.jar` | PASS |
| folia-1.21.4 | Folia | 1.21.4 | 21 | `Folia/folia-1.21.4-6.jar` | PASS |
| folia-1.21.5 | Folia | 1.21.5 | 21 | `Folia/folia-1.21.5-12.jar` | PASS |
| folia-1.21.6 | Folia | 1.21.6 | 21 | `Folia/folia-1.21.6-6.jar` | PASS |
| folia-1.21.8 | Folia | 1.21.8 | 21 | `Folia/folia-1.21.8-6.jar` | PASS |
| folia-26.1.2 | Folia | 26.1.2 | 25 | `Folia/folia-26.1.2-8.jar` | PASS |
| folia-26.2 | Folia | 26.2 | 25 | `Folia/folia-26.2-7.jar` | PASS |
| folia-26.3 | Folia | 26.3 | 25 | `Folia/folia-26.3-31.jar` | PASS |
| purpur-1.21 | Purpur | 1.21 | 21 | `Purpur/purpur-1.21-2284.jar` | PASS |
| purpur-1.21.1 | Purpur | 1.21.1 | 21 | `Purpur/purpur-1.21.1-2329.jar` | PASS |
| purpur-1.21.10 | Purpur | 1.21.10 | 21 | `Purpur/purpur-1.21.10-2535.jar` | PASS |
| purpur-1.21.11 | Purpur | 1.21.11 | 21 | `Purpur/purpur-1.21.11-2568.jar` | PASS |
| purpur-1.21.3 | Purpur | 1.21.3 | 21 | `Purpur/purpur-1.21.3-2358.jar` | PASS |
| purpur-1.21.4 | Purpur | 1.21.4 | 21 | `Purpur/purpur-1.21.4-2416.jar` | PASS |
| purpur-1.21.5 | Purpur | 1.21.5 | 21 | `Purpur/purpur-1.21.5-2450.jar` | PASS |
| purpur-1.21.6 | Purpur | 1.21.6 | 21 | `Purpur/purpur-1.21.6-2465.jar` | PASS |
| purpur-1.21.7 | Purpur | 1.21.7 | 21 | `Purpur/purpur-1.21.7-2477.jar` | PASS |
| purpur-1.21.8 | Purpur | 1.21.8 | 21 | `Purpur/purpur-1.21.8-2497.jar` | PASS |
| purpur-1.21.9 | Purpur | 1.21.9 | 21 | `Purpur/purpur-1.21.9-2505.jar` | PASS |
| purpur-26.1.2 | Purpur | 26.1.2 | 25 | `Purpur/purpur-26.1.2-2592.jar` | PASS |
| purpur-26.2 | Purpur | 26.2 | 25 | `Purpur/purpur-26.2-2633.jar` | PASS |
| purpur-26.3 | Purpur | 26.3 | 25 | `Purpur/purpur-26.3-2662.jar` | PASS |
| purpur-26.4 | Purpur | 26.4 | 25 | `Purpur/purpur-26.4-2665.jar` | PASS |


The reproducible, version-by-version manual profile table, provider expectations, server commands, and report template are maintained in [`JADE_CLIENT_VALIDATION.md`](JADE_CLIENT_VALIDATION.md). The run must use a Jade client matching the exact target, retain the JAR hashes and logs, and record handshake, block request, entity request, and visible tooltip separately. None of those client-visible stages has passed yet.

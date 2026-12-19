# Universal JAR runtime smoke procedure

This document contains the smoke procedure and CI runtime results for the universal JAR. Every PR build runs the same-JAR Paper lifecycle matrix for 1.21.0, 1.21.1, 1.21.3–1.21.11, and 26.1.2–26.4; see the current-results section below. These are loader/lifecycle results only—not Jade-client handshake, provider-request, or tooltip evidence. The smoke script does not fetch binaries itself; CI obtains pinned Paper and Mojang inputs only from the operator-supplied GitHub repository.

## Real Paper startup, selection, remapping, and shutdown

Requirements: a clean, separate test directory per Minecraft version, Python 3, `sha256sum`, a local Paper server JAR, its Paperclip-declared Mojang JAR, the universal JAR at `build/universal/JadeBridge-universal.jar`, and a JDK of the exact requested feature version. Supply the Mojang JAR with `PAPERCLIP_MOJANG_JAR`; the script verifies it against the server's embedded `META-INF/download-context` and preloads it into `cache/<declared-filename>` before startup. Do not reuse a 26.4 server directory/configuration for 1.21.1; Paper reported newer-config-version warnings in the supplied cross-version log. The script starts Paper offline on loopback port 25565, accepts the Minecraft EULA only after an explicit `EULA_ACCEPTED=yes`, turns on JadeBridge debug logging, and disables bStats for the test.

The universal JAR has exact active selections for all 15 matrix versions: Paper 1.21.0, 1.21.1, and 1.21.3–1.21.11 / Java 21+, and Paper 26.1.2, 26.2, 26.3, and 26.4 / Java 25+. Outer classes are capped at Java 21 major 65 so older Paper remappers can inspect the bootstrap; the 26.x target payloads are embedded as nested plugin JAR resources and only the selected payload is extracted and loaded by Paper's plugin manager/classloader after Java/version checks. CI smoke has passed startup/selection/shutdown on all 15 exact Paper builds. Jade protocol behavior is still unverified by a real client.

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

## Current 15-target CI results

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

The Actions smoke step runs each target sequentially and exits on the first failed target. A successful step therefore means all 15 scripted cases passed; it is not client protocol evidence. CI log retrieval through `gh run view --log` may return `EOF`; the failure path prints target identity, metadata, and a 160-line server-log tail to the step output and job summary, and the workflow uploads the smoke logs as a failure-only artifact.

## Manual Jade client handshake, request, and tooltip procedure

The reproducible, version-by-version manual profile table, provider expectations, server commands, and report template are maintained in [`JADE_CLIENT_VALIDATION.md`](JADE_CLIENT_VALIDATION.md). The run must use a Jade client matching the exact target, retain the JAR hashes and logs, and record handshake, block request, entity request, and visible tooltip separately. None of those client-visible stages has passed yet.

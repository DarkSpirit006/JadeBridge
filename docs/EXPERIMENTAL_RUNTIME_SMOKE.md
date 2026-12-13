# Experimental combined-JAR runtime smoke procedure

This is an execution recipe, **not a record that a runtime test has passed**. The repository environment currently has no Java executable or Paper server binary, and its permitted outbound hosts do not include Paper's server-download service. The smoke script does not fetch binaries: supply server JARs obtained through an authorized source yourself. CI compilation/class-file checks are not runtime evidence.

## Real Paper startup, selection, remapping, and shutdown

Requirements: a clean test directory, Python 3, `sha256sum`, a local Paper server JAR, the combined artifact at `build/experimental/JadeBridge-experimental-universal.jar`, and a JDK of the exact requested feature version. The script starts Paper offline on loopback port 25565, accepts the Minecraft EULA only after an explicit `EULA_ACCEPTED=yes`, turns on JadeBridge debug logging, and disables bStats for the test.

For the supported path (Paper Minecraft 26.4, Java 25):

```sh
EULA_ACCEPTED=yes \
PAPER_SERVER_JAR=/absolute/path/to/paper-26.4.jar \
EXPERIMENTAL_PLUGIN_JAR="$PWD/build/experimental/JadeBridge-experimental-universal.jar" \
EXPECTED_MINECRAFT=26.4 EXPECTED_JAVA=25 EXPECT_ADAPTER=active \
SMOKE_OUTPUT_DIR="$PWD/build/smoke/paper-26.4-run-1" \
./scripts/smoke-experimental-paper.sh
```

The script checks `plugin.yml`'s main class and Java 21 class-file version before boot, confirms Paper reaches `Done`, checks the exact Minecraft version and adapter registration/activation markers, sends the console `stop` command, and requires normal server and adapter shutdown markers. It records Java version, source paths and SHA-256 hashes, server logs, and metadata under `SMOKE_OUTPUT_DIR`. Adapter registration through Paper's own plugin loader is the point at which a Paper mapping/class-loading failure is exposed; passing that marker is startup evidence, not Jade protocol evidence.

For a clean fail-closed check on Paper 1.21.1 / Java 21, use a separate empty output directory and the same artifact:

```sh
EULA_ACCEPTED=yes \
PAPER_SERVER_JAR=/absolute/path/to/paper-1.21.1.jar \
EXPERIMENTAL_PLUGIN_JAR="$PWD/build/experimental/JadeBridge-experimental-universal.jar" \
EXPECTED_MINECRAFT=1.21.1 EXPECTED_JAVA=21 EXPECT_ADAPTER=unsupported \
SMOKE_OUTPUT_DIR="$PWD/build/smoke/paper-1.21.1-run-1" \
./scripts/smoke-experimental-paper.sh
```

That run should reach server readiness, log `No verified JadeBridge adapter for Minecraft 1.21.1`, never log a 26.4 adapter registration or adapter load failure, and shut the server down normally. A successful unsupported-path run on Java 21 also demonstrates that the old Java 25 adapter class was not eagerly resolved. It does **not** establish 1.21.1 support.

The script fails if the supplied server JAR is not the expected Minecraft version, if Java's feature version differs from the specified version, if the plugin fails to enable/disable as expected, or if the server does not stop normally. It deliberately leaves logs and world data in the chosen output directory. Use a new directory for each run and manually remove old test data only after reviewing it. The `server.properties` uses port 25565; ensure it is free.

## Jade client handshake and data requests (manual; not automated here)

Use only after the 26.4 Paper startup test passes. On a separate client installation, use Minecraft 26.4 and a Jade client release that identifies itself as protocol 9 for 26.4. Join the test Paper server with an account that can run `/jadebridge` (the experimental bootstrap command has the `jadebridge.admin` permission and defaults to operators). Keep the server console log open.

1. Confirm the console logs `Jade handshake with <player> (protocol 9)` after join. If channel ordering delays the response, the expected alternate log is `reply held until the channel is registered`, followed by `Flushed pending server handshake`.
2. Hover an ordinary in-range block with Jade visible. Confirm the tooltip appears and the server logs `Served Jade block data request from <player>`.
3. Hover an in-range living entity. Confirm Jade shows entity information and the server logs `Served Jade entity data request from <player>`.
4. Run `/jadebridge` to verify the bootstrap reports the selected Minecraft version/platform. Disconnect and check that the normal shutdown path still completes when the server is stopped.

These markers are debug-only request-validation logs and record that the request decoded and was accepted into the handler. They are not substitutes for observing the client tooltip and resulting data. Save the complete client/server versions, exact Jade file/version, server build, Java version, and logs with any test report. No automated Jade client is included, and no real client handshake or block/entity request has been verified in this repository session. There is also no Folia run or Folia thread-ownership evidence from this procedure.

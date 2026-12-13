# Experimental combined-JAR runtime smoke procedure

This is an execution recipe with the partial operator-supplied observations recorded below; it is **not evidence that either supported adapter has completed a real-server smoke test**. No Paper server binaries are included in the repository or CI artifact. Runtime availability depends on the execution environment, and the smoke script does not fetch binaries: supply server JARs obtained through an authorized source yourself. CI compilation/class-file checks are not runtime evidence.

## Real Paper startup, selection, remapping, and shutdown

Requirements: a clean, separate test directory per Minecraft version, Python 3, `sha256sum`, a local Paper server JAR, the combined artifact at `build/experimental/JadeBridge-experimental-universal.jar`, and a JDK of the exact requested feature version. Do not reuse a 26.4 server directory/configuration for 1.21.1; Paper reported newer-config-version warnings in the supplied cross-version log. The script starts Paper offline on loopback port 25565, accepts the Minecraft EULA only after an explicit `EULA_ACCEPTED=yes`, turns on JadeBridge debug logging, and disables bStats for the test.

The current exact experimental active selections are Paper Minecraft 26.4 / Java 25+ and Paper Minecraft 1.21.1 / Java 21+. The combined JAR caps every class file at Java 21 major version 65 because Paper 1.21.1's bundled ASM 9.7.1 plugin remapper rejects major version 69 before plugin selection. The 26.4 adapter is selected and instantiated only on Java 25+; its down-level class-file version is not proof that 26.4 server symbols remap or link correctly. Neither adapter path is fully runtime-verified.

For the Paper Minecraft 1.21.1 / Java 21 path:

```sh
EULA_ACCEPTED=yes \
JAVA_BIN=/absolute/path/to/jdk-21/bin/java \
PAPER_SERVER_JAR=/absolute/path/to/paper-1.21.1.jar \
EXPERIMENTAL_PLUGIN_JAR="$PWD/build/experimental/JadeBridge-experimental-universal.jar" \
EXPECTED_MINECRAFT=1.21.1 EXPECTED_JAVA=21 EXPECT_ADAPTER=active \
SMOKE_OUTPUT_DIR="$PWD/build/smoke/paper-1.21.1-run-1" \
./scripts/smoke-experimental-paper.sh
```

For the Paper Minecraft 1.21.1 / Java 25 alternative, use the same Paper server JAR and experimental plugin file in another fresh output directory, with `JAVA_BIN` set to the Java 25 executable and `EXPECTED_JAVA=25`. The selector accepts the Java 21 adapter on Java 25+.

For the Paper Minecraft 26.4 / Java 25 path, use the identical experimental plugin file and a fresh output directory:

```sh
EULA_ACCEPTED=yes \
JAVA_BIN=/absolute/path/to/jdk-25/bin/java \
PAPER_SERVER_JAR=/absolute/path/to/paper-26.4.jar \
EXPERIMENTAL_PLUGIN_JAR="$PWD/build/experimental/JadeBridge-experimental-universal.jar" \
EXPECTED_MINECRAFT=26.4 EXPECTED_JAVA=25 EXPECT_ADAPTER=active \
SMOKE_OUTPUT_DIR="$PWD/build/smoke/paper-26.4-run-1" \
./scripts/smoke-experimental-paper.sh
```

The script checks `plugin.yml`'s main class and Java 21 class-file version before boot, confirms Paper reaches `Done`, checks the exact Minecraft version and adapter registration/activation markers, sends the console `stop` command, and requires normal server and adapter shutdown markers. It records Java version, source paths and SHA-256 hashes, server logs, and metadata under `SMOKE_OUTPUT_DIR`. Adapter registration through Paper's own plugin loader is the point at which a Paper mapping/class-loading failure is exposed; passing that marker is startup evidence, not Jade protocol evidence.

For a clean unsupported-combination check, for example Paper Minecraft 1.21.3 / Java 21, use a separate empty output directory and the same artifact:

```sh
EULA_ACCEPTED=yes \
PAPER_SERVER_JAR=/absolute/path/to/paper-1.21.3.jar \
EXPERIMENTAL_PLUGIN_JAR="$PWD/build/experimental/JadeBridge-experimental-universal.jar" \
EXPECTED_MINECRAFT=1.21.3 EXPECTED_JAVA=21 EXPECT_ADAPTER=unsupported \
SMOKE_OUTPUT_DIR="$PWD/build/smoke/paper-1.21.3-run-1" \
./scripts/smoke-experimental-paper.sh
```

That run should reach server readiness, log the fail-closed unsupported-combination diagnostic, log neither adapter activation/registration nor an adapter load failure, and shut the server down normally. This is a runtime selection smoke check only; the Java 21 class-loader assertion for the Java 25 adapter is a test, not a runtime result from this procedure.

The script fails if the supplied server JAR is not the expected Minecraft version, if Java's feature version differs from the specified version, if the plugin fails to enable/disable as expected, or if the server does not stop normally. It deliberately leaves logs and world data in the chosen output directory. Use a new directory for each run and manually remove old test data only after reviewing it. The `server.properties` uses port 25565; ensure it is free.

## Observed partial runtime evidence

The following outcomes were reported from Windows server logs. The plugin JAR SHA-256 was not included, so these observations cannot be tied cryptographically to a particular CI artifact.

| Server and runtime | Remap / plugin selection | Shutdown | Jade protocol |
| --- | --- | --- | --- |
| Paper 1.21.1 build `1.21.1-133-ver/1.21.1@3cb8529`, Java 25.0.5.1; plugin descriptor version `pr.6` (built before Java 25 was allowed for 1.21.1) | Paper remapped the plugin in 388 ms and initialized `JadeBridgeExperimental`. That build rejected Java 25 under its then-current exact-Java-21 selector. The server reached `Done`; the adapter was not loaded. | Not shown in the supplied log. | Not tested. |
| Purpur 26.4 build `26.4-2663-HEAD@5b02f8e`, Java 25.0.5.1 | Plugin entrypoint loaded, then correctly rejected `PURPUR`; this is unsupported-platform rejection, not a Paper 26.4 adapter test. | Not shown in the supplied log. | Not tested. |

The supplied `pr.6` log confirms remapper compatibility for the JAR used in that run, but it predates the selector correction allowing Java 25 and therefore does not test adapter linkage or mapping. Re-run the updated JAR on Paper 1.21.1 under either Java 21 or Java 25. An earlier Paper 1.21.1 log reported configuration-version errors from a directory named `26.4`; keep separate fresh directories for each Minecraft version. Paper 26.4 / Java 25 and an unsupported Paper version such as 1.21.3 / Java 21 also remain to be tested.

## Current requested run: blocked before server startup

The three server JARs were fetched from the operator-supplied `DarkSpirit006/paper-server-jars` repository through GitHub's allowed git host and kept outside JadeBridge under `/tmp`; none is tracked or copied into the project. SHA-256 values are:

| Repository file | Embedded Minecraft version (`version.json`) | Paper build identifier from filename | Server JAR SHA-256 | Requested Java | Startup / selection / mapping / shutdown |
| --- | --- | --- | --- | --- | --- |
| `paper-1.21.1-133.jar` | 1.21.1 | 133 | `39bd8c00b9e18de91dcabd3cc3dcfa5328685a53b7187a2f63280c22e2d287b9` | 21 | Not run; no local Java executable or experimental plugin JAR. |
| `paper-26.4-67.jar` | 26.4 | 67 | `ad51e20a08f65ba808db3a7d22e39c780a6e26c948232262a23ffcd7715e7215` | 25 | Not run; no local Java executable or experimental plugin JAR. |
| `paper-1.21.3-83.jar` | 1.21.3 | 83 | `87e973e1d338e869e7fdbc4b8fadc1579d7bb0246a0e0cf6e5700ace6c8bc17e` | 21 | Not run; no local Java executable or experimental plugin JAR. |

No plugin SHA-256 can be reported: there is no built experimental JAR in this workspace. CI run `49136330118` passed the build/test/package workflow on commit `143d37e` and produced Actions artifact `plugin-jars` (archive SHA-256 `03bb329ed1b8fb0adad6181764eeadef17343d97507c6ee6703c472b438e1ca1`); that archive digest is not the inner experimental plugin-JAR digest, and the artifact has not been extracted here. Consequently none of the requested startup, adapter-selection, mapping/linkage, or shutdown outcomes was observed on these server binaries. The smoke script was not launched because its required Java binary and plugin file are absent.

Paperclip metadata inside each supplied JAR also specifies an extra Mojang server download before boot:

- 1.21.1: `mojang_1.21.1.jar` from `https://piston-data.mojang.com/v1/objects/59353fb40c36d304f2035d51e7d6e6baa98dc05c/server.jar` (expected SHA-256 `e3bc55693e93cda0188f2e60aea28113fc647c5e85a15fa3d1b347349231b4bb`).
- 1.21.3: `mojang_1.21.3.jar` from `https://piston-data.mojang.com/v1/objects/45810d238246d90e811d896f87b14695b7fb6839/server.jar` (expected SHA-256 `e153b89b02c0839cdf5e8c1d57c80dd42a3fffb80c60817632080c041bf8afb5`).
- 26.4: `mojang_26.4.jar` from `https://piston-data.mojang.com/v1/objects/61082a6d523bb729ae1e775a0c3c74bdee576c27/server.jar` (expected SHA-256 `1b7108022d738aa558ae4834cc361f9fc0082f63b9d4962f21b191866e62465d`).

`piston-data.mojang.com` is outside this session's allowed outbound hosts. These are Paperclip-declared dependencies, not downloads attempted in this run. No network restriction was bypassed. Real-server checks remain blocked pending authorized local provision of those exact files, JDK 21 and JDK 25, and access to the built experimental plugin JAR (or a permitted build environment).

## Jade client handshake and data requests (manual; not automated here)

The 26.4 and 1.21.1 protocol paths require separate matching Paper/client setups; do not use a result from one version as evidence for the other. For the 26.4 adapter, use Minecraft 26.4 with a Jade client release that identifies itself as protocol 9 for 26.4. For the 1.21.1 adapter, use Minecraft 1.21.1 with the matching Jade 15.11.1 client protocol. Join the corresponding test Paper server with an account that can run `/jadebridge` (the experimental bootstrap command has the `jadebridge.admin` permission and defaults to operators). Keep the server console log open.

1. On 26.4, confirm the console logs `Jade handshake with <player> (protocol 9)` after join. On 1.21.1, confirm the client registers `jade:server_ping_v1` and the server logs `Sent Jade 15.11.1 server_ping_v1 to <player>`.
2. On both targets, hover an ordinary in-range block with Jade visible and confirm the tooltip plus version-specific request/response logs. On 26.4, also hover an in-range living entity and confirm its Jade entity tooltip and entity-request log.
3. On 1.21.1, hover a renamed chest or other named block entity and confirm Jade shows its custom name from `jade:object_name`. Then target a baby animal with a matching Mob Growth tooltip (or a tadpole if available) and confirm the `jade:request_entity` path returns the remaining growth duration. With a controlled test client, also send malformed block/entity payloads and test per-player rate limits, out-of-reach targets, removed entities, and unloaded chunks; confirm invalid requests are rejected without loading chunks. Ender-dragon part requests are intentionally rejected by this adapter for now.
4. Run `/jadebridge` to verify the bootstrap reports the selected Minecraft version/platform. Disconnect and check that the normal shutdown path still completes when the server is stopped.

These markers are debug-only request-validation logs and record that the request decoded and was accepted into the handler. They are not substitutes for observing the client tooltip and resulting data. Save the complete client/server versions, exact Jade file/version, server build, Java version, and logs with any test report. No automated Jade client is included, and no real client handshake or block/entity request has been verified in this repository session. There is also no Folia run or Folia thread-ownership evidence from this procedure.

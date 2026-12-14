# Experimental combined-JAR runtime smoke procedure

This document contains the smoke procedure and the latest CI runtime results. Paper 1.21.1 and 26.4 completed adapter startup/selection and shutdown checks; Paper 1.21.3 completed the unsupported-version rejection and shutdown check. These are real server startup/lifecycle results, not Jade client handshake, provider-response, or tooltip evidence. The smoke script does not fetch binaries itself; CI obtains the pinned Paper and Mojang files only from the operator-supplied GitHub repository.

## Real Paper startup, selection, remapping, and shutdown

Requirements: a clean, separate test directory per Minecraft version, Python 3, `sha256sum`, a local Paper server JAR, its Paperclip-declared Mojang JAR, the combined artifact at `build/experimental/JadeBridge-experimental-universal.jar`, and a JDK of the exact requested feature version. Supply the Mojang JAR with `PAPERCLIP_MOJANG_JAR`; the script verifies it against the server's embedded `META-INF/download-context` and preloads it into `cache/<declared-filename>` before startup. Do not reuse a 26.4 server directory/configuration for 1.21.1; Paper reported newer-config-version warnings in the supplied cross-version log. The script starts Paper offline on loopback port 25565, accepts the Minecraft EULA only after an explicit `EULA_ACCEPTED=yes`, turns on JadeBridge debug logging, and disables bStats for the test.

The current exact experimental active selections are Paper Minecraft 26.4 / Java 25+ and Paper Minecraft 1.21.1 / Java 21+. The combined JAR caps every class file at Java 21 major version 65 because Paper 1.21.1's bundled ASM 9.7.1 plugin remapper rejects major version 69 before plugin selection. The 26.4 adapter is selected and instantiated only on Java 25+; its down-level class-file version is not proof that 26.4 server symbols remap or link correctly. CI startup/selection/shutdown checks now pass on both active Paper targets; Jade protocol behavior remains unverified.

For the Paper Minecraft 1.21.1 / Java 21 path:

```sh
EULA_ACCEPTED=yes \
JAVA_BIN=/absolute/path/to/jdk-21/bin/java \
PAPER_SERVER_JAR=/absolute/path/to/paper-1.21.1.jar \
PAPERCLIP_MOJANG_JAR=/absolute/path/to/mojang_1.21.1.jar \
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
PAPERCLIP_MOJANG_JAR=/absolute/path/to/mojang_26.4.jar \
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
PAPERCLIP_MOJANG_JAR=/absolute/path/to/mojang_1.21.3.jar \
EXPERIMENTAL_PLUGIN_JAR="$PWD/build/experimental/JadeBridge-experimental-universal.jar" \
EXPECTED_MINECRAFT=1.21.3 EXPECTED_JAVA=21 EXPECT_ADAPTER=unsupported \
SMOKE_OUTPUT_DIR="$PWD/build/smoke/paper-1.21.3-run-1" \
./scripts/smoke-experimental-paper.sh
```

That run should reach server readiness, log the fail-closed unsupported-combination diagnostic, log neither adapter activation/registration nor an adapter load failure, and shut the server down normally. This is a runtime selection smoke check only; the Java 21 class-loader assertion for the Java 25 adapter is a test, not a runtime result from this procedure.

The script fails if the supplied server JAR is not the expected Minecraft version, if Java's feature version differs from the specified version, if the plugin fails to enable/disable as expected, or if the server does not stop normally. It deliberately leaves logs and world data in the chosen output directory. Use a new directory for each run and manually remove old test data only after reviewing it. The `server.properties` uses port 25565; ensure it is free.

## Historical operator observations (superseded by the CI run below)

The following earlier outcomes were reported from Windows server logs. The plugin JAR SHA-256 was not included, so these observations cannot be tied cryptographically to a particular CI artifact; they are retained only as historical context.

| Server and runtime | Remap / plugin selection | Shutdown | Jade protocol |
| --- | --- | --- | --- |
| Paper 1.21.1 build `1.21.1-133-ver/1.21.1@3cb8529`, Java 25.0.5.1; plugin descriptor version `pr.6` (built before Java 25 was allowed for 1.21.1) | Paper remapped the plugin in 388 ms and initialized `JadeBridgeExperimental`. That build rejected Java 25 under its then-current exact-Java-21 selector. The server reached `Done`; the adapter was not loaded. | Not shown in the supplied log. | Not tested. |
| Purpur 26.4 build `26.4-2663-HEAD@5b02f8e`, Java 25.0.5.1 | Plugin entrypoint loaded, then correctly rejected `PURPUR`; this is unsupported-platform rejection, not a Paper 26.4 adapter test. | Not shown in the supplied log. | Not tested. |

The supplied `pr.6` log predates the selector correction allowing Java 25 and is not the basis for the current runtime conclusions. The later CI runs recorded below use the same locally built artifact across Paper 1.21.1 / Java 21, Paper 26.4 / Java 25, and the unsupported Paper 1.21.3 / Java 21 case. Keep the historical configuration-version warning in mind: use a fresh server directory for every Minecraft version.

## Latest CI smoke results

The existing Build job now runs the smoke script after building the experimental JAR. It fetches only the pinned files from `DarkSpirit006/paper-server-jars` through `github.com`, verifies the Paper JAR hashes, and for every server has the script compare the supplied Mojang JAR hash with `META-INF/download-context`. The script copies each matching Mojang JAR into the server's Paperclip cache path `cache/<filename>`. Each invocation receives the exact same locally built experimental JAR; its hash is checked against the CI output and recorded for every run. User acceptance of the Minecraft EULA is supplied as `EULA_ACCEPTED=yes` for these isolated CI servers.

Latest fully completed run: [Build run 49229786936](https://github.com/DarkSpirit006/JadeBridge/actions/runs/49229786936), commit `b42aa02`. Build, unit tests, artifact checks, all three real-server smoke tests, and log upload passed. Plugin JAR SHA-256: `2a122e097a931ea3ecd7b7146d0344109056fdd8217b547ebb633044d4b2a49a`.

| Paper JAR / build | Minecraft | Java feature verified by smoke script | Paper JAR SHA-256 | Paperclip Mojang hash expected = fetched | Startup / selection / mapping | Shutdown |
| --- | --- | ---: | --- | --- | --- | --- |
| `paper-1.21.1-133.jar`, build 133 | 1.21.1 | 21 | `39bd8c00b9e18de91dcabd3cc3dcfa5328685a53b7187a2f63280c22e2d287b9` | `e3bc55693e93cda0188f2e60aea28113fc647c5e85a15fa3d1b347349231b4bb` = same | Server reached `Done`; 1.21.1 Paper adapter selected and its enable marker appeared; no mapping/linkage failure was reported. | Script's clean-stop, adapter-stop, and bootstrap-shutdown checks passed. |
| `paper-26.4-67.jar`, build 67 | 26.4 | 25 | `ad51e20a08f65ba808db3a7d22e39c780a6e26c948232262a23ffcd7715e7215` | `1b7108022d738aa558ae4834cc361f9fc0082f63b9d4962f21b191866e62465d` = same | Server reached `Done`; Paper 26.4 adapter registration and selector activation markers appeared; no mapping/linkage failure was reported. | Script's clean-stop, adapter-stop, and bootstrap-shutdown checks passed. |
| `paper-1.21.3-83.jar`, build 83 | 1.21.3 | 21 | `87e973e1d338e869e7fdbc4b8fadc1579d7bb0246a0e0cf6e5700ace6c8bc17e` | `e153b89b02c0839cdf5e8c1d57c80dd42a3fffb80c60817632080c041bf8afb5` = same | Server reached `Done`; fail-closed unsupported-version diagnostic appeared; no adapter activation or load-failure marker was found. | Script's normal Paper shutdown and zero-exit checks passed. |

The exact Java major version is validated from the launched executable and recorded in each `test-metadata.txt`; the test ran with Java 21 for 1.21.1 and 1.21.3, and Java 25 for 26.4. The smoke-log artifact is `runtime-smoke-logs-49229786936` (archive SHA-256 `292fe6bb59a3b6040ebfed7440912cdfd779d63ac89653246457988234f7081a`). The experimental plugin artifact is named `plugin-jars-2a122e097a931ea3ecd7b7146d0344109056fdd8217b547ebb633044d4b2a49a`; its archive hash is distinct from the plugin hash. The uploaded server logs and metadata are available in that Actions run's artifact; the CI job summary also prints per-server test metadata and selected log markers.

No server mapping or adapter-loading failures were observed in this run, so no runtime fix was needed. These startup/lifecycle tests do not exercise a Jade client. No Jade handshake, request/response, or visible tooltip result is claimed.

## Manual Jade client handshake, request, and tooltip procedure

The real-server smoke does not include a Minecraft client. Run each client profile separately against the same final combined JAR and matching Paper server version; never transfer a result between versions. Use a client/Jade version pair matching the exact table below:

| Paper Minecraft | Jade client release line | Wire contract implemented in this artifact |
| --- | --- | --- |
| 1.21.1 | 15.11.1 | `jade:server_ping_v1`, custom block name, mob growth, visible potion effects |
| 1.21.3 | 16.0.4 | `jade:server_ping_v1`, custom block name, mob growth, visible potion effects |
| 26.1.2 | matching 26.1.x Jade build | protocol 9, target-specific nested Paper payload |
| 26.2 | matching 26.2.x Jade build | protocol 9, target-specific nested Paper payload |
| 26.3 | matching 26.3.x Jade build | protocol 9, target-specific nested Paper payload |
| 26.4 | matching 26.4.x Jade build | protocol 9, direct Paper adapter |

Use the exact Jade build compatible with the Minecraft client; the line alone is not a substitute for recording the mod file/version. Join the matching Paper test server, keep the server log open, and run `/jadebridge status` and `/jadebridge providers` with an operator account. Record the server build, Java feature version, exact combined-plugin SHA-256, client version, Jade file name/hash, and full client/server logs.

1. **Handshake/ping:** on 1.21.1 and 1.21.3, confirm the client registers `jade:server_ping_v1` and the server logs the matching `Sent Jade 15.11.1` or `Sent Jade 16.0.4 server_ping_v1` line. On 26.x, confirm the client completes protocol 9 and the server logs the handshake. A server `Done` or adapter activation line is not handshake evidence.
2. **Block request and visible tooltip:** hover an ordinary in-range block. On the legacy targets, also place a chest, rename it in an anvil, and hover it; Jade should show the custom name supplied by `jade:object_name`. Compare the visible text with the server-side custom name.
3. **Entity request and visible tooltip:** summon a baby cow near the player (for example, `/summon minecraft:cow ~ ~ ~ {Age:-1200}`) and hover it; the mob-growth tooltip should show the remaining time, approximately one minute. Apply a visible effect to a nearby living entity (for example, `/effect give @e[type=minecraft:cow,sort=nearest,limit=1] minecraft:speed 30 0 false`) and verify Jade displays the effect and duration. On 1.21.1/1.21.3 these exercise the advertised `minecraft:mob_growth` and `minecraft:potion_effects` providers; on 26.x they exercise the target's normal provider registry.
4. **Security/lifecycle:** repeat with a second client, move out of range, disconnect during repeated hovers, then stop the server normally. For malformed payload, unknown provider, and rate-limit cases, use a controlled test client that can send plugin-message bytes; do not infer those cases from ordinary UI behavior. Confirm no unloaded chunk is forced and no server exception or off-thread access is logged.

Capture the actual visible tooltips (screenshots or screen recording) alongside exact versions and hashes. If a compatible licensed client is not available, mark handshake/request/tooltip as **not tested**. The repository's protocol and provider fixtures are not substitutes for this manual client evidence. Folia movement/region ownership and non-Paper server families remain separate, unqualified tests.

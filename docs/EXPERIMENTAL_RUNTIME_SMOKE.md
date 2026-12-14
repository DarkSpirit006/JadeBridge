# Experimental combined-JAR runtime smoke procedure

This document contains the smoke procedure and latest CI runtime results. The same experimental combined JAR completed real Paper startup, target-adapter load/selection, and clean shutdown on Paper 1.21.1, 1.21.3, 26.1.2, 26.2, 26.3, and 26.4 using the matching Java major versions. These are loader/lifecycle results only—not Jade client handshake, provider request, or tooltip evidence. The smoke script does not fetch binaries itself; CI obtains pinned Paper and Mojang inputs only from the operator-supplied GitHub repository.

## Real Paper startup, selection, remapping, and shutdown

Requirements: a clean, separate test directory per Minecraft version, Python 3, `sha256sum`, a local Paper server JAR, its Paperclip-declared Mojang JAR, the combined artifact at `build/experimental/JadeBridge-experimental-universal.jar`, and a JDK of the exact requested feature version. Supply the Mojang JAR with `PAPERCLIP_MOJANG_JAR`; the script verifies it against the server's embedded `META-INF/download-context` and preloads it into `cache/<declared-filename>` before startup. Do not reuse a 26.4 server directory/configuration for 1.21.1; Paper reported newer-config-version warnings in the supplied cross-version log. The script starts Paper offline on loopback port 25565, accepts the Minecraft EULA only after an explicit `EULA_ACCEPTED=yes`, turns on JadeBridge debug logging, and disables bStats for the test.

The combined JAR has exact active selections for Paper 1.21.1 and 1.21.3 / Java 21+, Paper 26.1.2, 26.2, and 26.3 / Java 25+, and Paper 26.4 / Java 25+. Outer classes are capped at Java 21 major 65 so older Paper remappers can inspect the bootstrap; the 26.x target payloads are embedded as nested plugin JAR resources and only the selected payload is extracted and loaded by Paper's plugin manager/classloader after Java/version checks. CI smoke has passed startup/selection/shutdown on all six exact Paper builds. Jade protocol behavior is still unverified by a real client.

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

For a clean unsupported-combination check, for example Paper Minecraft 1.21.4 / Java 21, use a separate empty output directory and the same artifact:

```sh
EULA_ACCEPTED=yes \
PAPER_SERVER_JAR=/absolute/path/to/paper-1.21.4.jar \
PAPERCLIP_MOJANG_JAR=/absolute/path/to/mojang_1.21.4.jar \
EXPERIMENTAL_PLUGIN_JAR="$PWD/build/experimental/JadeBridge-experimental-universal.jar" \
EXPECTED_MINECRAFT=1.21.4 EXPECTED_JAVA=21 EXPECT_ADAPTER=unsupported \
SMOKE_OUTPUT_DIR="$PWD/build/smoke/paper-1.21.4-run-1" \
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

The supplied `pr.6` log predates the selector correction allowing Java 25 and is not the basis for the current runtime conclusions. The latest full CI run recorded below uses the same locally built artifact across all six exact Paper targets. Keep the historical configuration-version warning in mind: use a fresh server directory for every Minecraft version.

## Latest CI smoke results

Latest full run: [Build 49252327265](https://github.com/DarkSpirit006/JadeBridge/actions/runs/49252327265), commit `66cdb64`. Gradle build/unit tests, artifact checks, six real Paper startup/adapter/shutdown smokes, and log upload all passed. The exact same outer plugin JAR was used for every case: SHA-256 `59eaa91d6ab87236214984c655612114fea9bd8acaddd785d08f50e08c3d52e6` (`build/experimental/JadeBridge-experimental-universal.jar` in the CI workspace).

| Paper JAR / build | Minecraft | Java | Paper JAR SHA-256 | Matching Mojang JAR SHA-256 (Paperclip-verified and staged) | Runtime evidence |
| --- | --- | ---: | --- | --- | --- |
| `paper-1.21.1-133.jar` / 133 | 1.21.1 | 21 | `39bd8c00b9e18de91dcabd3cc3dcfa5328685a53b7187a2f63280c22e2d287b9` | `e3bc55693e93cda0188f2e60aea28113fc647c5e85a15fa3d1b347349231b4bb` | Server reached `Done`; 1.21.1 adapter selected/registered; clean plugin and server shutdown. |
| `paper-1.21.3-83.jar` / 83 | 1.21.3 | 21 | `87e973e1d338e869e7fdbc4b8fadc1579d7bb0246a0e0cf6e5700ace6c8bc17e` | `e153b89b02c0839cdf5e8c1d57c80dd42a3fffb80c60817632080c041bf8afb5` | Server reached `Done`; Jade 16 adapter registered after Paper loaded/linked it; clean channel/listener and server shutdown. |
| `paper-26.1.2-74.jar` / 74 | 26.1.2 | 25 | `1d70b1dab9cf4a6de615209a536f3a45a2186240253c428213ce2188ab95e5f7` | `cd47e7c38328f64768fd17af8fcd8b22496b40b63d4ffee81e71ae059fedcb42` | Isolated nested 26.1.2 payload loaded/enabled by Paper; target entrypoint reached enabled marker; nested plugin and server shut down cleanly. |
| `paper-26.2-135.jar` / 135 | 26.2 | 25 | `ef3dbc68b013deafdbbee3bebf1ba351671ebcda94a8f136809b7532d5ba2fe1` | `cdacdfb25898de5e4b4b0e5ddcc2722f77067e46605709c2d886c000ebb63ec5` | Isolated nested 26.2 payload loaded/enabled by Paper; target entrypoint reached enabled marker; nested plugin and server shut down cleanly. |
| `paper-26.3-277.jar` / 277 | 26.3 | 25 | `7b1ede07ecd07adea3b6fa1f6438a4e05c9ad7884306f9f91529e702be66c425` | `d052f14d7a173734fba553711e5b570162e2f2a313267ee31a21b975a679be64` | Isolated nested 26.3 payload loaded/enabled by Paper; target entrypoint reached enabled marker; nested plugin and server shut down cleanly. |
| `paper-26.4-67.jar` / 67 | 26.4 | 25 | `ad51e20a08f65ba808db3a7d22e39c780a6e26c948232262a23ffcd7715e7215` | `1b7108022d738aa558ae4834cc361f9fc0082f63b9d4962f21b191866e62465d` | Existing direct 26.4 adapter registration passed; clean adapter and server shutdown. |

For every run, CI checked the server JAR against a pinned SHA-256 and the smoke script validated the supplied Mojang JAR against Paper's embedded `META-INF/download-context` before staging it under `cache/<declared-filename>`. Metadata records Java executable/version, expected adapter, and plugin/server/Mojang hashes. The runtime log artifact is `runtime-smoke-logs-49252327265` (archive digest `sha256:127ce3e3eabde2310cbf0758bb13b6b9f16db5fba22f160e9351578968a3ffe8`); the plugin artifact is `plugin-jars-59eaa91d6ab87236214984c655612114fea9bd8acaddd785d08f50e08c3d52e6` (archive digest `sha256:f99dad9696e8d23d348ad8f9a5be3d2ea5b58b9b22567625a1e1e84495ccb193`). The artifact name contains the plugin file SHA; archive digest is separately reported by GitHub.

These runs provide Paper remapping/plugin-loader evidence for the six exact builds and clean lifecycle evidence. They do **not** verify Jade handshakes, block/entity requests, visible tooltips, reload-in-place behavior, Folia, or non-Paper server families. The combined artifact remains experimental and is not the final 1.2.0 release artifact.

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

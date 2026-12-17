<div align="center">

<img src="assets/JadeBridge.png" alt="JadeBridge logo" width="160">

# JadeBridge

Server-side support for the [Jade](https://github.com/Snownee/Jade) client mod. The four normal
release outputs remain separate Paperweight target JARs for Minecraft 26.1.2–26.4. CI also builds
one **experimental** combined JAR with Paper paths for 1.21.1, 1.21.3, and 26.1.2–26.4. Its real
server tests verify startup, exact selection, adapter/payload loading, and shutdown—not Jade client
handshakes or tooltip behavior. It is not a release recommendation or a claim of complete support.

[![Build][build-badge]][build-link]
[![Code Quality][codefactor-badge]][codefactor-link]
[![Release][release-badge]][release-link]
[![Downloads][downloads-badge]][downloads-link]
[![Stars][stars-badge]][stars-link]
[![Java][java-badge]][java-link]
[![Gradle][gradle-badge]][gradle-link]
[![Paper API][paper-api-badge]][paper-link]
[![License][license-badge]][license-link]

[![bStats Statistics](https://bstats.org/signatures/bukkit/JadeBridge.svg)](https://bstats.org/plugin/bukkit/JadeBridge/34905)

</div>

JadeBridge supplies the server-side data that the Jade client cannot read on its own,
including container contents, brewing progress, beehive contents, animal ownership and
breeding cooldowns. Provider details are version-dependent; see the Jade compatibility notes. Players still need the Jade client mod;
players without Jade are ignored.

JadeBridge uses bStats to collect anonymous, aggregate plugin usage statistics. Set
`bstats.enabled` to `false` in the plugin configuration to opt out.

## Compatibility

The four 26.x target implementations remain separate normal build/release JARs. The experimental
combined artifact embeds exact 26.1.2, 26.2, and 26.3 plugin payloads as nested resources, keeps
26.4's direct adapter, and now contains independent Paper adapters for Minecraft 1.21.0, 1.21.1,
1.21.3, and 1.21.4–1.21.11. Minecraft 1.21.2 remains excluded. All 15 exact Paper cells in this
matrix passed the current CI build/tests and startup/selection/loading/shutdown smoke on one
experimental JAR. This is lifecycle evidence only: no Jade client handshake, request, provider decode,
or tooltip has been verified. The experimental artifact is not a release/install recommendation. See [`JADE_CLIENT_VALIDATION.md`](docs/JADE_CLIENT_VALIDATION.md) for the manual client protocol/tooltip procedure and [`COMPATIBILITY_ROADMAP.md`](docs/COMPATIBILITY_ROADMAP.md) for exact non-Paper artifact requirements.

| Target ID | Minecraft | Exact Paper smoke fixture | Jade protocol era | Java |
| --- | --- | --- | --- | --- |
| `mc1_21` | `1.21.0` | `paper-1.21-130.jar` | Jade 15.1.5, `server_ping_v1` | 21 |
| `mc1_21_1` | `1.21.1` | `paper-1.21.1-133.jar` | Jade 15.11.1, `server_ping_v1` | 21 |
| `mc1_21_3` | `1.21.3` | `paper-1.21.3-83.jar` | Jade 16.0.4, `server_ping_v1` | 21 |
| `mc1_21_4` | `1.21.4` | `paper-1.21.4-232.jar` | Jade 17.2.2, handshake 7 | 21 |
| `mc1_21_5` | `1.21.5` | `paper-1.21.5-114.jar` | Jade 18.2.0, handshake 7 | 21 |
| `mc1_21_6` | `1.21.6` | `paper-1.21.6-48.jar` | Jade 19.0.1, handshake 8 | 21 |
| `mc1_21_7` | `1.21.7` | `paper-1.21.7-32.jar` | Jade 19.1.1, handshake 8 | 21 |
| `mc1_21_8` | `1.21.8` | `paper-1.21.8-60.jar` | Jade 19.3.2, handshake 8 | 21 |
| `mc1_21_9` | `1.21.9` | `paper-1.21.9-59.jar` | Jade 20.1.0, handshake 9 | 21 |
| `mc1_21_10` | `1.21.10` | `paper-1.21.10-130.jar` | Jade 20.x, handshake 9 | 21 |
| `mc1_21_11` | `1.21.11` | `paper-1.21.11-133.jar` | Jade 21.1.6, handshake 9 | 21 |
| `mc26_1_2` | `26.1.2` | `paper-26.1.2-74.jar` | Jade protocol 9 era | 25 |
| `mc26_2` | `26.2` | `paper-26.2-135.jar` | Jade protocol 9 era | 25 |
| `mc26_3` | `26.3` | `paper-26.3-277.jar` | Jade protocol 9 era | 25 |
| `mc26_4` | `26.4` | `paper-26.4-67.jar` | Jade protocol 9 era | 25 |

PR Build run [49274858675](https://github.com/DarkSpirit006/JadeBridge/actions/runs/49274858675)
passed Gradle build/tests, artifact checks, and the real-Paper smoke matrix for the exact fixtures above
on commit `9418c12`. The same run uploaded `JadeBridge-experimental-universal.jar` in artifact
`plugin-jars-3b24caa1f2dc1c792f9de9fb8e55087328c33431df330cb76c73a583039f2571` (the suffix is the
experimental JAR SHA-256). None of the smoke cases used a Jade client. The adapters implement a
selected provider subset, not full Jade provider parity; see
[`EXPERIMENTAL_PAPER_121_PROTOCOL_MATRIX.md`](docs/EXPERIMENTAL_PAPER_121_PROTOCOL_MATRIX.md).
The four normal release outputs remain unchanged and are not replaced by this experimental JAR.

At startup, each target implementation validates the exact Minecraft version. The experimental bootstrap only selects Paper. The normal Paper descriptor now sets `folia-supported: false`, and the shared implementation fails closed on Purpur, Folia, Spigot, CraftBukkit, and unknown servers until those exact families are qualified.

### Bukkit-family claims

Two lifecycle-level claims only, matching the registry's two `BUKKIT_FAMILY` tuples exactly. No Jade client handshake, request, provider decode, or tooltip has been verified on these servers.

| Server coordinate | Claim |
| --- | --- |
| Spigot 26.4 (bukkit) | Spigot 26.4 (bukkit): adapter active — lifecycle evidence, no Jade-client verification |
| CraftBukkit 26.4 (bukkit) | CraftBukkit 26.4 (bukkit): adapter active — lifecycle evidence, no Jade-client verification |

### Other server families

Purpur and Folia are not verified or advertised as supported. Spigot and CraftBukkit are claimed only for the exact 26.4 coordinate in the table above (lifecycle evidence only); every other Spigot/CraftBukkit version stays fail-closed. Folia scheduler calls in the implementation are not evidence of correct region ownership; no multi-region/concurrency run has been performed. These families need exact server builds, mapping/lifecycle work where required, and runtime/client tests.

## Installation

1. Download the `JadeBridge-<version>-mc<minecraft>.jar` matching your server's exact Minecraft version
   from [Modrinth][modrinth-link] or [GitHub Releases][release-link], or build it from source.
2. Put that single JAR in the server's `plugins` directory.
3. Start or restart the server.
4. Make sure players have the matching Jade client mod installed for that Minecraft version.

On first startup, JadeBridge creates `plugins/JadeBridge/config.yml`.

## Update Checker & Modrinth Versioning

- **Plugin version (`paper-plugin.yml`)**: plain `MAJOR.MINOR.PATCH` (for example `1.1.0`).
- **GitHub Releases**: one tag `v<PLUGIN_VERSION>` attaching all target JARs (`JadeBridge-<PLUGIN_VERSION>-mc<MINECRAFT_VERSION>.jar`).
- **Modrinth Releases**: one release entry per target JAR with `version_number` `<PLUGIN_VERSION>+mc<MINECRAFT_VERSION>`
  (for example `1.1.0+mc26.3`), `version_type: "release"`, exact `game_versions` (`["26.3"]`), and loader `["paper"]`; unverified forks are not declared.
- **Compatibility-aware `/jadebridge update`**: queries Modrinth for the server's exact `Bukkit.getServer().getMinecraftVersion()`,
  validates `version_type == "release"`, exact `game_versions` membership, and SemVer precedence (ignoring `+mc...` build metadata while
  still accepting legacy `X.Y.Z` releases with matching `game_versions`). A newer plugin release published only for another Minecraft
  version is never offered as an update.

## Commands

Every command requires the `jadebridge.admin` permission, which defaults to operators. Grant it
to other roles through your permissions plugin.

| Command | Description |
| --- | --- |
| `/jadebridge status` | Show the server/target Minecraft version, protocol version, active sessions and request counters |
| `/jadebridge providers` | List registered block and entity providers |
| `/jadebridge reload` | Reload the configuration and reset request counters |
| `/jadebridge update` | Check the latest stable Modrinth release compatible with this server's exact Minecraft version |
| `/jadebridge debug` | Show the current debug setting |
| `/jadebridge debug on` | Enable debug logging |
| `/jadebridge debug off` | Disable debug logging |

## Configuration

```yaml
enabled: true
debug: false
bstats:
  enabled: true
rate-limit:
  block-requests: 20
  entity-requests: 20
max-position-deviation: 21
config-overrides: {}
```

- `enabled` controls whether Jade messages are handled.
- `debug` enables additional request and provider error logging.
- `bstats.enabled` controls anonymous aggregate metrics. Set it to `false` to disable
  JadeBridge's bStats reporting. Restart the server for this setting to take effect.
- `rate-limit.block-requests` and `rate-limit.entity-requests` set per-player request limits per
  second. New Jade sessions use the configured values; existing sessions keep their current limits.
- `max-position-deviation` is the extra distance allowed by the server-side reach check, in blocks.
  Jade registers this as a game rule in its own server implementation, but Paper plugins cannot add
  that game rule after registry initialization. This value takes effect when the configuration is
  reloaded.
- `config-overrides` sends values to the Jade client during its handshake. Keys are Jade config
  IDs; supported values are booleans, numbers and strings.

For example:

```yaml
config-overrides:
  'minecraft:entity_health': true
  'minecraft:potion_effects.limit': 4
```

## Build and test

Use JDK 25 to build the four configured 26.x targets. The 11 exact-version 1.21 adapters are built and tested as part of the experimental combined-artifact workflow; they are not normal release-target JARs. The experimental JAR is assembled with its dedicated Gradle task and is not a release/install recommendation:

```bash
./gradlew clean build
```

Or build and test one configured target, for example `buildMc26_3`:

```bash
./gradlew buildMc26_3
```

On Windows, run `gradlew.bat clean build` in PowerShell or Command Prompt. Target definitions live in
`gradle/targets.gradle`, and each configured subproject (for example `:targets:mc26_3`) compiles independently against its own [Paperweight Userdev](https://docs.papermc.io/paper/dev/userdev/)
bundle. No running Minecraft server is needed for the unit tests.

All distributable JARs are collected into `build/libs/` alongside the generated Modrinth metadata manifest
at `build/modrinth/release-manifest.json`.

### Publishing Releases

- **GitHub Releases**: run the **Release** workflow manually (`workflow_dispatch`). It validates the Gradle
  `X.Y.Z` version, runs `clean build`, verifies that every target JAR from `build/modrinth/release-manifest.json`
  is present, and attaches all target JARs to tag `v<version>`.
- **Modrinth Releases**: upload each target JAR in `build/libs/` as a separate Modrinth version entry using
  the exact `version_number`, `game_versions`, `loaders` and `version_type` fields generated in
  `build/modrinth/release-manifest.json`.

## Documentation

- [Architecture](docs/ARCHITECTURE.md) — multi-target layout, lifecycle, request flow and security checks
- [Protocol notes](docs/JADE_PROTOCOL.md) — channels, payloads and handshake ordering across Minecraft 26.1.2–26.4
- [Feature matrix](docs/JADE_FEATURE_MATRIX.md) — server-side providers and per-version differences
- [Jade version notes](docs/JADE_VERSION.md) — verified Paper bundles, Jade versions and target matrix

## Limitations

- The plugin implements server-side data only. Jade's client-side overlays and features that can be
  derived from vanilla client data remain the client's responsibility.
- Paper plugins cannot register Jade's `jade:max_position_deviation` game rule after the game-rule
  registry is frozen, so JadeBridge exposes the value through its own configuration instead.
- Access to a small number of private Minecraft members uses reflection. Those lookups may need
  updates when Minecraft changes its internal implementation.

## License

JadeBridge is released under the MIT License. See [LICENSE](LICENSE).

[build-badge]: https://img.shields.io/github/actions/workflow/status/DarkSpirit006/JadeBridge/build.yml?branch=main&style=for-the-badge&logo=githubactions&logoColor=white&label=Build
[build-link]: https://github.com/DarkSpirit006/JadeBridge/actions/workflows/build.yml
[codefactor-badge]: https://img.shields.io/codefactor/grade/github/DarkSpirit006/JadeBridge?style=for-the-badge&logo=codefactor&logoColor=white&label=Code%20Quality
[codefactor-link]: https://www.codefactor.io/repository/github/darkspirit006/jadebridge
[release-badge]: https://img.shields.io/github/v/release/DarkSpirit006/JadeBridge?style=for-the-badge&logo=github&logoColor=white&label=Release
[release-link]: https://github.com/DarkSpirit006/JadeBridge/releases/latest
[downloads-badge]: https://img.shields.io/modrinth/dt/jadebridge?style=for-the-badge&logo=modrinth&logoColor=white&label=Downloads
[downloads-link]: https://modrinth.com/plugin/jadebridge
[modrinth-link]: https://modrinth.com/project/jadebridge
[stars-badge]: https://img.shields.io/github/stars/DarkSpirit006/JadeBridge?style=for-the-badge&logo=github&logoColor=white&label=Stars
[stars-link]: https://github.com/DarkSpirit006/JadeBridge/stargazers
[java-badge]: https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2FDarkSpirit006%2FJadeBridge%2Frefs%2Fheads%2Fmain%2Fbuild.gradle&search=JavaLanguageVersion%5C.of%5C%28%28%5Cd%2B%29%5C%29&replace=%241%2B&style=for-the-badge&logo=openjdk&logoColor=white&label=Java&color=f89820&cacheSeconds=300
[java-link]: https://adoptium.net/temurin/
[gradle-badge]: https://img.shields.io/badge/dynamic/regex?url=https%3A%2F%2Fraw.githubusercontent.com%2FDarkSpirit006%2FJadeBridge%2Frefs%2Fheads%2Fmain%2Fgradle%2Fwrapper%2Fgradle-wrapper.properties&search=gradle-%28%5B0-9.%5D%2B%29-bin&replace=%241&style=for-the-badge&logo=gradle&logoColor=white&label=Gradle&color=0f6b78&cacheSeconds=300
[gradle-link]: https://gradle.org/
[paper-api-badge]: https://img.shields.io/badge/Paper%20API-26.1.2--26.4-33b5e5?style=for-the-badge&logo=papermc&logoColor=white
[paper-link]: https://papermc.io/
[license-badge]: https://img.shields.io/github/license/DarkSpirit006/JadeBridge?style=for-the-badge&logo=opensourceinitiative&logoColor=white&label=License
[license-link]: LICENSE

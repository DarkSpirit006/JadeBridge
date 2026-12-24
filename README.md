<div align="center">

<img src="assets/JadeBridge.png" alt="JadeBridge logo" width="160">

# JadeBridge

Server-side support for the [Jade](https://github.com/Snownee/Jade) client mod. One Paper-family
universal JAR covers Minecraft 1.21.0, 1.21.1, 1.21.3–1.21.11, and 26.1.2–26.4. Its real
server tests verify startup, exact selection, adapter/payload loading, and shutdown—not Jade client
handshakes or tooltip behavior. It is not a claim of complete support.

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

One universal JAR embeds exact 26.1.2, 26.2, and 26.3 plugin payloads as nested resources, keeps
26.4's direct adapter, and contains independent Paper adapters for Minecraft 1.21.0, 1.21.1,
1.21.3, and 1.21.4–1.21.11. Minecraft 1.21.2 remains excluded. The registry qualifies 40 exact
cells — 16 Paper, 16 Purpur, and 8 Folia (there is no Folia 26.4 or 26.4.1) — and all of the
40 qualified cells passed their CI build/tests and startup/selection/loading/shutdown smoke on
the same JAR (lifecycle smoke; not client-verified). This is lifecycle evidence only: no Jade
client handshake, request, provider decode, or tooltip has been verified. See
[`JADE_CLIENT_VALIDATION.md`](docs/JADE_CLIENT_VALIDATION.md) for the manual client protocol/tooltip procedure.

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
| `mc26_4` | `26.4` | `paper-26.4-67.jar` and `paper-26.4.1-81.jar` | Jade protocol 9 era | 25 |

Every PR build runs Gradle build/tests, artifact checks, and the real-Paper smoke matrix for the
exact fixtures above against the same universal JAR; the `plugin-jars-<sha256>` artifact name suffix
is that JAR's SHA-256. None of the smoke cases used a Jade client. The adapters implement a
selected provider subset, not full Jade provider parity; see
[`JADE_FEATURE_MATRIX.md`](docs/JADE_FEATURE_MATRIX.md).

At startup, each target implementation validates the exact Minecraft version. The bootstrap selects Paper directly and selects Purpur/Folia only through the registry's exact (family, version, Java) tuples. All descriptors set `folia-supported: true`, and the shared implementation fails closed on Spigot, CraftBukkit, unknown servers, and any family/version combination without a registry tuple.

### Other server families

The 16 Purpur and 8 Folia cells are lifecycle-smoke qualified only: every claim for them is
worded "lifecycle smoke; not client-verified", and no Jade client has run against them (client
evidence is tracked separately in [`JADE_CLIENT_VALIDATION.md`](docs/JADE_CLIENT_VALIDATION.md)).
Folia additionally requires the checked-in threading audit
([`FOLIA_THREADING_AUDIT.md`](docs/FOLIA_THREADING_AUDIT.md)); scheduler calls in the
implementation are not by themselves evidence of correct region ownership. Spigot and
CraftBukkit remain fail-closed and are not verified or advertised as supported.

## Installation

1. Download the `JadeBridge-<version>.jar` universal JAR from [GitHub Releases][release-link]
   (published as a pre-release), or build it from source.
2. Put that single JAR in the server's `plugins` directory.
3. Start or restart the server.
4. Make sure players have the matching Jade client mod installed for that Minecraft version.

On first startup, JadeBridge creates `plugins/JadeBridge/config.yml`.

## Update Checker & Modrinth Versioning

- **Plugin version (`paper-plugin.yml`)**: SemVer with an optional prerelease suffix (for example `2.0.0-pre.1`).
- **GitHub Releases**: one pre-release tag `v<PLUGIN_VERSION>` attaching the universal JAR (`JadeBridge-<PLUGIN_VERSION>.jar`).
- **Modrinth Releases**: one release entry per target JAR with `version_number` `<PLUGIN_VERSION>+mc<MINECRAFT_VERSION>`
  (for example `2.0.0-pre.1+mc26.3`), `version_type: "release"`, exact `game_versions` (`["26.3"]`), and loader `["paper"]`; unverified forks are not declared.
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

Use JDK 25 to build the four configured 26.x targets. The 11 exact-version 1.21 adapters are built and tested as part of the universal JAR workflow. The universal JAR is assembled with its dedicated Gradle task:

```bash
./gradlew clean build
```

Or build and test one configured target, for example `buildMc26_3`:

```bash
./gradlew buildMc26_3
```

On Windows, run `gradlew.bat clean build` in PowerShell or Command Prompt. Target definitions live in
`gradle/targets.gradle`, and each configured subproject (for example `:compat-mc26_3`) compiles independently against its own [Paperweight Userdev](https://docs.papermc.io/paper/dev/userdev/)
bundle. No running Minecraft server is needed for the unit tests.

All distributable JARs are collected into `build/libs/` alongside the generated Modrinth metadata manifest
at `build/modrinth/release-manifest.json`.

### Publishing Releases

- **GitHub Releases**: run the **Release** workflow manually (`workflow_dispatch`). It reads the
  `X.Y.Z` version from `gradle.properties`, runs `clean build`, and publishes a GitHub pre-release
  tag `v<version>` attaching exactly one universal JAR, `JadeBridge-<version>.jar`.
- **Modrinth Releases**: upload each target JAR in `build/libs/` as a separate Modrinth version entry using
  the exact `version_number`, `game_versions`, `loaders` and `version_type` fields generated in
  `build/modrinth/release-manifest.json`.

## Documentation

- [Architecture](docs/ARCHITECTURE.md) — multi-target layout, lifecycle, request flow and security checks
- [Protocol notes](docs/JADE_PROTOCOL.md) — channels, payloads and handshake ordering across Minecraft 26.1.2–26.4
- [Feature matrix](docs/JADE_FEATURE_MATRIX.md) — server-side providers and per-version differences
- [Automated wire validation](docs/AUTOMATED_WIRE_VALIDATION.md) — paper-26.4 protocol-bot report with byte quotes
- [Platform support registry](docs/PLATFORM_SUPPORT_REGISTRY.md) — evidence-keyed qualified cells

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

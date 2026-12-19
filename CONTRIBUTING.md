# Contributing

Bug reports, compatibility fixes and focused improvements are welcome.

## Set up the project

- Install JDK 25 for the currently configured 26.x target builds.
- Clone the repository.
- Run `./gradlew clean build` (or `gradlew.bat clean build` on Windows) to build and test all
  currently buildable Minecraft targets (26.1.2–26.4; see `gradle/targets.gradle`), or run one
  target such as `./gradlew buildMc26_3`. The 1.21 rows are metadata only, not working targets.

The first build downloads Paper's mapped development bundles via Paperweight Userdev. Unit tests do
not require a running server, but passing compilation/tests alone does not establish runtime or
Folia compatibility.

## Adding a new Minecraft target

1. Verify that an official `io.papermc.paper:dev-bundle` exists on `repo.papermc.io` and check
   `apiVersioning.json` inside the matching `paper-api` artifact for the exact `currentApiVersion` string.
2. Inspect the corresponding upstream `Snownee/Jade` branch for `Jade.PROTOCOL_VERSION`, packet codecs,
   and `StreamServerDataProvider` changes.
3. Add an entry to `gradle/targets.gradle` and create the target project and place API-delta implementations in its compatibility tier or target source tree.
4. Run `./gradlew clean build` and verify the new JAR and `build/modrinth/release-manifest.json`.

## Before opening a pull request

- Run `./gradlew clean build` and include relevant test coverage.
- Keep protocol changes aligned with the targeted Jade releases. Update `docs/JADE_PROTOCOL.md`,
  `docs/JADE_VERSION.md` and `docs/JADE_FEATURE_MATRIX.md` when their information changes.
- Keep provider behavior consistent with Jade's server-side implementation unless a deliberate
  difference is documented.
- Avoid adding dependencies when the Paper API or JDK already provides what is needed.
- Do not commit generated files from `build/`, `targets/*/build/`, local server data or IDE workspace settings.

For bug reports, include the exact Minecraft version, JadeBridge JAR filename, Paper/Purpur/Folia build,
Java version and relevant server log output. Remove IP addresses, tokens and other private data before posting logs.

# B3 pass-2b operator package — spigot-26.4 client vertical slice

Self-contained run-book for **one operator session** against the single B3 target
`spigot-26.4`. An operator with **Java 25**, a **Minecraft account**, and internet access can
execute everything below without reading any other document. Agent-prepared inputs are marked
**[AGENT — already done]**; everything you must do is marked **[OPERATOR]**.

**Evidence boundary (read first):** the server build for this session is the ACTIVE
lifecycle-only skeleton. It registers the five Jade channels but does not service handshake or
request frames, so the expected Jade observation is an unanswered handshake and no
server-provided tooltip data — that is the correct current outcome and does **not** change any
claim. Both compatibility claims stay `lifecycle evidence, no Jade-client verification` until
a recorded passing session proves more. This package changes no claim, no registry entry, and
no production code.

## Pins (recorded; verify, do not re-derive) [AGENT — already done]

| Input | Value |
|---|---|
| Jade client (required) | `Jade-mc26.4-Fabric-26.4.2.jar`, 1,115,076 bytes — https://cdn.modrinth.com/data/nvQzSEkH/versions/kLlEF7fh/Jade-mc26.4-Fabric-26.4.2.jar (Modrinth project `nvQzSEkH`, version `kLlEF7fh`, "[Fabric 26.4.X] 26.4.2") |
| Jade SHA-256 | `2b50fed8891b32b71cda6a062ae6d0b328f650392d2df8986072637f4c43c522` |
| Jade SHA-512 | `c645d9cce35f86179fd3b0822b846d68458fe19bfbda43d54268df3cf0a9d5fc8b990af78f2ce38806b238f450bf443d36d5b82aaa86fce81ac5533b5f8dd772` |
| Jade SHA-1 | `ee5a5e6d6ca905e869075f9d9f654dad4b505675` |
| Fabric loader | **0.20.1** — https://github.com/FabricMC/fabric-loader/releases/tag/0.20.1 (latest stable at packaging time, published 2026-10-19) |
| Fabric installer | https://fabricmc.net/use/installer/ (official) |
| Vanilla client | Minecraft **26.4**, installed with the official Minecraft Launcher |
| Server JAR | `spigot-26.4.jar`, 87,546,722 bytes — https://raw.githubusercontent.com/DarkSpirit006/paper-server-jars/main/Spigot/spigot-26.4.jar — SHA-256 `779450d3e7d4c1412dd3347941df60de5d775856124e4a992fa4aa701edf6028` |
| Skeleton JAR | `JadeBridge-experimental-bukkit-b1-skeleton.jar` — SHA-256 `6bc66a3455c7f6e245a85f84cc3c62c68e18887cd8050e74690ad59c786302fe` — download the artifact `bukkit-b1-skeleton-6bc66a3455c7f6e245a85f84cc3c62c68e18887cd8050e74690ad59c786302fe` from run https://github.com/DarkSpirit006/JadeBridge/actions/runs/50073978364 (or build locally with `./gradlew :bukkit-plugin:jar` and verify the hash before use) |
| Java | JDK **25** (e.g. Temurin 25 from https://adoptium.net/), `java` on `PATH` or set `JAVA_BIN` |
| Repo checkout | this repository at commit `c682065` (or later on the same branch), with `scripts/operator-slice.sh` |
| Lineage caveat | source-pin `e7e78d9f` vs release tag not mechanically resolvable; the hash pin is the authority |

The alternate client `Jade-mc26.4-NeoForge-26.4.2.jar` (Modrinth version `HIAiPuI0`, sha512
`53a2d35388abaaa24af984ac6ce0ffae937790809b605c7f33ebe3e80b6a795816620b509869444c23fc787d6522020142018546ae0ab3c9842d7a2e3d5a40ff`)
is recorded for provenance only and is **not required** for this Fabric session.

---

## Phase 1 — Client setup [OPERATOR]

1. Install the official Minecraft Launcher and log in with your Minecraft account.
2. Install **vanilla 26.4**: Launcher → Installations → New → version **26.4** → Install.
   Do not use any other version, and do not reuse another version's game directory.
3. Download the Fabric installer from https://fabricmc.net/use/installer/ and run it:
   select game version **26.4**, loader version **0.20.1**, and install the profile
   (launcher profile "fabric-loader-0.20.1-26.4").
4. Download the Jade jar from the pinned CDN URL above into a temporary directory and
   **verify its hash before installing**:

   ```bash
   sha256sum Jade-mc26.4-Fabric-26.4.2.jar
   # must print 2b50fed8891b32b71cda6a062ae6d0b328f650392d2df8986072637f4c43c522
   ```

   If the hash does not match exactly, stop: do not install, do not run the session.
5. Copy the verified jar into the Fabric profile's mod directory (create `mods` if absent):
   - Windows: `%appdata%\.minecraft\mods`
   - macOS: `~/Library/Application Support/minecraft/mods`
   - Linux: `~/.minecraft/mods`
6. Launch the `fabric-loader-0.20.1-26.4` profile once, confirm the title screen loads, then
   quit. Record in your report: exact mod filename, SHA-256 result, loader version.

## Phase 2 — Server (one command) [OPERATOR]

1. In a terminal, download and hash-check the two server inputs (paths below are examples —
   use any directory you like):

   ```bash
   curl -LO https://raw.githubusercontent.com/DarkSpirit006/paper-server-jars/main/Spigot/spigot-26.4.jar
   echo '779450d3e7d4c1412dd3347941df60de5d775856124e4a992fa4aa701edf6028  spigot-26.4.jar' | sha256sum -c -
   # plus JadeBridge-experimental-bukkit-b1-skeleton.jar from the CI artifact (hash above);
   # verify: echo '6bc66a34...02fe  JadeBridge-experimental-bukkit-b1-skeleton.jar' | sha256sum -c -
   ```

2. From the repository root, run **one command** (the script re-verifies both SHA-256 values
   before boot, boots the pinned cell, verifies the three activation markers, then holds the
   server up for your client session):

   ```bash
   EULA_ACCEPTED=yes \
   SERVER_JAR=/path/to/spigot-26.4.jar \
   EXPERIMENTAL_PLUGIN_JAR=/path/to/JadeBridge-experimental-bukkit-b1-skeleton.jar \
   ./scripts/operator-slice.sh
   ```

   Requirements: `java` is JDK 25 (the script checks), the terminal is interactive (the
   script waits for your Enter), port 25565 is free, and you accept the Minecraft EULA with
   `EULA_ACCEPTED=yes`. The script fails closed on any hash mismatch or missing activation
   marker — a failure means stop and report, never bypass.

3. Wait for `SERVER READY` in the script output. The server listens on `127.0.0.1:25565`
   with a fresh world. Leave the terminal open.

## Phase 3 — Client session [OPERATOR]

1. Launch the Fabric profile and join `localhost` (offline-mode loopback; your account is
   still required by the launcher).
2. **Handshake observation (expected on this build):** Jade attempts
   `jade:client_handshake`; the lifecycle-only server does not reply with
   `jade:server_handshake`, so Jade shows no server-provided data. Record exactly what you
   see (this is the correct current outcome — do not report it as a defect, and do not
   upgrade it to a pass).
3. **Block request:** place a chest, rename it `Quarry Chest` in an anvil, fill it with
   distinguishable items (include a stack > 99), look at it from normal interaction range.
   Record what Jade displays (expected now: no server-provided contents; client-local UI
   only).
4. **Entity request:**

   ```
   /summon minecraft:cow ~ ~ ~ {Age:-1200}
   /effect give @e[type=minecraft:cow,sort=nearest,limit=1] minecraft:speed 30 0 false
   ```

   Hover the baby cow; record what Jade displays (reference values for the future
   servicing increment: ≈1,200 growth ticks, Speed ≈30 s — see
   `JADE_CLIENT_VALIDATION.md` §Bukkit-kind for the cited per-provider table).
5. **Negative controls** (expected outcomes are tabulated in `JADE_CLIENT_VALIDATION.md`
   §Bukkit-kind): walk out of range; move far enough that the target chunk unloads; disconnect
   and rejoin. After each, record: no new server `SEVERE`/`ERROR` lines, no Jade-triggered
   chunk load, clean rejoin.
6. Screenshots: take one per step (handshake state, chest hover, cow hover, and each
   negative control). Save them with descriptive filenames.
7. When finished, return to the script terminal and press **Enter**. The script stops the
   server cleanly, re-verifies both JAR hashes (they must be unchanged), and collects
   artifacts.

## Phase 4 — Artifacts and report [OPERATOR]

The script writes everything it owns to `$HOME/jadebridge-operator-slice/<timestamp>/`
(override with `OPERATOR_ARTIFACTS=/your/dir`):

| Artifact | Path (inside the run directory) | Produced by |
|---|---|---|
| Server log (incl. the three activation lines) | `server.log` | script |
| Run metadata (both before/after hashes, times, versions) | `run-metadata.txt` | script |
| Hash-after results | inside `run-metadata.txt` | script |
| Report stub with the seven rows pre-filled with paths | `report-stub.md` | script |
| Client log | copy `latest.log` from the profile's `logs/` dir → `client.log` | operator |
| Screenshots | save into `screenshots/` (create it) | operator |
| Filled report | edit `report-stub.md` in place → keep as `report-stub.md` | operator |

Fill the seven rows (verbatim template from `JADE_CLIENT_VALIDATION.md` §Report template):

- Build/tests: pass/fail, CI run, commit.
- Startup/adapter activation: pass/fail and exact server log marker.
- Shutdown: pass/fail and exact adapter/server stop markers.
- Jade handshake: pass/fail/not run; exact Jade client artifact and observed evidence.
- Block request: pass/fail/not run; request observed and response/provider key.
- Entity request: pass/fail/not run; request observed and response/provider key.
- Visible tooltip: pass/fail/not run; exact displayed data and screenshot path.

Never carry a pass from one target, Jade build, platform, or protocol era to another. Keep
the whole run directory together; it is the evidence bundle for the B3 evidence doc.

## Session checklist (status tracked in `BUKKIT_B3_BASELINE.md`)

| # | Item | Status |
|---|---|---|
| 1 | Client sourcing + hash pin recorded | DONE (this package) |
| 2 | Operator machine ready (Java 25, launcher 26.4, Fabric 0.20.1 profile) | NOT_RUN |
| 3 | Jade SHA-256 verified before install | NOT_RUN |
| 4 | Server hash-before + boot + three activation markers | NOT_RUN |
| 5 | Client join + handshake observation recorded | NOT_RUN |
| 6 | Block request (Quarry Chest) recorded | NOT_RUN |
| 7 | Entity request (baby cow + Speed) recorded | NOT_RUN |
| 8 | Negative controls ×3 recorded | NOT_RUN |
| 9 | Hash-after both JARs unchanged | NOT_RUN |
| 10 | Report filled + evidence bundle retained | NOT_RUN |

## Agent steps (already completed — do not repeat) [AGENT]

- Verified the Jade pin locally (SHA-256/SHA-512/SHA-1) against Modrinth-published hashes
  and recorded it verbatim in `BUKKIT_B3_BASELINE.md`.
- Audited and extended `JADE_CLIENT_VALIDATION.md` with the cited bukkit-kind 26.4 section.
- Authored this package and `scripts/operator-slice.sh`; CI green with both artifact hashes
  unchanged (Paper `b002da46…`, Bukkit `6bc66a34…`).
- No claim, registry, selector, or production-code changes in this increment.

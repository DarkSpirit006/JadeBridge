# Automated wire validation — paper-26.4 (single cell)

**Scope: exactly one cell — Paper `paper-26.4-67.jar` on Java 25 with the
universal JAR.** A pass here transfers to no other cell, Jade build, platform,
or protocol era. Every row below carries the label:

> automated protocol validation; visual rendering not verified

This document is filled from the run-book report template in
`docs/JADE_CLIENT_VALIDATION.md` (which stays intact as the manual procedure).
The visible-tooltip row can never be marked passed: no visual rendering is
verified by this automation.

## Run identity

| Item | Value |
|---|---|
| CI run | [50597759155](https://github.com/DarkSpirit006/JadeBridge/actions/runs/50597759155) (workflow `Build`, job `wire-validation (paper-26.4)`) |
| Commit | `cb8769402b06f00c2662295fe0eeb01c88bef086` on `arena/23562536-jadebridge` (PR #7) |
| Universal JAR SHA-256 | `11b9aef15f476d8f1f9a43a2d68d7a5ec3a553b5e493a550132608bce3683baa` |
| Paper server jar | `Paper/paper-26.4-67.jar` SHA-256 `ad51e20a08f65ba808db3a7d22e39c780a6e26c948232262a23ffcd7715e7215` |
| Paperclip Mojang jar | `Mojang/mojang_26.4.jar` SHA-256 `1b7108022d738aa558ae4834cc361f9fc0082f63b9d4962f21b191866e62465d` |
| Jade source commit | `Snownee/Jade` @ `e7e78d9fb2f03c3cef484747451de997d550102c` |
| Jade client artifact | `Jade-mc26.4-Fabric-26.4.2.jar` (Modrinth `kLlEF7fh`) SHA-256 `2b50fed8891b32b71cda6a062ae6d0b328f650392d2df8986072637f4c43c522` |
| Protocol data | `PrismarineJS/minecraft-data` PR #1359 head `a2dc0aedf163d9aa386d9acc1b8d5ff3448113f8` (protocol 778) |
| Jade protocol | `9` (both directions, `Jade.PROTOCOL_VERSION`) |

## Report rows (run-book template)

| # | Row | Status | Evidence (label: automated protocol validation; visual rendering not verified) |
|---|---|---|---|
| 1 | Build/tests | **pass** | Run 50597759155: Gradle build + unit tests green in the same run (`build` job success); universal JAR SHA-256 `11b9aef15f476d8f1f9a43a2d68d7a5ec3a553b5e493a550132608bce3683baa`. |
| 2 | Startup / adapter activation | **pass** | Run 50597759155 server log markers: `Experimental JadeBridge adapter active for Minecraft 26.4 on PAPER` and `Paper 26.4 Jade adapter registered: 13 block and 12 entity providers, Jade protocol 9`. |
| 3 | Shutdown | **pass** | Run 50597759155 server log markers: `Paper 26.4 Jade adapter stopped; channels and listeners unregistered.`, `Experimental JadeBridge adapter shutdown completed.`, `Stopping server` (all asserted by the smoke gate before exit 0). |
| 4 | Jade handshake | **pass** | Run 50597759155 bot assertion `handshake`: server replied on `jade:server_handshake` with protocol `9`, 0 config entries, 36 shearable blocks, 13 block / 12 entity provider UIDs (including `jade:object_name`, `minecraft:mob_growth`, `minecraft:potion_effects`). Server-side marker `Jade handshake with WireBot (protocol 9)`. Response bytes: `00245e5f606162636465666768696a6b8b018c018d018e018f019101920193019401a403a503f004f104ca07d207d307d407d507ee09ef09990ac9030d106a6164653a6f626a6563745f6e616d65176d696e6563726166743a62726577696e675f7374616e64116d696e6563726166743a62656568697665176d696e6563726166743a636f6d6d616e645f626c6f636b156d696e6563726166743a686f707065725f6c6f636b116d696e6563726166743a6a756b65626f78116d696e6563726166743a6c65637465726e126d696e6563726166743a72656473746f6e65116d696e6563726166743a6675726e6163650f6d696e6563726166743a7368656c661e6d696e6563726166743a6d6f625f737061776e65722e636f6f6c646f776e166d696e6563726166743a6974656d5f73746f726167650f6a6164653a6c6f6f745f7461626c650c166d696e6563726166743a616e696d616c5f6f776e6572186d696e6563726166743a706f74696f6e5f65666665637473146d696e6563726166743a6d6f625f67726f777468166d696e6563726166743a6d6f625f6272656564696e671a6d696e6563726166743a76696c6c616765725f726573746f636b1a6d696e6563726166743a6e6578745f656e746974795f64726f70196d696e6563726166743a7a6f6d6269655f76696c6c61676572136d696e6563726166743a7065745f61726d6f720f6d696e6563726166743a7761786564176d696e6563726166743a656e746974795f6865616c7468166d696e6563726166743a6974656d5f73746f726167650f6a6164653a6c6f6f745f7461626c65` |
| 5 | Block request | **pass** | Run 50597759155 bot assertion `block_request`: request on renamed Quarry Chest at (-8, 72, -5); response row `jade:object_name` = 26 bytes containing `Quarry Chest`. Response bytes: `0a0300017afffffffb030001790000004803000178fffffff80700106a6164653a6f626a6563745f6e616d650000001a0800177b2274657874223a22517561727279204368657374227d00` |
| 6 | Entity request | **pass** | Run 50597759155 bot assertions `entity_growth` + `entity_potion` on baby cow entity 30: growth VarInt 1195 ticks (Age:-1200 command); potion list count 1, holder id 0 == pinned `minecraft:speed`, amplifier 0, duration 596 ticks, updateTime/addTime `1797752746862`. Response bytes (single response carrying both rows): `0a0700186d696e6563726166743a706f74696f6e5f6566666563747300000019010000d40400010100000001a29269f36e000001a29269f36e030008456e7469747949640000001e0700146d696e6563726166743a6d6f625f67726f77746800000002ab0900` |
| 7 | Visible tooltip | **NOT VERIFIED** | No client rendering exists in this automation; tooltip observation requires a real Jade client UI. Never passes here. |

Label on every row: **automated protocol validation; visual rendering not
verified**.

## Bot assertion results (1 + 1 + 2 + 3)

| # | Assertion | Result | Detail | Response bytes (hex) |
|---|---|---|---|---|
| 1 | handshake | PASS | protocol 9 accepted; 0 config entries; 36 shearable blocks; 13 block / 12 entity providers | `00245e5f606162636465666768696a6b8b018c018d018e018f019101920193019401a403a503f004f104ca07d207d307d407d507ee09ef09990ac9030d106a6164653a6f626a6563745f6e616d65176d696e6563726166743a62726577696e675f7374616e64116d696e6563726166743a62656568697665176d696e6563726166743a636f6d6d616e645f626c6f636b156d696e6563726166743a686f707065725f6c6f636b116d696e6563726166743a6a756b65626f78116d696e6563726166743a6c65637465726e126d696e6563726166743a72656473746f6e65116d696e6563726166743a6675726e6163650f6d696e6563726166743a7368656c661e6d696e6563726166743a6d6f625f737061776e65722e636f6f6c646f776e166d696e6563726166743a6974656d5f73746f726167650f6a6164653a6c6f6f745f7461626c650c166d696e6563726166743a616e696d616c5f6f776e6572186d696e6563726166743a706f74696f6e5f65666665637473146d696e6563726166743a6d6f625f67726f777468166d696e6563726166743a6d6f625f6272656564696e671a6d696e6563726166743a76696c6c616765725f726573746f636b1a6d696e6563726166743a6e6578745f656e746974795f64726f70196d696e6563726166743a7a6f6d6269655f76696c6c61676572136d696e6563726166743a7065745f61726d6f720f6d696e6563726166743a7761786564176d696e6563726166743a656e746974795f6865616c7468166d696e6563726166743a6974656d5f73746f726167650f6a6164653a6c6f6f745f7461626c65` |
| 2 | block_request | PASS | x/y/z=-8,72,-5; jade:object_name=26 bytes containing "Quarry Chest" | `0a0300017afffffffb030001790000004803000178fffffff80700106a6164653a6f626a6563745f6e616d650000001a0800177b2274657874223a22517561727279204368657374227d00` |
| 3 | entity_growth | PASS | EntityId=30; mob_growth VarInt=1195 ticks (Age:-1200 command) | `0a0700186d696e6563726166743a706f74696f6e5f6566666563747300000019010000d40400010100000001a29269f36e000001a29269f36e030008456e7469747949640000001e0700146d696e6563726166743a6d6f625f67726f77746800000002ab0900` |
| 4 | entity_potion | PASS | count=1; effect id 0 == speed 0; amplifier=0; duration=596 ticks; updateTime=1797752746862; addTime=1797752746862 | `0a0700186d696e6563726166743a706f74696f6e5f6566666563747300000019010000d40400010100000001a29269f36e000001a29269f36e030008456e7469747949640000001e0700146d696e6563726166743a6d6f625f67726f77746800000002ab0900` |
| 5 | negative_out_of_range | PASS | bare x/y/z response for loaded-but-out-of-reach 8,72,-5; no provider rows; session stayed up | `0a0300017afffffffb0300017900000048030001780000000800` |
| 6 | negative_unloaded_chunk | PASS | chest chunk unloaded (execute if loaded = false), request returned bare x/y/z, chunk stayed unloaded after request | `0a0300017afffffffb030001790000004803000178fffffff800` |
| 7 | negative_rejoin | PASS | fresh handshake OK; in-range request returned full row after rejoin (dist 2.1 blocks); no leaked session/rate-limit state | `0a0300017afffffffb030001790000004803000178fffffff80700106a6164653a6f626a6563745f6e616d650000001a0800177b2274657874223a22517561727279204368657374227d00` |

All seven assertions passed in run 50597759155; the same result set is emitted by the
`wire-validation` job as per-assertion annotations on every green run.

## Method (what the bot does)

1. Status ping asserts the server declares protocol **778**, matching the
   pinned 26.4 data before any session is opened.
2. Offline-mode join on 127.0.0.1:25565 (`WireBot`), then
   `jade:client_handshake` (Utf `9`) after `minecraft:register` on
   `jade:server_handshake` + `jade:receive_data`.
3. RCON fixtures: chest renamed `Quarry Chest`, cow summoned with
   `Age:-1200`, `minecraft:speed 30 0 false` on the cow,
   `gamerule doMobSpawning false`.
4. Block request on the chest (`jade:request_block`) byte-asserts the
   `jade:object_name` row; entity request (`jade:request_entity`)
   byte-asserts `minecraft:mob_growth` and `minecraft:potion_effects` rows.
5. Three negative controls fail closed: out-of-range (bare x/y/z tag),
   unloaded chunk (teleport away, wait for `execute if loaded` to fail,
   bare tag, chunk still unloaded), and disconnect → clean rejoin with a
   fresh handshake and a full in-range response.

The bot runs inside `scripts/smoke-experimental-paper.sh` under
`WIRE_VALIDATION=1` between the adapter-active greps and shutdown; the smoke
exit code gates CI. Transport compression is disabled in wire mode
(`network-compression-threshold=-1`) because it is framing, not part of the
Jade wire contract under validation.

## What this does not prove

- No visual rendering, tooltip, or screenshot was verified (row 7).
- No pass transfers to Purpur/Folia cells, other Minecraft versions, other
  Jade versions, or any other Paper build.

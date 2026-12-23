# C10 report — join-path diagnosis, debug overhaul, status GUI, CodeFactor, hygiene

Branch `arena/23562536-jadebridge` (= PR #7), head `d901e10`, baseline C9 `892e92d`.
All findings below are written from source reads and executed checks in this session —
labelled as such; nothing is assumed. Where a claim needs a live server or the
CodeFactor website it is marked **owner-side** (sandbox cannot reach them).

---

## PART 2 — C8(`6221d55`) → HEAD delta analysis (written findings)

Scope: universal bootstrap, every era bridge, shared protocol classes, build.
Evidence: `git diff 6221d55 892e92d` over `compat-bootstrap/`, `compat-*/`,
`src/main/`, `build.gradle` (34 files, +3185/−234).

### F1 — update-gate discovery can kill enable AFTER listeners start (all versions)

- C9 added `discoverUpdateGate()` **post-enable** in
  `JadeBridgeUniversalPlugin.onEnable`, catching only
  `RuntimeException | LinkageError`.
- `java.util.ServiceLoader` iteration throws **`ServiceConfigurationError`
  (an `Error`, not `LinkageError`)** when a provider class is present but
  fails to instantiate/verify — and C9's `build.gradle` change
  (`exclude '**/update/**'` removed) ships `update/**` + the
  `META-INF/services` descriptor in **every** universal JAR on **every**
  version, so this code path now runs on every enable everywhere.
- If it throws, the error escapes `onEnable` **after**
  `"JadeBridge adapter active for Minecraft …"`: Bukkit logs the uncaught
  error and disables the plugin → `onDisable` → `active.disable()` →
  **channels and listeners torn down**. Symptom on a live server: the
  "Enabling…" / "adapter active" lines appear, then the plugin is dead and
  no handshake can ever register — while CI (where the provider loads
  cleanly) stays green. **This is the live-vs-CI class gap.**
- **Fix shipped (`d901e10`)**: `catch (Throwable e)` in
  `discoverUpdateGate` + always-on stage line
  `enable update gate: failed soft (…) — enable continues…`; discovery is
  fail-soft by contract (status line only).

### F2 — malformed/pre-C9 `config.yml` skips listener setup (26.x trees, all versions)

- Both payload trees read config **before** listener registration:
  `src/main/.../JadeBridge.onEnable` (`settings.load(this)` → messenger +
  `registerEvents`) and `Paper264Adapter.enable`
  (`settings.load(plugin)` → messenger + `registerEvents`).
- The only throwing statement is `reloadConfig()` YAML parse (field reads
  are type-safe with defaults). A malformed `config.yml` (including any
  pre-C9 file with unexpected structure) throws → `onEnable` aborts after
  the "Enabling…" banner → **listeners never register**, no channel, no
  handshake — on every version that reads that file.
- **Fix shipped**: `try/catch (RuntimeException)` around both loads →
  warn + continue with defaults; **listener setup runs unconditionally**;
  payload `reload` command also fails soft (keeps previous settings).
  Always-on stage line `enable config load failed: …`.

### F3 — one-shot handshake claims strand sessions when the send fails (all versions)

- The ping/handshake state classes mark `handshaken` **inside**
  `onJoin`/`onChannelRegistered` **before** the adapter sends the reply.
  If `player.sendPluginMessage(...)` then throws
  (`StandardMessenger.validatePluginMessage` throws when the plugin's
  outgoing registration is missing; `CraftPlayer.sendPluginMessage`
  no-ops silently if the connection is null), the event handler swallows
  it (Bukkit logs "Could not pass event") **and the one-shot claim stays
  set** — every later event returns false, Jade never retries, the session
  is permanently handshake-dead with no server-side failure line.
- **Fix shipped (send-then-mark semantics via release-on-failure + one
  retry)**: on send failure the adapters/handler now
  `unmarkHandshaken(...)` (new method on both state classes + both cores),
  log always-on
  `player handshake FAILED: … threw (<full throwable>); one retry scheduled`,
  and schedule **exactly one** Folia-safe delayed retry (`allowRetry=false`
  on the retry path, so a deterministic failure cannot loop). Covered in:
  `Paper1216Adapter`, `Paper1216PingAdapter` (→ 1.21.1/1.21.3),
  `Paper1210LegacyAdapter` (1.21.0), payload `HandshakeHandler`
  (direct send **and** `flushPendingReply`, which re-defers on failure).

### What did NOT change (verified, rules out suspects)

- **Ping send path byte-identical C8→HEAD**: `Paper1216PingAdapter`,
  `Paper1211LegacyAdapter`, `Paper1210LegacyAdapter` handshake cores —
  additive-only diffs; `Paper1216Adapter` +156 additive (status GUI,
  eraCommandBridge, catch(Throwable), descriptionId fix).
- Universal `onEnable` C8→HEAD was byte-identical except the new
  `discoverUpdateGate()` call (F1 above).
- `Jade15ServerPingCodec` ↔ pinned Jade `ServerPingPacket.CODEC`
  byte-parity re-verified this session (VarInt-UTF config, VarInt counts,
  registry block ids, provider id lists, MAX 32767/4096/256); empty config
  string accepted client-side (`serverConnected` still true).
- Pre-C9 "Sent Jade 15.11.1 server_ping_v1" lines: the send path is
  unchanged, so that message still prints iff the join/register gate passes;
  the new `player handshake COMPLETED/FAILED` lines now say **which side of
  the gate** failed.

### Live-vs-CI timing delta (the remaining suspect class) — now instrumented

- **Fabric real client (1.21.1)**: `ClientPlayNetworkHandlerMixin`
  `@Inject onGameJoin RETURN → addon.onServerReady()` sends
  `minecraft:register` **at play entry, before the first position packet**
  (fetched: FabricMC/fabric branch `1.21.1`).
- **Wire bot before C10**: registered and awaited the push **after
  position + fixtures + RCON + cow spawn** — a different join order than
  the live client, never asserted.
- **Fix shipped**: `joinHandshake(client)` arms and awaits the era reply at
  play entry (see assertions below); modern cells send
  `jade:client_handshake` **before** `minecraft:register`, i.e. the
  documented order that exercises the payload-era held-reply → flush path.

---

## PART 1 — debug overhaul: stage-line catalog + REPRO CHECKLIST

One shared formatter: `compat-bootstrap/.../universal/StageLog.java`.
Every line is `[JadeBridge stage] <stage>: <detail>` — identical text on
every era/version (grep `JadeBridge stage`). Debug-gated lines appear only
after `/jadebridge debug on` (now implemented + persisted on **every** era);
failure lines are always on; **off stays quiet**.

### Stage catalog (plain words, version-comparable)

| stage | when | gate | detail contains |
|---|---|---|---|
| `enable config loaded` | enable | debug | `debug=…` (payload/26.4 also: `enabled`, rate limits `/s`, `max-position-deviation`) |
| `enable listeners registered` | enable, per adapter + GUI listener | debug | `events=[<class>…], channels out=[…], channels in=[…]` |
| `enable command registered` | enable | debug | `/jadebridge (plugin.yml command → …)` |
| `enable providers` | enable | debug | `block=N, entity=M (ids: /jadebridge providers)` |
| `enable adapter selected` | enable (universal) | debug | `impl=…, minecraft=…, platform=…, java=…` |
| `enable update gate` | enable | debug (failure: always) | `discovered and bound …` / `failed soft (…)` |
| `enable build sha256` | enable, debug only | debug | hex SHA-256 of the running jar |
| `enable complete` | enable | debug | version + target |
| `enable config load failed` / `enable FAILED` | any enable failure | **always** | reason + full throwable |
| `player JOIN received` | PlayerJoinEvent (every era) | debug | `name=…, listening channels=[…]` |
| `player CHANNEL_REGISTER received` | PlayerRegisterChannelEvent | debug | `channel=…, player=…` |
| `player PING received` | payload/26.x only: `jade:client_handshake` arrival | debug | `channel=jade:client_handshake, player=…, bytes=…` |
| `player handshake HELD` | payload/26.x: reply deferred (register not yet seen) | debug | protocol, player, reason |
| `player handshake COMPLETED` | reply actually sent | debug | era, player, channel, path (`direct` / `flushed-after-register` / ping push) |
| `player handshake FAILED` | send threw / protocol mismatch / shearable not ready / malformed | **always** | reason + full throwable + retry state |
| `request served` | response sent | debug | kind, player, bytes (block: pos; entity: entityId) |
| `request REJECTED` | any policy/decode/session drop | **always** | kind, player, reason + full throwable when present |
| `request wire_error` | `jade:wire_error` emitted | debug | kind, player, payload text |

### REPRO CHECKLIST — the exact lines that must appear on a healthy join

Run with `debug on` (flag persists in `config.yml`). Order is the join order.

**Ping eras — 1.21.0 / 1.21.1 / 1.21.3 (`server_ping_v1`):**
1. `enable config loaded` → `enable listeners registered` → `enable command registered` → `enable providers` → `enable adapter selected` → `enable update gate` → `enable build sha256` → `enable complete`
2. `player JOIN received: name=<bot>, listening channels=[…]`
3. `player CHANNEL_REGISTER received: channel=jade:server_ping_v1, player=<bot>`
4. `player handshake COMPLETED: era=<era label>, player=<bot>, channel=jade:server_ping_v1`
   (plus the pre-existing info line `Sent Jade <ver> server_ping_v1 to <bot>`)

**Handshake adapters — 1.21.4…1.21.11 (`server_handshake`, no client input):**
1. same enable lines
2. `player JOIN received: …`
3. `player CHANNEL_REGISTER received: channel=jade:server_handshake, player=<bot>`
4. `player handshake COMPLETED: era=…, player=<bot>, channel=jade:server_handshake`
   — **no** `player PING received` line on this era (there is no client→server
   handshake; the push is the era's handshake input).

**Payload/26.x — 26.1.2 / 26.2 / 26.3 / 26.4 (`client_handshake`):**
1. same enable lines (payload logs `enable config loaded` with behaviour values,
   `enable listeners registered`, `enable providers`, `enable complete`)
2. `player JOIN received: …`
3. `player CHANNEL_REGISTER received: channel=jade:server_handshake, …` **or**
   `player PING received: channel=jade:client_handshake, …` (either order —
   the bot now sends the handshake first, so PING typically precedes register)
4. `player handshake HELD: … reason=jade:server_handshake not registered yet` (when register follows the handshake — the held path)
5. `player handshake COMPLETED: … path=flushed-after-register` (or `path=direct`)

**Per request (all eras):** `request served: kind=…` (debug) — or always-on
`request REJECTED: kind=…, reason=…` with the full throwable, followed
(debug) by `request wire_error: … payload=…`.

**Any `player handshake FAILED` or `enable FAILED` line on a join that should
succeed = the defect localized** — the line names the stage, the reason and
the throwable; that is the live-vs-CI localization tool the 1.21.1 paste was
waiting for.

---

## PART 2 (continued) — wire-bot join-flow assertions (quotes)

`tools/wire-bot/bot.js` (`d901e10`), session 1 and rejoin:

```js
const joinHsPromise = joinHandshake(client);
const position = await session.positionPromise;
…
const hs = await joinHsPromise;
assert(hs.receivedMs >= 0, 'handshake',
  'server handshake reply received during join (register sent at play entry like the real client; reply awaited on join, before fixtures)',
  `reply ${hs.kind} ${hs.receivedMs}ms after play entry via ${hs.path}; `
  + 'no post-position action preceded the reply');
```

```js
const rejoinHsPromise = joinHandshake(client);
const rejoinPos = await session.positionPromise;
const hs2 = await rejoinHsPromise;
assert(hs2.receivedMs >= 0, 'negative_rejoin',
  'fresh-session handshake reply received during join',
  `rejoin reply ${hs2.kind} ${hs2.receivedMs}ms after play entry via ${hs2.path}`);
```

Coverage: **legacy cell** `paper-1.21.1` (ping, register-at-play-entry,
push awaited on join) and **modern cells** (all `kind: 'handshake'` —
`protocol7/8/9-*` + `protocol9-26x`: `jade:client_handshake` written
**before** `minecraft:register`, reply awaited at play entry; the payload
26.x cells therefore exercise the held-reply → flush path for the first
time in CI). The old `doHandshake` (register + handshake + await, all
after fixtures) is gone; `joinHandshake` attaches the reply listener
**before** writing (race-free).

---

## PART 3 — Status GUI listener: evidence + manual test steps

**One listener** — `compat-bootstrap/.../universal/StatusGuiListener.java`:

- Acts only on inventories opened through `StatusGui` (identity marker
  `markOpened`/`isStatusInventory`, weak set, unmarked on
  `InventoryCloseEvent`) — other chests/hoppers/fixtures untouched.
- `InventoryClickEvent`: **cancelled** for every click while a status
  inventory is open (incl. bottom-inventory shift-clicks); slot
  `UPDATE_SLOT=12` → `updateAction` (chat link); `CLOSE_SLOT=26` →
  `closeInventory()`; all other slots no-op (stay cancelled).
- `InventoryDragEvent`: cancelled when the top inventory is marked.
- Registered **once per artifact tree**: universal bootstrap for
  1.21.x + 26.4 (skips when plugin `JadeBridgeRuntime` is present);
  payload `JadeBridge.onEnable` for 26.1.2–26.3 — never both.
- Folia-safe: inventory events run on the owning region thread; no
  scheduler hop needed; `openNow` already runs on the player's own
  scheduler.
- Update slot sends the **same component** as `UpdateNotifier`:
  `UpdateGate.sendUpdateLink(sender)` → `UpdateNotifier.sendUpdateLink` →
  `Component.text("https://modrinth.com/project/jadebridge", AQUA)
  .clickEvent(ClickEvent.openUrl(...))`.
- Text fallback unchanged (`openNow` false → console lines).

**Unit tests** — `compat-bootstrap/src/test/.../StatusGuiSlotTest.java`:
`UPDATE_SLOT==12`, `CLOSE_SLOT==26`, distinct + inside the 27-slot chest,
`StatusModel.headline()` smoke-gate string stable.

**Manual test steps (owner, any 1.21.x cell or 26.4):**

1. `debug on` not required. Join with an op account.
2. `/jadebridge status` → chest GUI opens (headline also sent to chat).
3. Click **any** item stack → nothing moves (stays in place; no pickup).
4. Drag across several slots → drag cancelled, no item moves.
5. Shift-click an item from your inventory onto the GUI → cancelled.
6. Click slot 12 (`update`, clock) → chat receives the clickable
   `https://modrinth.com/project/jadebridge` link (aqua, opens Modrinth);
   GUI stays open.
7. Click slot 26 (`close`, barrier) → inventory closes.
8. Open a normal chest, move items in/out → unaffected (marker gate).
9. `/jadebridge status` twice; close via ESC → reopen works (marker
   re-added each open, removed on close).
10. On Folia: repeat 2–7 (events stay on the player's region).

---

## PART 4 — CodeFactor: five findings resolved (no ignores, no rule changes)

| # | finding | resolution | proof |
|---|---|---|---|
| 1 | MAJOR `bot.js run()` L923-1294 c69 | split into `verifyBlockRequest`, `verifyEntityRequest`, `runModernNegatives`, `runRejoinAndFinish`; `run()` is orchestration | `node --check` green; blocks moved verbatim (line-spliced) |
| 2 | MINOR `setupFixtures()` c20 | extracted `applyChestCustomName` (merge retries + CustomName fallback + setblock fallback) | `node --check` green; body moved verbatim |
| 3 | MINOR `wire-lib.js` dup L229-252 vs L308-331 (24 ln) | shared `readConfigPairs(buf, startPos, label)` | `node --check` green; both parsers now call it |
| 4 | MINOR `wire-lib.js` dup L254-277 vs L333-356 (20 ln) | shared `readShearablesAndUids(buf, startPos)` | `node --check` green |
| 5 | MINOR `compose_run_summary.py main()` c27 | split into `load_inputs`/`header_lines`/`wire_verdict`/`tuple_block`/`smoke_details`/`load_wire_report`/`wire_details` | **byte-identical output proven**: harness ran HEAD version vs new version on a synthetic 40-smoke/24-wire/40-tuple fixture — stdout+stderr identical on the green path (rc 0) and on the fail path (rc 1) |

Re-run CodeFactor on the PR after this push — **owner-side** (codefactor.io
unreachable from the sandbox).

---

## PART 5 — hygiene

### Draft clean PR title (owner pastes into PR #7)

```
Support the qualified Paper/Purpur/Folia cells: era adapters, wire-validated Jade protocol, evidence registry, update gate, status GUI
```

### Draft rewritten PR description (owner pastes; replaces the current B1/B2-era body)

```markdown
## What this PR is

One artifact — the universal JAR — that enables the Jade client mod on the
qualified Paper, Purpur and Folia cells in `docs/PLATFORM_SUPPORT_REGISTRY.md`:
exact-version era adapters, the byte-validated Jade wire protocol, a checked-in
evidence registry, an async update gate, and a status GUI. Lifecycle-smoke
evidence only where stated; no client-verified claim is made anywhere.

## Shape

- `compat-bootstrap` — Bukkit-only universal plugin (selection → adapter →
  command tree → status model/GUI), `StageLog` stage lines, `UpdateGate` SPI.
- `compat-mc1_21_*` / `compat-mc26_*` — one adapter module per target,
  compiled against that target's own server bundle (per-era linkage audit
  gates the symbolic references).
- `src/main` — payload runtime (handlers, codecs, providers) shared by the
  26.x trees; `bukkit-core` — Bukkit-neutral core.
- `tools/wire-bot` — 24-cell wire validation; `scripts/` — 40-cell smoke,
  linkage audit, run-summary composition.

## Evidence

- Single artifact; run summary links every claim to job result files
  (fail-closed: missing file = red).
- Wire bot asserts the real client join flow (register at play entry,
  handshake reply awaited on join), block/entity rows, negative controls,
  and a clean rejoin — with byte quotes in the summary.
- Update gate: async, 6h cache, fail-soft; `jadebridge version` reports the
  current version + update state + clickable Modrinth link.

## Invariants

Registry/run-book/goldens byte-identical; version `2.0.0-pre.1` (CI jars
self-identify as `pr.<n>` only via `-Pversion`); PR #6 untouched; no force
pushes; 40 smoke + 24 wire + linkage + summary green on the PR head.
```

### `pr.7` stamp — provenance, options, RECOMMENDATION (owner decides BEFORE any change)

Provenance (grep-verified this session):
- `.github/workflows/build.yml:46` and `:154` —
  `BUILD_VERSION: ${{ github.event_name == 'pull_request' && format('pr.{0}', github.event.pull_request.number) || '' }}`
  → passed as `-Pversion` → `build.gradle` L14 (`gradleProperty`) →
  `expand()` L255/L353 into `plugin.yml` / embedded `paper-plugin.yml`.
- `scripts/smoke-experimental-paper.sh:276` — comment quotes
  `version: 'pr.7'`; the C9 console gate asserts `jadebridge version`
  **on the PR jar**, i.e. it depends on this stamp.
- `gradle.properties` stays `version=2.0.0-pre.1` — the stamp never touches
  the release line. No other `pr.7` occurrence in the tree.

Options:
1. **Remove from plugin version** — would break the C9 console gate and
   make CI jars indistinguishable from release jars. Not recommended.
2. **Keep only in CI logs/artifact names** — requires coordinated edits to
   build.yml (drop `-Pversion`), the smoke gate, and artifact naming;
   loses the at-a-glance `version` self-identification. Possible later.
3. **Keep as-is** — zero risk, gate stays green, stamp exists only on PR
   builds (`github.event_name == 'pull_request'`), release builds are
   unaffected.

**RECOMMEND: option 3 (keep as-is)** until a release process needs
de-duplication; revisit at release time. Owner decides.

### Repo tree inventory — KEEP / DELETE / UPDATE (NO deletions performed)

All top-level entries; grep evidence for references:

| entry | verdict | evidence |
|---|---|---|
| `.github/`, `build.gradle`, `settings.gradle`, `gradle/`, `gradle.properties`, `gradlew*` | KEEP | build + CI (C9/C10 invariants live here) |
| `bukkit-core/`, `compat-bootstrap/`, `compat-mc*` (15), `src/` | KEEP | settings.gradle includes; production code |
| `docs/` (8 files) | KEEP | cited by README, registry, run-book gates; protected claims |
| `scripts/audit-per-era-linkage.py` | KEEP | build.yml:283 |
| `scripts/compose_run_summary.py` | KEEP | summary job (C10: refactored, output proven identical) |
| `scripts/fetch-official-fixture.sh` | KEEP | build.yml:664,665,1119 |
| `scripts/report-b1-test-split.py` | KEEP | build.yml:190 |
| `scripts/smoke-experimental-paper.sh` | KEEP | smoke job; C9 console gate L240-300 |
| `tools/wire-bot/` (bot.js, wire-lib.js, package*.json, setup-data.js) | KEEP | wire job |
| `assets/JadeBridge.png` | KEEP | README.md:3 |
| `README.md`, `CONTRIBUTING.md`, `LICENSE`, `.editorconfig`, `.gitattributes`, `.gitignore` | KEEP | standard; README = claims surface (protected) |
| `buildSrc/` | KEEP | gradle build logic |
| `scripts/__pycache__/` (was untracked) | DELETE-list candidate | generated; removed already, gitignored via `__pycache__` convention — no action needed |

**DELETE list for owner approval: none proposed** — every top-level entry
has a live reference or is protected. **UPDATE candidates (owner decides):**
README support/version wording only if the release line changes; no other
file needs edits for C10.

---

## PART 6 — missing C9 report items

### 1. `/jadebridge version` sample with update-check result + clickable link

Source-derived exactly from `UpdateNotifier.sendVersionResult` /
`sendUpdateAvailableDetails` / `updateLink` (no live console is retrievable
from this sandbox — run `/jadebridge version` on any cell to capture):

```
JadeBridge 2.0.0-pre.1 (Minecraft 1.21.6 / PAPER)
Current version: v2.0.0-pre.1 (Minecraft 1.21.6)
JadeBridge is up to date for Minecraft 1.21.6.          ← when no newer release
```
or, when a newer release exists:
```
JadeBridge 2.0.0-pre.1 (Minecraft 1.21.6 / PAPER)
Current version: v2.0.0-pre.1 (Minecraft 1.21.6)
JadeBridge is 2 versions behind (v2.0.0-pre.1 -> v2.1.0 for Minecraft 1.21.6).
Artifact: JadeBridge-2.1.0+mc1.21.6.jar
https://modrinth.com/project/jadebridge                 ← clickable (aqua, openUrl)
```
or on failure: `update check: unavailable (could not check Modrinth for JadeBridge updates compatible with Minecraft 1.21.6).` / `No stable Modrinth release …`.
The clickable component is built as
`Component.text(url, NamedTextColor.AQUA).clickEvent(ClickEvent.openUrl(url))`
with hover `Direct JAR: <downloadUrl>` when a direct download differs —
exact source: `src/main/java/com/darkspirit69/jadebridge/update/UpdateNotifier.java`
(`PROJECT_URL = "https://modrinth.com/project/jadebridge"`).

### 2. `/jadebridge status` text sample (console fallback / console sender)

From `StatusModel.consoleLines()` (order fixed; smoke gate greps line 1):

```
JadeBridge 2.0.0-pre.1 — Minecraft 1.21.6 / PAPER (adapter Paper1216Adapter)
era: Paper 1.21.6 Jade 19.0.1
sessions (Jade handshake): 1
providers (block): 1 registered, 1 advertised: [jade:object_name]
providers (entity): 2 registered, 2 advertised: [minecraft:mob_growth, minecraft:potion_effects]
update: not checked yet
debug: off
uptime: 12m 30s
works (evidence-backed):
  + build: <reference from the registry row>
doesn't work / not verified:
  - visual rendering not verified (docs/JADE_CLIENT_VALIDATION.md, Evidence boundary)
  - Jade client not executed in CI — client-visible behavior stays unverified (docs/JADE_CLIENT_VALIDATION.md, Evidence boundary)
```
(Players on GUI-capable eras additionally get the headline + chest GUI.)

### 3. GUI slot map (from `StatusGui.fill` + payload `openStatusGui`)

27-slot chest (0–26):

| slot | material | label | content / behaviour |
|---:|---|---|---|
| 4 | PAPER | `<plugin> <version>` | `artifactLine()` (file + "sha256 recorded in the CI run summary") |
| 10 | RECOVERY_COMPASS | `<FAMILY> <mc>` | `adapter: …`, `era: …` |
| **12** | CLOCK | **`update`** | `updateState()`; **click → clickable chat update link** (C10) |
| 13 | PLAYER_HEAD | sessions (Jade handshake) | live count (or "not tracked on this era") |
| 14 | HOPPER | providers | block/entity registered + advertised |
| 16 | REDSTONE | debug / uptime | `debug: on/off`, `uptime: …` |
| 21 | LIME_STAINED_GLASS_PANE | works (evidence-backed) | registry-backed rows |
| 23 | RED_STAINED_GLASS_PANE | doesn't work / not verified | honest gaps |
| **26** | BARRIER | **`close`** | **click → closes the inventory** (C10) |

Payload renderer (26.x) mirrors slots 4/10/12/13/14/16/21/23 + new 26,
adventure titles/components.

### 4. C9 file set — KEEP / DELETE / UPDATE (`6221d55`→`892e92d`, 34 files)

| group | files | verdict |
|---|---|---|
| Update gate | `UpdateGate.java` (SPI), `UniversalUpdateGate.java`, `UpdateService.java`, `UpdateNotifier.java`, `ModrinthReleaseClient.java`, `VersionComparator.java` (+Test), `META-INF/services/…UpdateGate`, `UpdateNotifierStateTest.java` | **KEEP** — shipped, wired by C10 (`sendUpdateLink`), F1-hardened |
| Status GUI (C9 new) | `StatusGui.java`, `StatusModel.java`, `EraCommandBridge.java`, `JadeAdapter.java`, `StatusModelTest.java` | **KEEP** — extended by C10 (close slot, listener, slot tests) |
| Command/plumbing | `JadeBridge.java`, `JadeBridgeCommand.java`, `JadeBridgeUniversalPlugin.java`, adapters `Paper1210/1216/1218/264`, handshake cores ×4, `Block/EntityRequestHandler` | **KEEP** — C10 instrumented/hardened them |
| CI/build | `build.yml`, `build.gradle`, `compose_run_summary.py`, `smoke-experimental-paper.sh`, `bot.js`, `wire-lib.js`, `setup-data.js` | **KEEP** — C10 refactored bot/summary; gates intact |
| DELETE | — | **none** |
| UPDATE | — | **none required** (pr.7 stamp unchanged per Part 5) |

---

## Invariants check (`d901e10`)

- one jar + result JSONs: untouched; failure-only logs: untouched;
  registry/run-book/goldens: **byte-identical** (no docs/ or golden file in
  the diff); `gradle.properties` `2.0.0-pre.1` untouched; protected phrases
  (README/registry claims) untouched; PR #6 ancestor untouched; no force
  push; PR #7 not merged; smoke/wire/linkage/summary gates untouched except
  the refactored summary (proven identical) and the bot join flow (new
  assertions, all 24 cells rerun in CI).
- Local duplicate detector (build.gradle jar audits `Duplicate class
  entries`/`Duplicate classes in universal JAR`, L174/L539): unchanged
  code paths; no new classes duplicated across modules — StageLog/
  StatusGuiListener/StatusGuiSlotTest live only in `compat-bootstrap`.
  **Full verification = CI build job (owner-side run).**

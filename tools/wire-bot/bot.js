#!/usr/bin/env node
'use strict';

// Automated offline-mode protocol bot for the wire-validation cells:
// joins the booted server, speaks the jade:* plugin channels, and byte-asserts
// the run-book sequence (handshake, block, entity rows, negative controls).
// Era-parameterised: paper-26.4 speaks the Jade 19/protocol-9 envelope on
// minecraft-data's pinned 26.4 overlay; paper-1.21.1 speaks the Jade 15.11.1
// ping-era wire (jade:server_ping_v1 push + Jade15 codecs). Assertions the
// run-book does not define for an era are skipped with a stated reason.
// Automated protocol validation; visual rendering not verified.

const fs = require('fs');
const path = require('path');

const ERAS = {
  'paper-26.4': {
    cell: 'paper-26.4',
    mc: '26.4',
    protocol: 778,
    modern: true,
    jadeProtocol: '9',
    armTickEnd: true,
    armPlayerLoaded: true,
  },
  'paper-1.21.1': {
    cell: 'paper-1.21.1',
    mc: '1.21.1',
    protocol: 767,
    modern: false,
    jadeProtocol: null,
    armTickEnd: false,
    armPlayerLoaded: false,
  },
};
const CELL = process.env.WIRE_CELL || 'paper-26.4';
const ERA = ERAS[CELL];
if (!ERA) {
  process.stderr.write(`[wire-bot] unknown WIRE_CELL ${CELL}\n`);
  process.exit(2);
}

if (ERA.modern) {
  const { install264 } = require('./setup-data');
  install264();
}

const mc = require('minecraft-protocol');
const lib = require('./wire-lib');

const HOST = process.env.WIRE_HOST || '127.0.0.1';
const PORT = Number(process.env.WIRE_PORT || 25565);
const RCON_PORT = Number(process.env.WIRE_RCON_PORT || 25575);
const RCON_PASSWORD = process.env.WIRE_RCON_PASSWORD || 'wirebot';
const USERNAME = process.env.WIRE_USERNAME || 'WireBot';
const DATA_PROTOCOL = ERA.protocol; // pinned data protocol for this era's cell
const JADE_PROTOCOL = process.env.WIRE_JADE_PROTOCOL || ERA.jadeProtocol || '';
const OUT_DIR = process.env.SMOKE_OUTPUT_DIR || process.cwd();
const WATCHDOG_MS = Number(process.env.WIRE_WATCHDOG_MS || 420000);

const PROVENANCE = {
  ci_run_id: process.env.WIRE_CI_RUN_ID || '',
  universal_jar_sha256: process.env.WIRE_UNIVERSAL_JAR_SHA256 || '',
  client_artifact_sha256: process.env.WIRE_CLIENT_JAR_SHA256 || '',
  client_artifact_name: process.env.WIRE_CLIENT_ARTIFACT_NAME || '',
  jade_source_sha256: process.env.WIRE_JADE_SOURCE_SHA || '',
  minecraft_data_sha256: process.env.WIRE_MINECRAFT_DATA_SHA || '',
  paper_server_jar_sha256: process.env.WIRE_SERVER_JAR_SHA256 || '',
};

const assertions = [];
const log = (msg) => process.stdout.write(`[wire-bot] ${msg}\n`);

function record(id, label, status, detail, bytes) {
  assertions.push({
    id,
    label,
    status,
    detail,
    bytes_hex: bytes ? Buffer.from(bytes).toString('hex') : null,
  });
  log(`${status.toUpperCase()} ${id}: ${detail}`);
}

function fail(id, label, detail, bytes) {
  record(id, label, 'fail', detail, bytes);
  throw new Error(`${id}: ${detail}`);
}

function assert(condition, id, label, detail, bytes) {
  if (!condition) fail(id, label, detail, bytes);
}

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function hex(buf) {
  return Buffer.from(buf).toString('hex');
}

// --- pinned registries ----------------------------------------------------
// minecraft-data 3.120.0 does not expose .registries through its node
// loader, so the protocol ids are read from the era's registries.json when
// the data set ships one (the pinned 26.4 overlay does).

function loadPinnedRegistries() {
  const regPath = path.join(
    __dirname,
    `node_modules/minecraft-data/minecraft-data/data/pc/${ERA.mc}/registries.json`,
  );
  return JSON.parse(fs.readFileSync(regPath, 'utf8'));
}

function hasPinnedRegistries() {
  return fs.existsSync(path.join(
    __dirname,
    `node_modules/minecraft-data/minecraft-data/data/pc/${ERA.mc}/registries.json`,
  ));
}

function registryId(registries, registryKey, entryKey) {
  const registry = registries[registryKey];
  if (!registry) throw new Error(`registry ${registryKey} missing from pinned data`);
  const entry = registry.entries && registry.entries[entryKey];
  if (!entry || typeof entry.protocol_id !== 'number') {
    throw new Error(`registry entry ${registryKey}/${entryKey} missing protocol_id`);
  }
  return entry.protocol_id;
}

// --- client session -------------------------------------------------------

function connect(username) {
  return new Promise((resolve, reject) => {
    const client = mc.createClient({
      host: HOST,
      port: PORT,
      username,
      version: ERA.mc,
      auth: 'offline',
      keepAlive: true,
      closeTimeout: 60000,
      hideErrors: false,
    });
    const timer = setTimeout(() => {
      reject(new Error('login timed out after 25s (configuration phase stalled)'));
      client.end();
    }, 25000);
    const onError = (err) => {
      clearTimeout(timer);
      reject(err);
    };
    client.once('error', onError);
    client.once('disconnect', (reason) => {
      clearTimeout(timer);
      reject(new Error(`disconnect during login: ${JSON.stringify(reason)}`));
    });
    client.once('login', (packet) => {
      clearTimeout(timer);
      client.removeListener('error', onError);
      armPlayHandlers(client);
      // Register the position wait synchronously: the server bursts the whole
      // spawn sequence (difficulty, abilities, position, chunks, …) through
      // the socket in one synchronous parse loop, so a wait registered from a
      // promise continuation would miss a position packet that is already in
      // flight.
      const positionPromise = waitForPosition(client, 20000);
      resolve({ client, loginPacket: packet, positionPromise });
    });
  });
}

// Client-side play-state duties mirrored from the vanilla client
// (ClientPacketListener / Minecraft.tick): respond to chunk batches, confirm
// teleports, and — on 26.4 only — send the per-tick boundary packet and
// announce player-loaded once the level is up. nmp implements none of these
// for 26.4; tick_end and player_loaded do not exist in the 1.21.1 protocol
// tables, so a 1.21.1 cell must never write them.
function armPlayHandlers(client) {
  let rxCount = 0;
  let playerLoadedSent = false;
  client.on('error', (err) => log(`client error: ${err.message}`));
  client.on('packet', (data, meta) => {
    if (rxCount < 80) {
      log(`rx ${meta.name}`);
      rxCount += 1;
    }
  });
  let tickTimer = null;
  if (ERA.armTickEnd) {
    tickTimer = setInterval(() => {
      if (client.ended) {
        clearInterval(tickTimer);
        return;
      }
      try {
        client.write('tick_end', {});
      } catch (err) {
        clearInterval(tickTimer);
        log(`tick_end write failed: ${err.message}`);
      }
    }, 50);
  }
  client.on('chunk_batch_finished', () => {
    try {
      client.write('chunk_batch_received', { chunksPerTick: 20 });
    } catch (err) {
      log(`chunk_batch_received write failed: ${err.message}`);
    }
    if (ERA.armPlayerLoaded && !playerLoadedSent) {
      playerLoadedSent = true;
      try {
        client.write('player_loaded', {});
      } catch (err) {
        log(`player_loaded write failed: ${err.message}`);
      }
    }
  });
  client.on('position', (packet) => {
    try {
      client.write('teleport_confirm', {
        teleportId: packet.teleportId,
        x: packet.x,
        y: packet.y,
        z: packet.z,
        yRot: packet.yaw,
        xRot: packet.pitch,
      });
    } catch (err) {
      log(`teleport_confirm write failed: ${err.message}`);
    }
  });
  client.on('end', () => {
    if (tickTimer) clearInterval(tickTimer);
  });
}

function waitForPosition(client, timeoutMs) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('position packet timeout')), timeoutMs);
    const onPos = (packet) => {
      clearTimeout(timer);
      client.removeListener('error', onError);
      resolve({ x: packet.x, y: packet.y, z: packet.z });
    };
    const onError = (err) => {
      clearTimeout(timer);
      reject(err);
    };
    client.once('position', onPos);
    client.once('error', onError);
  });
}

function waitForPayload(client, channel, timeoutMs) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      client.removeListener('custom_payload', onPayload);
      reject(new Error(`timeout waiting for ${channel}`));
    }, timeoutMs);
    const onPayload = (packet) => {
      if (packet.channel !== channel) return;
      clearTimeout(timer);
      client.removeListener('custom_payload', onPayload);
      resolve(Buffer.from(packet.data));
    };
    client.on('custom_payload', onPayload);
  });
}

async function doHandshake(client) {
  if (ERA.modern) {
    // Register the channels the server may reply on, then send the client
    // handshake exactly as Jade's ClientHandshakePacket does (Utf "9").
    client.write('custom_payload', {
      channel: 'minecraft:register',
      data: Buffer.from('jade:server_handshake\0jade:receive_data', 'utf8'),
    });
    const replyPromise = waitForPayload(client, 'jade:server_handshake', 20000);
    client.write('custom_payload', {
      channel: 'jade:client_handshake',
      data: lib.clientHandshakeBody(JADE_PROTOCOL),
    });
    const reply = await replyPromise;
    const parsed = lib.parseServerHandshake(reply);
    return { reply, parsed, kind: 'client_handshake' };
  }
  // Jade 15.11.1 ping era: the client only registers the channels; the server
  // pushes jade:server_ping_v1 (serverConfig, shearables, provider ids).
  client.write('custom_payload', {
    channel: 'minecraft:register',
    data: Buffer.from('jade:server_ping_v1\0jade:receive_data', 'utf8'),
  });
  const reply = await waitForPayload(client, 'jade:server_ping_v1', 20000);
  const parsed = lib.parseServerPing(reply);
  return { reply, parsed, kind: 'server_ping_v1' };
}

function handshakeLabel(hs) {
  return hs.kind === 'server_ping_v1'
    ? 'jade:server_ping_v1 push after channel register'
    : 'jade:client_handshake → jade:server_handshake';
}

function spawnTracker(client) {
  const spawns = [];
  client.on('spawn_entity', (packet) => {
    spawns.push(packet);
  });
  return spawns;
}

async function awaitCowAt(spawns, cowType, cx, cz, timeoutMs) {
  const deadline = Date.now() + timeoutMs;
  for (;;) {
    const match = spawns.filter((s) => s.type === cowType
      && Math.abs(s.x - cx) < 4
      && Math.abs(s.z - cz) < 4);
    if (match.length > 0) return match[match.length - 1];
    if (Date.now() > deadline) throw new Error('cow spawn_entity not observed in time');
    await sleep(100);
  }
}

// The 1.21.1 block-state registry id for the fixture chest (Jade15 block
// requests carry a client block-state id; the modern envelope does not).
function chestBlockStateId() {
  const data = require('minecraft-data')(ERA.mc);
  const chest = data.blocksByName && data.blocksByName.chest;
  if (!chest || typeof chest.defaultState !== 'number') {
    throw new Error(`minecraft-data ${ERA.mc} has no chest defaultState`);
  }
  return chest.defaultState;
}

async function requestBlock(client, x, y, z, providerIds) {
  const payload = ERA.modern
    ? lib.buildBlockRequest(lib.encodeBlockHit(x, y, z), lib.emptyCompoundTag(), providerIds)
    : lib.buildLegacyBlockRequest(lib.encodeLegacyBlockHit(x, y, z), chestBlockStateId(), providerIds);
  const replyPromise = waitForPayload(client, 'jade:receive_data', 20000);
  client.write('custom_payload', { channel: 'jade:request_block', data: payload });
  const reply = await replyPromise;
  return { payload, reply, nbt: lib.readNetworkNbt(reply) };
}

async function requestEntity(client, entityId, hitVec, providerIds) {
  const payload = ERA.modern
    ? lib.buildEntityRequest(entityId, hitVec, lib.emptyCompoundTag(), providerIds)
    : lib.buildLegacyEntityRequest(entityId, hitVec, providerIds);
  const replyPromise = waitForPayload(client, 'jade:receive_data', 20000);
  client.write('custom_payload', { channel: 'jade:request_entity', data: payload });
  const reply = await replyPromise;
  return { payload, reply, nbt: lib.readNetworkNbt(reply) };
}

function intTag(nbt, key) {
  const entry = nbt.value && nbt.value[key];
  if (!entry || entry.type !== lib.NBT.INT) return undefined;
  return entry.value;
}

function byteArrayTag(nbt, key) {
  const entry = nbt.value && nbt.value[key];
  if (!entry || entry.type !== lib.NBT.BYTE_ARRAY) return undefined;
  return entry.value;
}

// --- fixtures via RCON ----------------------------------------------------

async function setupFixtures(rcon, pos) {
  const fx = Math.floor(pos.x);
  const fy = Math.floor(pos.y);
  const fz = Math.floor(pos.z);
  const chest = { x: fx + 2, y: fy, z: fz };
  const cow = { x: fx - 2, y: fy, z: fz };
  const commands = [
    'gamerule doMobSpawning false',
    `setblock ${chest.x} ${chest.y} ${chest.z} minecraft:chest`,
    `data merge block ${chest.x} ${chest.y} ${chest.z} {custom_name:'{"text":"Quarry Chest"}'}`,
    `summon minecraft:cow ${cow.x} ${cow.y} ${cow.z} {Age:-1200}`,
    `effect give @e[type=minecraft:cow,x=${cow.x},y=${cow.y},z=${cow.z},distance=..8] minecraft:speed 30 0 false`,
  ];
  for (const cmd of commands) {
    await rcon.command(cmd);
    log(`rcon: ${cmd}`);
  }
  // Evidence: does the chest actually carry the custom name the provider reads?
  const blockData = await rcon.command(`data get block ${chest.x} ${chest.y} ${chest.z}`);
  log(`rcon data get block: ${blockData}`);
  if (!blockData.includes('Quarry Chest')) {
    log('custom_name not visible after data merge; trying legacy CustomName key');
    await rcon.command(
      `data merge block ${chest.x} ${chest.y} ${chest.z} {CustomName:'{"text":"Quarry Chest"}'}`,
    );
    const blockData2 = await rcon.command(`data get block ${chest.x} ${chest.y} ${chest.z}`);
    log(`rcon data get block (retry): ${blockData2}`);
  }
  return { chest, cow };
}

async function chunkLoaded(rcon, pos) {
  const out = await rcon.command(
    `execute if loaded ${pos.x} ${pos.y} ${pos.z} run time query gametime`,
  );
  return out.includes('The time is');
}

async function waitForChunkUnload(rcon, pos, timeoutMs) {
  const deadline = Date.now() + timeoutMs;
  for (;;) {
    if (!(await chunkLoaded(rcon, pos))) return true;
    if (Date.now() > deadline) return false;
    await sleep(2000);
  }
}

// --- report ---------------------------------------------------------------

// Assertions this cell does not run, with the era reason (never faked).
function skippedAssertions() {
  if (ERA.modern) return [];
  return [
    {
      id: 'negative_out_of_range',
      reason: 'the legacy 1.21.1 adapter drops rejected requests with no reply; '
        + 'the bare x/y/z reject response is a 26.4-era src/main behavior, so '
        + 'awaiting one here would only time out',
    },
    {
      id: 'negative_unloaded_chunk',
      reason: 'same silent-drop reject path as negative_out_of_range on the legacy adapter',
    },
    {
      id: 'item_storage_row',
      reason: 'run-book 1.21.1 row advertises byte-array stream providers only '
        + '(jade:object_name, minecraft:mob_growth, minecraft:potion_effects)',
    },
    {
      id: 'modern_handshake_envelope',
      reason: 'this era announces over jade:server_ping_v1 (Jade 15.11.1), '
        + 'not jade:client_handshake/jade:server_handshake',
    },
    {
      id: 'tick_end_player_loaded',
      reason: 'tick_end and player_loaded do not exist in the 1.21.1 protocol '
        + 'tables (minecraft-data packet maps); the vanilla 1.21.1 client never sends them',
    },
    {
      id: 'jade_client_artifact',
      reason: 'protocol-bot cell only; the pinned Jade client artifact applies '
        + 'to the paper-26.4 cell',
    },
  ];
}

function writeResults(extra) {
  const report = {
    cell: ERA.cell,
    generated_at: new Date().toISOString(),
    label: 'automated protocol validation; visual rendering not verified',
    provenance: PROVENANCE,
    assertions,
    skipped: skippedAssertions(),
    ...extra,
  };
  const jsonPath = path.join(OUT_DIR, 'wire-results.json');
  fs.writeFileSync(jsonPath, JSON.stringify(report, null, 2));
  log(`results written to ${jsonPath}`);
  return report;
}

function toMarkdown(report) {
  const lines = [];
  lines.push(`### Wire bot assertion results (${ERA.cell})`);
  lines.push('');
  lines.push('| # | Assertion | Result | Evidence |');
  lines.push('|---|-----------|--------|----------|');
  report.assertions.forEach((a, i) => {
    const bytes = a.bytes_hex
      ? `\`${a.bytes_hex.slice(0, 96)}${a.bytes_hex.length > 96 ? '…' : ''}\``
      : 'n/a';
    lines.push(`| ${i + 1} | ${a.id} — ${a.label} | ${a.status.toUpperCase()} | ${bytes} |`);
    lines.push(`| | | | ${a.detail.replace(/\|/g, '\\|')} |`);
  });
  if (report.skipped && report.skipped.length > 0) {
    lines.push('');
    lines.push('Skipped (era reason, not faked):');
    report.skipped.forEach((s) => {
      lines.push(`- ${s.id}: ${s.reason}`);
    });
  }
  lines.push('');
  lines.push('Label: automated protocol validation; visual rendering not verified.');
  return lines.join('\n');
}

// --- core run -------------------------------------------------------------

async function statusWithRetry() {
  let lastErr;
  for (let i = 0; i < 3; i++) {
    try {
      return await lib.statusPing(HOST, PORT, 10000, DATA_PROTOCOL);
    } catch (err) {
      lastErr = err;
      await sleep(1000);
    }
  }
  throw lastErr;
}

// minecraft:potion_effects byte array = VarInt list count + effect rows.
// 26.4 rows (MobEffectInstance.STREAM_CODEC on the 26.4 bundle) end with two
// 64-bit timestamps; the 1.21.1-era codec (MobEffect.STREAM_CODEC + Details:
// amplifier, duration, ambient, particles, icon, optional hidden effect) has
// none — decode per era and require exact consumption either way.
// Wire layout of one potion-effects row: count, VarInt effect/amplifier/
// duration, ambient/particles/icon bytes, hidden-effect byte; the 26.4 era
// appends two i64 timestamps that the 1.21.1 ping-era row does not carry.
function readPotionRow(bytes, modern) {
  let pos = 0;
  const countRead = lib.readVarInt(bytes, pos);
  pos = countRead.offset;
  if (countRead.value < 1) return { ok: false, detail: `effect count ${countRead.value}` };
  const effectRead = lib.readVarInt(bytes, pos);
  pos = effectRead.offset;
  const ampRead = lib.readVarInt(bytes, pos);
  pos = ampRead.offset;
  const durRead = lib.readVarInt(bytes, pos);
  pos = durRead.offset;
  const ambient = bytes[pos++];
  const particles = bytes[pos++];
  const icon = bytes[pos++];
  const hiddenPresent = bytes[pos++];
  if (hiddenPresent !== 0) return { ok: false, detail: 'unexpected hidden effect present' };
  let updateTime = null;
  let addTime = null;
  if (modern) {
    updateTime = bytes.readBigInt64BE(pos);
    pos += 8;
    addTime = bytes.readBigInt64BE(pos);
    pos += 8;
  }
  if (pos !== bytes.length) {
    return { ok: false, detail: `potion row trailing bytes: consumed ${pos} of ${bytes.length}` };
  }
  return {
    ok: true,
    count: countRead.value,
    effectId: effectRead.value,
    amplifier: ampRead.value,
    duration: durRead.value,
    ambient,
    particles,
    icon,
    updateTime,
    addTime,
  };
}

// Fixture expectations: the Speed row at amplifier 0 with a sane remaining
// duration and the display flags set.
function checkPotionRow(row, speedId, modern) {
  const problems = [];
  if (row.effectId !== speedId) problems.push(`effect id ${row.effectId} != speed ${speedId}`);
  if (row.amplifier !== 0) problems.push(`amplifier ${row.amplifier} != 0`);
  if (row.duration < 300 || row.duration > 650) problems.push(`duration ${row.duration} outside [300,650]`);
  if (row.ambient !== 0) problems.push('ambient flag set');
  if (row.particles === 0) problems.push('showParticles clear');
  if (row.icon === 0) problems.push('showIcon clear');
  if (modern && row.updateTime === 0n) problems.push('updateTime is zero');
  if (modern && row.addTime === 0n) problems.push('addTime is zero');
  return problems;
}

function decodePotionRow(bytes, speedId, modern) {
  try {
    const row = readPotionRow(bytes, modern);
    if (!row.ok) return row;
    const problems = checkPotionRow(row, speedId, modern);
    if (problems.length > 0) return { ok: false, detail: problems.join('; ') };
    const n = (value) => (value === null ? 'n/a (era has no timestamps)' : value.toString());
    return {
      ok: true,
      count: row.count,
      effectId: row.effectId,
      amplifier: row.amplifier,
      duration: row.duration,
      updateTime: n(row.updateTime),
      addTime: n(row.addTime),
      detail: 'ok',
    };
  } catch (err) {
    return { ok: false, detail: `decode error: ${err.message}` };
  }
}

// Protocol ids for the era's fixture rows. The 26.4 overlay ships a
// registries.json; minecraft-data 3.120.0 ships none for 1.21.1, so that era
// reads the loader's effect/entity index instead (Speed = 0, cow = 22).
function resolveEraIds(mcData) {
  if (ERA.modern) {
    const registries = loadPinnedRegistries();
    const speedId = registryId(registries, 'minecraft:mob_effect', 'minecraft:speed');
    const cowType = registryId(registries, 'minecraft:entity_type', 'minecraft:cow');
    assert(mcData.entitiesByName.cow && mcData.entitiesByName.cow.id === cowType,
      'data_pin', 'cow entity id cross-check',
      `entitiesByName.cow.id=${mcData.entitiesByName.cow && mcData.entitiesByName.cow.id} != registries ${cowType}`);
    return { speedId, cowType };
  }
  const speedEntry = mcData.effectsByName && mcData.effectsByName.Speed;
  assert(!!speedEntry && typeof speedEntry.id === 'number', 'data_pin', 'speed effect id',
    `effectsByName.Speed missing from minecraft-data ${ERA.mc}`);
  const cowEntry = mcData.entitiesByName && mcData.entitiesByName.cow;
  assert(!!cowEntry && typeof cowEntry.id === 'number', 'data_pin', 'cow entity id',
    `entitiesByName.cow missing from minecraft-data ${ERA.mc}`);
  return { speedId: speedEntry.id, cowType: cowEntry.id };
}

async function run() {
  const mcData = require('minecraft-data')(ERA.mc);
  assert(!!mcData, 'data_pin', `pinned ${ERA.mc} data resolves`,
    `require("minecraft-data")("${ERA.mc}") returned null`
    + (ERA.modern ? ' — overlay the pinned data first' : ' — minecraft-data lacks this version'));
  assert(mcData.version.version === DATA_PROTOCOL, 'data_pin', 'pinned data protocol',
    `pinned data protocol ${mcData.version.version} != expected ${DATA_PROTOCOL}`);

  const { speedId, cowType } = resolveEraIds(mcData);
  log(`pinned data protocol ${mcData.version.version}; speed=${speedId}; cow=${cowType}`);

  const status = await statusWithRetry();
  const serverProtocol = status.version && status.version.protocol;
  assert(serverProtocol === DATA_PROTOCOL, 'protocol_pin', 'server status protocol',
    `server reports protocol ${serverProtocol}, pinned ${ERA.mc} data expects ${DATA_PROTOCOL}; STOP — mismatched wire data`);

  // --- session 1: join, handshake, fixtures, requests --------------------
  let session = await connect(USERNAME);
  let client = session.client;
  const position = await session.positionPromise;
  log(`joined at ${position.x.toFixed(2)}, ${position.y.toFixed(2)}, ${position.z.toFixed(2)}`);
  const spawns = spawnTracker(client);

  const rcon = new lib.Rcon(HOST, RCON_PORT, RCON_PASSWORD);
  await rcon.connect(10000);
  const fixtures = await setupFixtures(rcon, position);
  log(`fixtures: chest ${JSON.stringify(fixtures.chest)}, cow ${JSON.stringify(fixtures.cow)}`);

  const cowSpawn = await awaitCowAt(spawns, cowType, fixtures.cow.x, fixtures.cow.z, 20000);
  log(`cow entity id ${cowSpawn.entityId} at ${cowSpawn.x}, ${cowSpawn.y}, ${cowSpawn.z}`);
  // data get entity takes a name/UUID/selector, not a numeric entity id.
  const cowAge = await rcon.command(
    `data get entity @e[type=minecraft:cow,x=${fixtures.cow.x},y=${fixtures.cow.y},`
    + `z=${fixtures.cow.z},distance=..4,limit=1,sort=nearest] Age`,
  );
  log(`rcon data get entity Age: ${cowAge}`);

  // 1) Handshake
  const hs = await doHandshake(client);
  const blockUids = hs.parsed.blockProviderIds;
  const entityUids = hs.parsed.entityProviderIds;
  assert(blockUids.includes('jade:object_name'), 'handshake', 'server handshake provider set',
    `block providers missing jade:object_name: ${JSON.stringify(blockUids)}`, hs.reply);
  assert(entityUids.includes('minecraft:mob_growth') && entityUids.includes('minecraft:potion_effects'),
    'handshake', 'server handshake provider set',
    `entity providers missing growth/potion: ${JSON.stringify(entityUids)}`, hs.reply);
  record('handshake', handshakeLabel(hs), 'pass',
    `${ERA.modern ? `protocol ${JADE_PROTOCOL} accepted` : 'server_ping_v1 pushed after channel register'}; `
    + `${hs.parsed.config.length} config entries; `
    + `${hs.parsed.shearables.length} shearable blocks; ${blockUids.length} block / ${entityUids.length} entity providers`,
    hs.reply);

  const objectNameId = lib.providerIdList(blockUids, ['jade:object_name'])[0];
  const growthId = lib.providerIdList(entityUids, ['minecraft:mob_growth'])[0];
  const potionId = lib.providerIdList(entityUids, ['minecraft:potion_effects'])[0];

  // 2) Block request on the renamed Quarry Chest
  const blockRes = await requestBlock(client, fixtures.chest.x, fixtures.chest.y, fixtures.chest.z, [objectNameId]);
  const bx = intTag(blockRes.nbt, 'x');
  const by = intTag(blockRes.nbt, 'y');
  const bz = intTag(blockRes.nbt, 'z');
  assert(bx === fixtures.chest.x && by === fixtures.chest.y && bz === fixtures.chest.z,
    'block_request', 'block request response position',
    `expected ${fixtures.chest.x},${fixtures.chest.y},${fixtures.chest.z} got ${bx},${by},${bz}`,
    blockRes.reply);
  const nameBytes = byteArrayTag(blockRes.nbt, 'jade:object_name');
  assert(!!nameBytes, 'block_request', 'jade:object_name row present',
    `response keys: ${JSON.stringify(Object.keys(blockRes.nbt.value))}`, blockRes.reply);
  assert(nameBytes.includes(Buffer.from('Quarry Chest', 'utf8')),
    'block_request', 'custom-name field bytes',
    `object_name payload ${hex(nameBytes)} does not contain "Quarry Chest"`, blockRes.reply);
  record('block_request', 'renamed Quarry Chest block row', 'pass',
    `x/y/z=${bx},${by},${bz}; jade:object_name=${nameBytes.length} bytes containing "Quarry Chest"`,
    blockRes.reply);

  // 3) Entity request: growth row + potion-effect row
  const cowPos = { x: cowSpawn.x, y: cowSpawn.y, z: cowSpawn.z };
  const entRes = await requestEntity(client, cowSpawn.entityId,
    [cowPos.x, cowPos.y + 0.5, cowPos.z], [growthId, potionId]);
  const respEntityId = intTag(entRes.nbt, 'EntityId');
  assert(respEntityId === cowSpawn.entityId, 'entity_growth', 'EntityId echo',
    `expected ${cowSpawn.entityId} got ${respEntityId}`, entRes.reply);

  const growthBytes = byteArrayTag(entRes.nbt, 'minecraft:mob_growth');
  assert(!!growthBytes, 'entity_growth', 'minecraft:mob_growth row present',
    `response keys: ${JSON.stringify(Object.keys(entRes.nbt.value))}`, entRes.reply);
  const growthRead = lib.readVarInt(growthBytes, 0);
  assert(growthRead.offset === growthBytes.length && growthRead.value >= 900 && growthRead.value <= 1210,
    'entity_growth', 'growth ticks value',
    `expected single VarInt in [900,1210], got ${growthRead.value} (${growthBytes.length} bytes)`,
    entRes.reply);

  const potionBytes = byteArrayTag(entRes.nbt, 'minecraft:potion_effects');
  assert(!!potionBytes, 'entity_potion', 'minecraft:potion_effects row present',
    `response keys: ${JSON.stringify(Object.keys(entRes.nbt.value))}`, entRes.reply);
  const potion = decodePotionRow(potionBytes, speedId, ERA.modern);
  assert(potion.ok, 'entity_potion', 'potion-effect row structure', potion.detail, entRes.reply);
  record('entity_growth', 'baby-cow growth row', 'pass',
    `EntityId=${respEntityId}; mob_growth VarInt=${growthRead.value} ticks (Age:-1200 command)`,
    entRes.reply);
  record('entity_potion', 'visible potion-effect row', 'pass',
    `count=${potion.count}; effect id ${potion.effectId} == speed ${speedId}; `
    + `amplifier=${potion.amplifier}; duration=${potion.duration} ticks; updateTime=${potion.updateTime}; addTime=${potion.addTime}`,
    entRes.reply);

  // 4a/4b run on the 26.4 cell only: the legacy 1.21.1 adapter answers a
  // rejected request with silence (fail-closed drop), while the 26.4 src/main
  // handler replies bare x/y/z — see skippedAssertions() for the stated era
  // reason; the legacy cell never waits on a reply that cannot arrive.
  if (ERA.modern) {
    // 4a) Negative control: out-of-range target (loaded chunk, beyond reach)
    const farX = fixtures.chest.x + 16;
    const neg1 = await requestBlock(client, farX, fixtures.chest.y, fixtures.chest.z, [objectNameId]);
    const neg1Keys = Object.keys(neg1.nbt.value).sort();
    assert(JSON.stringify(neg1Keys) === JSON.stringify(['x', 'y', 'z'])
      && intTag(neg1.nbt, 'x') === farX,
      'negative_out_of_range', 'out-of-range fails closed',
      `expected bare x/y/z tag for ${farX}, got keys ${JSON.stringify(neg1Keys)}`, neg1.reply);
    record('negative_out_of_range', 'out-of-range block request', 'pass',
      `bare x/y/z response for loaded-but-out-of-reach ${farX},${fixtures.chest.y},${fixtures.chest.z}; no provider rows; session stayed up`,
      neg1.reply);

    // 4b) Negative control: unloaded chunk — server must not force-load it
    await rcon.command(`tp ${USERNAME} ${fixtures.chest.x + 512} ${fixtures.chest.y} ${fixtures.chest.z}`);
    const unloaded = await waitForChunkUnload(rcon, fixtures.chest, 180000);
    assert(unloaded, 'negative_unloaded_chunk', 'chunk unload observed',
      'chest chunk still loaded 180s after teleporting the player away');
    const neg2 = await requestBlock(client, fixtures.chest.x, fixtures.chest.y, fixtures.chest.z, [objectNameId]);
    const neg2Keys = Object.keys(neg2.nbt.value).sort();
    assert(JSON.stringify(neg2Keys) === JSON.stringify(['x', 'y', 'z']),
      'negative_unloaded_chunk', 'unloaded-chunk request fails closed',
      `expected bare x/y/z tag, got keys ${JSON.stringify(neg2Keys)}`, neg2.reply);
    const stillUnloaded = !(await chunkLoaded(rcon, fixtures.chest));
    assert(stillUnloaded, 'negative_unloaded_chunk', 'no force-load',
      'chest chunk became loaded again after the request — possible force-load', neg2.reply);
    record('negative_unloaded_chunk', 'unloaded-chunk block request', 'pass',
      'chest chunk unloaded (execute if loaded = false), request returned bare x/y/z, chunk stayed unloaded after request',
      neg2.reply);
  }

  // 4c) Negative control: disconnect + clean rejoin with a fresh session
  // neg2 teleported the player 512 blocks away to unload the fixture chunk;
  // bring them back so the rejoin spawns in reach of the chest (the rejoin
  // must be a clean session, not a walk-back — walking is out of scope).
  await rcon.command(`tp ${USERNAME} ${position.x} ${position.y} ${position.z}`);
  client.end('wire-bot rejoin test');
  await sleep(1500);
  session = await connect(USERNAME);
  client = session.client;
  const rejoinPos = await session.positionPromise;
  const hs2 = await doHandshake(client);
  assert(hs2.parsed.blockProviderIds.includes('jade:object_name'), 'negative_rejoin', 'fresh-session handshake',
    `rejoin handshake providers: ${JSON.stringify(hs2.parsed.blockProviderIds)}`, hs2.reply);
  const distToChest = Math.hypot(
    rejoinPos.x - (fixtures.chest.x + 0.5),
    rejoinPos.y - (fixtures.chest.y + 0.5),
    rejoinPos.z - (fixtures.chest.z + 0.5),
  );
  assert(distToChest < 6, 'negative_rejoin', 'rejoin position in reach of fixture',
    `rejoin at ${rejoinPos.x.toFixed(1)},${rejoinPos.y.toFixed(1)},${rejoinPos.z.toFixed(1)}; `
    + `chest ${distToChest.toFixed(1)} blocks away`);
  const objectNameId2 = lib.providerIdList(hs2.parsed.blockProviderIds, ['jade:object_name'])[0];
  const rejoinRes = await requestBlock(client, fixtures.chest.x, fixtures.chest.y, fixtures.chest.z, [objectNameId2]);
  const rejoinName = byteArrayTag(rejoinRes.nbt, 'jade:object_name');
  assert(!!rejoinName && rejoinName.includes(Buffer.from('Quarry Chest', 'utf8')),
    'negative_rejoin', 'fresh session full response',
    `rejoin block response keys: ${JSON.stringify(Object.keys(rejoinRes.nbt.value))}`, rejoinRes.reply);
  record('negative_rejoin', 'disconnect → clean rejoin', 'pass',
    `fresh handshake OK; in-range request returned full row after rejoin (dist ${distToChest.toFixed(1)} blocks); no leaked session/rate-limit state`,
    rejoinRes.reply);

  client.end('wire-bot complete');
  rcon.close();
  return { status: 'pass' };
}

async function mainEntry() {
  const watchdog = setTimeout(() => {
    log('WATCHDOG expired');
    writeResults({ status: 'fail', error: 'watchdog timeout' });
    process.exit(1);
  }, WATCHDOG_MS);
  try {
    const result = await run();
    const report = writeResults(result);
    process.stdout.write('\n' + toMarkdown(report) + '\n');
    clearTimeout(watchdog);
    process.exit(0);
  } catch (err) {
    log(`FAIL: ${err.message}`);
    if (!assertions.some((a) => a.status === 'fail')) {
      record('bot_error', 'bot runtime error', 'fail', err.message, null);
    }
    const report = writeResults({ status: 'fail', error: err.message });
    process.stdout.write('\n' + toMarkdown(report) + '\n');
    clearTimeout(watchdog);
    process.exit(1);
  }
}

mainEntry();

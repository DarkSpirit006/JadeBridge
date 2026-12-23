'use strict';

// Wire primitives for the JadeBridge protocol bot. Byte layouts mirror the
// pinned sources cited in docs/AUTOMATED_WIRE_VALIDATION.md:
//   - VarInt/Utf: Minecraft network encoding.
//   - BlockPos: FriendlyByteBuf.writeBlockPos writes one big-endian long
//     (pos.asLong) — verified in the 26.4 client sources.
//   - BlockHitResult: 26.4 STREAM_CODEC = packed BlockPos, Direction VarInt,
//     three float click offsets, inside bool, world-border bool.
//   - Network NBT: NbtIo.writeAnyTag = type byte + payload (no root name).
//   - Handshake config primitives: JadeCodecs.PRIMITIVE_STREAM_CODEC.

const net = require('net');

function writeVarInt(value) {
  const bytes = [];
  let v = value >>> 0;
  do {
    let b = v & 0x7f;
    v >>>= 7;
    if (v !== 0) b |= 0x80;
    bytes.push(b);
  } while (v !== 0);
  return Buffer.from(bytes);
}

function readVarInt(buf, offset) {
  let value = 0;
  let shift = 0;
  let pos = offset;
  for (;;) {
    if (pos >= buf.length) throw new Error('VarInt past end of buffer');
    const b = buf[pos++];
    value |= (b & 0x7f) << shift;
    if ((b & 0x80) === 0) break;
    shift += 7;
    if (shift > 35) throw new Error('VarInt too long');
  }
  return { value: value | 0, offset: pos };
}

function writeUtf(text) {
  const body = Buffer.from(text, 'utf8');
  return Buffer.concat([writeVarInt(body.length), body]);
}

function readUtf(buf, offset) {
  const len = readVarInt(buf, offset);
  const end = len.offset + len.value;
  if (end > buf.length) throw new Error('Utf past end of buffer');
  return { value: buf.slice(len.offset, end).toString('utf8'), offset: end };
}

function writeBool(value) {
  return Buffer.from([value ? 1 : 0]);
}

function writeFloat(value) {
  const b = Buffer.alloc(4);
  b.writeFloatBE(value);
  return b;
}

// net.minecraft.core.BlockPos.asLong packed form, written big-endian.
function packedBlockPos(x, y, z) {
  const packed = ((BigInt(x) & 0x3ffffffn) << 38n)
    | ((BigInt(z) & 0x3ffffffn) << 12n)
    | (BigInt(y) & 0xfffn);
  const signed = packed >= (1n << 63n) ? packed - (1n << 64n) : packed;
  const b = Buffer.alloc(8);
  b.writeBigInt64BE(signed);
  return b;
}

// 26.4 BlockHitResult.STREAM_CODEC: BlockPos, Direction VarInt, three float
// click offsets relative to the block pos, inside bool, world-border bool.
// Direction 3D data values: DOWN=0 UP=1 NORTH=2 SOUTH=3 WEST=4 EAST=5.
function encodeBlockHit(x, y, z) {
  return Buffer.concat([
    packedBlockPos(x, y, z),
    writeVarInt(3), // SOUTH — the request policy reads the position, not the face
    writeFloat(0.5),
    writeFloat(1.0),
    writeFloat(0.5),
    writeBool(false), // insideBlock
    writeBool(false), // worldBorder
  ]);
}

// ItemStack.OPTIONAL_STREAM_CODEC for ItemStack.EMPTY: one false byte.
function emptyItemStack() {
  return writeBool(false);
}

// 1.21.1-era BlockHitResult as FriendlyByteBuf.readBlockHitResult decodes it
// (golden fixture: Jade15BlockRequestCodecTest UPSTREAM_REQUEST_FIXTURE):
// packed BlockPos, Direction VarInt, three float click offsets, inside bool.
// No world-border bool — that field is 26.4-only.
function encodeLegacyBlockHit(x, y, z) {
  return Buffer.concat([
    packedBlockPos(x, y, z),
    writeVarInt(1), // UP — the request policy reads the position, not the face
    writeFloat(0.5),
    writeFloat(1.0),
    writeFloat(0.5),
    writeBool(false), // insideBlock
  ]);
}

// ByteBufCodecs.COMPOUND_TAG over NbtIo.writeAnyTag: unnamed compound.
function emptyCompoundTag() {
  return Buffer.from([0x0a, 0x00]);
}

// --- Network NBT reading -------------------------------------------------

const NBT = {
  END: 0,
  BYTE: 1,
  SHORT: 2,
  INT: 3,
  LONG: 4,
  FLOAT: 5,
  DOUBLE: 6,
  BYTE_ARRAY: 7,
  STRING: 8,
  LIST: 9,
  COMPOUND: 10,
  INT_ARRAY: 11,
  LONG_ARRAY: 12,
};

function readNbtPayload(type, buf, pos) {
  switch (type) {
    case NBT.BYTE:
      return { value: buf.readInt8(pos), offset: pos + 1 };
    case NBT.SHORT:
      return { value: buf.readInt16BE(pos), offset: pos + 2 };
    case NBT.INT:
      return { value: buf.readInt32BE(pos), offset: pos + 4 };
    case NBT.LONG:
      return { value: buf.readBigInt64BE(pos), offset: pos + 8 };
    case NBT.FLOAT:
      return { value: buf.readFloatBE(pos), offset: pos + 4 };
    case NBT.DOUBLE:
      return { value: buf.readDoubleBE(pos), offset: pos + 8 };
    case NBT.BYTE_ARRAY: {
      const len = buf.readInt32BE(pos);
      const start = pos + 4;
      if (len < 0 || start + len > buf.length) throw new Error('bad byte array length');
      return { value: buf.slice(start, start + len), offset: start + len };
    }
    case NBT.STRING: {
      const len = buf.readUInt16BE(pos);
      const start = pos + 2;
      return { value: buf.slice(start, start + len).toString('utf8'), offset: start + len };
    }
    case NBT.LIST: {
      const childType = buf.readInt8(pos);
      // Length is a big-endian int32 AFTER the element-type byte; reading it
      // at `pos` would fold the type byte in and produce a gigantic length
      // (this crashed the 1.21.0 mob_effects parse with a buffer RangeError).
      const len = buf.readInt32BE(pos + 1);
      if (len < 0) throw new Error('bad list length');
      let cursor = pos + 5;
      const values = [];
      for (let i = 0; i < len; i++) {
        const item = readNbtPayload(childType, buf, cursor);
        values.push(item.value);
        cursor = item.offset;
      }
      return { value: values, offset: cursor };
    }
    case NBT.COMPOUND: {
      const entries = {};
      let cursor = pos;
      for (;;) {
        const childType = buf.readInt8(cursor);
        cursor += 1;
        if (childType === NBT.END) break;
        const name = readNbtPayload(NBT.STRING, buf, cursor);
        cursor = name.offset;
        const child = readNbtPayload(childType, buf, cursor);
        entries[name.value] = { type: childType, value: child.value };
        cursor = child.offset;
      }
      return { value: entries, offset: cursor };
    }
    case NBT.INT_ARRAY: {
      const len = buf.readInt32BE(pos);
      const start = pos + 4;
      const values = [];
      for (let i = 0; i < len; i++) values.push(buf.readInt32BE(start + i * 4));
      return { value: values, offset: start + len * 4 };
    }
    case NBT.LONG_ARRAY: {
      const len = buf.readInt32BE(pos);
      const start = pos + 4;
      const values = [];
      for (let i = 0; i < len; i++) values.push(buf.readBigInt64BE(start + i * 8));
      return { value: values, offset: start + len * 8 };
    }
    default:
      throw new Error(`unknown NBT type ${type}`);
  }
}

// Reads an unnamed network NBT value (first byte = payload type, no root name).
function readNetworkNbt(buf) {
  if (buf.length === 0) throw new Error('empty NBT buffer');
  const type = buf.readInt8(0);
  if (type === NBT.END) return { type, value: null };
  const parsed = readNbtPayload(type, buf, 1);
  if (parsed.offset !== buf.length) {
    throw new Error(`NBT trailing bytes: consumed ${parsed.offset} of ${buf.length}`);
  }
  return { type, value: parsed.value };
}

// --- Jade handshake / request builders -----------------------------------

// jade:client_handshake body: Utf protocol version (Jade.PROTOCOL_VERSION = "9").
function clientHandshakeBody(protocolVersion) {
  return writeUtf(protocolVersion);
}

// Parses jade:server_handshake: config map, shearable ids, block uids, entity uids.
function parseServerHandshake(buf) {
  let pos = 0;
  const configCount = readVarInt(buf, pos);
  pos = configCount.offset;
  const config = [];
  for (let i = 0; i < configCount.value; i++) {
    const key = readUtf(buf, pos);
    pos = key.offset;
    const primitive = buf.readInt8(pos);
    pos += 1;
    let value;
    if (primitive === 0) value = false;
    else if (primitive === 1) value = true;
    else if (primitive === 2) {
      const v = readVarInt(buf, pos);
      value = v.value;
      pos = v.offset;
    } else if (primitive === 3) {
      value = buf.readFloatBE(pos);
      pos += 4;
    } else if (primitive === 4) {
      const v = readUtf(buf, pos);
      value = v.value;
      pos = v.offset;
    } else if (primitive > 20) value = primitive - 20;
    else throw new Error(`unknown handshake primitive ${primitive}`);
    config.push({ key: key.value, value });
  }
  const shearCount = readVarInt(buf, pos);
  pos = shearCount.offset;
  const shearables = [];
  for (let i = 0; i < shearCount.value; i++) {
    const v = readVarInt(buf, pos);
    pos = v.offset;
    shearables.push(v.value);
  }
  const readUidList = () => {
    const count = readVarInt(buf, pos);
    pos = count.offset;
    const list = [];
    for (let i = 0; i < count.value; i++) {
      const v = readUtf(buf, pos);
      pos = v.offset;
      list.push(v.value);
    }
    return list;
  };
  const blockProviderIds = readUidList();
  const entityProviderIds = readUidList();
  if (pos !== buf.length) {
    throw new Error(`server handshake trailing bytes: ${buf.length - pos}`);
  }
  return { config, shearables, blockProviderIds, entityProviderIds };
}

// Jade 15.1.5 (1.21.0) server ping: Utf config JSON + shearable ids only —
// this wire carries NO provider-id lists (Jade15_1_5ServerPingCodec).
function parseServerPing15_1_5(buf) {
  let pos = 0;
  const configRead = readUtf(buf, pos);
  pos = configRead.offset;
  const shearCount = readVarInt(buf, pos);
  pos = shearCount.offset;
  const shearables = [];
  for (let i = 0; i < shearCount.value; i++) {
    const v = readVarInt(buf, pos);
    pos = v.offset;
    shearables.push(v.value);
  }
  if (pos !== buf.length) {
    throw new Error(`server ping 15.1.5 trailing bytes: ${buf.length - pos}`);
  }
  const config = configRead.value === '' ? [] : [{ key: '', value: configRead.value }];
  return { config, shearables, blockProviderIds: [], entityProviderIds: [] };
}

// Jade 16 (1.21.3) server ping: VarInt config count of (Utf key, primitive)
// pairs — the same primitive encoding as the handshake config map — then
// shearables and the provider-id lists (Jade16ServerPingCodec).
function parseServerPing16(buf) {
  let pos = 0;
  const configCount = readVarInt(buf, pos);
  pos = configCount.offset;
  const config = [];
  for (let i = 0; i < configCount.value; i++) {
    const key = readUtf(buf, pos);
    pos = key.offset;
    const primitive = buf.readInt8(pos);
    pos += 1;
    let value;
    if (primitive === 0) value = false;
    else if (primitive === 1) value = true;
    else if (primitive === 2) {
      const v = readVarInt(buf, pos);
      value = v.value;
      pos = v.offset;
    } else if (primitive === 3) {
      value = buf.readFloatBE(pos);
      pos += 4;
    } else if (primitive === 4) {
      const v = readUtf(buf, pos);
      value = v.value;
      pos = v.offset;
    } else if (primitive > 20) value = primitive - 20;
    else throw new Error(`unknown ping primitive ${primitive}`);
    config.push({ key: key.value, value });
  }
  const shearCount = readVarInt(buf, pos);
  pos = shearCount.offset;
  const shearables = [];
  for (let i = 0; i < shearCount.value; i++) {
    const v = readVarInt(buf, pos);
    pos = v.offset;
    shearables.push(v.value);
  }
  const readUidList = () => {
    const count = readVarInt(buf, pos);
    pos = count.offset;
    const list = [];
    for (let i = 0; i < count.value; i++) {
      const v = readUtf(buf, pos);
      pos = v.offset;
      list.push(v.value);
    }
    return list;
  };
  const blockProviderIds = readUidList();
  const entityProviderIds = readUidList();
  if (pos !== buf.length) {
    throw new Error(`server ping 16 trailing bytes: ${buf.length - pos}`);
  }
  return { config, shearables, blockProviderIds, entityProviderIds };
}

function providerIdList(uids, wanted) {
  const ids = [];
  for (const uid of wanted) {
    const index = uids.indexOf(uid);
    if (index < 0) throw new Error(`provider ${uid} not advertised by server handshake`);
    ids.push(index);
  }
  return ids;
}

// jade:request_block body (RequestBlockPacket / BlockRequest order).
function buildBlockRequest(hit, dataTag, providerIds) {
  const parts = [
    writeBool(true), // showDetails
    hit,
    emptyItemStack(),
    dataTag,
    writeVarInt(providerIds.length),
  ];
  for (const id of providerIds) parts.push(writeVarInt(id));
  return Buffer.concat(parts);
}

// jade:request_entity body (RequestEntityPacket / EntityRequest order).
function buildEntityRequest(entityId, hitVec, dataTag, providerIds) {
  const parts = [
    writeBool(true), // showDetails
    writeVarInt(entityId),
    writeVarInt(-1), // partIndex: no part
    writeFloat(hitVec[0]),
    writeFloat(hitVec[1]),
    writeFloat(hitVec[2]),
    dataTag,
    writeVarInt(providerIds.length),
  ];
  for (const id of providerIds) parts.push(writeVarInt(id));
  return Buffer.concat(parts);
}

// Jade 15.11.1 (1.21.1-era) block request: BOOL, BlockHitResult,
// BLOCK_STATE_REGISTRY id, OPTIONAL ItemStack, VarInt count, VarInt indices.
// No dataTag field — that appears with the Jade 19 envelope.
function buildLegacyBlockRequest(hit, blockStateId, providerIds) {
  const parts = [
    writeBool(true), // showDetails
    hit,
    writeVarInt(blockStateId),
    emptyItemStack(),
    writeVarInt(providerIds.length),
  ];
  for (const id of providerIds) parts.push(writeVarInt(id));
  return Buffer.concat(parts);
}

// Jade 15.1.5 (1.21.0) block request: BOOL, BlockHitResult, BLOCK_STATE id,
// OPTIONAL ItemStack — the packet ends there (no provider-index suffix).
function buildLegacyBlockRequestNoProviders(hit, blockStateId) {
  return Buffer.concat([
    writeBool(true), // showDetails
    hit,
    writeVarInt(blockStateId),
    emptyItemStack(),
  ]);
}

// Jade 15.1.5 (1.21.0) entity request: BOOL, VarInt entityId, VarInt partIndex,
// Vector3f — no provider-index suffix.
function buildLegacyEntityRequestNoProviders(entityId, hitVec) {
  return Buffer.concat([
    writeBool(true), // showDetails
    writeVarInt(entityId),
    writeVarInt(-1), // partIndex: no part
    writeFloat(hitVec[0]),
    writeFloat(hitVec[1]),
    writeFloat(hitVec[2]),
  ]);
}

// Jade 15.11.1 entity request: BOOL, VarInt entityId, VarInt partIndex,
// Vector3f (3 big-endian floats), VarInt count, VarInt indices — no dataTag.
function buildLegacyEntityRequest(entityId, hitVec, providerIds) {
  const parts = [
    writeBool(true), // showDetails
    writeVarInt(entityId),
    writeVarInt(-1), // partIndex: no part
    writeFloat(hitVec[0]),
    writeFloat(hitVec[1]),
    writeFloat(hitVec[2]),
    writeVarInt(providerIds.length),
  ];
  for (const id of providerIds) parts.push(writeVarInt(id));
  return Buffer.concat(parts);
}

// jade:server_ping_v1 (Jade15ServerPingCodec): Utf config, VarInt shearable
// count + VarInt ids, VarInt block-provider count + Utf ids, VarInt
// entity-provider count + Utf ids. Returns the same shape as
// parseServerHandshake so the assertion sequence stays shared.
function parseServerPing(buf) {
  let pos = 0;
  const configRead = readUtf(buf, pos);
  pos = configRead.offset;
  const shearCount = readVarInt(buf, pos);
  pos = shearCount.offset;
  const shearables = [];
  for (let i = 0; i < shearCount.value; i++) {
    const v = readVarInt(buf, pos);
    pos = v.offset;
    shearables.push(v.value);
  }
  const readUidList = () => {
    const count = readVarInt(buf, pos);
    pos = count.offset;
    const list = [];
    for (let i = 0; i < count.value; i++) {
      const v = readUtf(buf, pos);
      pos = v.offset;
      list.push(v.value);
    }
    return list;
  };
  const blockProviderIds = readUidList();
  const entityProviderIds = readUidList();
  if (pos !== buf.length) {
    throw new Error(`server ping trailing bytes: ${buf.length - pos}`);
  }
  // The Jade 15 ping carries a plain config string (empty on this era), not
  // the key/value map of the Jade 19 handshake.
  const config = configRead.value === '' ? [] : [{ key: '', value: configRead.value }];
  return { config, shearables, blockProviderIds, entityProviderIds };
}

// --- Status ping ----------------------------------------------------------

function statusPing(host, port, timeoutMs, declaredProtocol = 778) {
  return new Promise((resolve, reject) => {
    const socket = net.connect({ host, port });
    let buffer = Buffer.alloc(0);
    let done = false;
    const timer = setTimeout(() => {
      if (done) return;
      done = true;
      socket.destroy();
      reject(new Error('status ping timeout'));
    }, timeoutMs);
    const fail = (err) => {
      if (done) return;
      done = true;
      clearTimeout(timer);
      socket.destroy();
      reject(err);
    };
    socket.on('error', fail);
    socket.on('connect', () => {
      const handshake = Buffer.concat([
        writeVarInt(0x00),
        // Declared protocol; the response carries the server's own version.
        writeVarInt(declaredProtocol),
        writeUtf(host),
        Buffer.from([(port >> 8) & 0xff, port & 0xff]),
        writeVarInt(1),
      ]);
      const request = Buffer.concat([writeVarInt(0x00)]);
      socket.write(Buffer.concat([writeVarInt(handshake.length), handshake]));
      socket.write(Buffer.concat([writeVarInt(request.length), request]));
    });
    socket.on('data', (chunk) => {
      if (done) return;
      buffer = Buffer.concat([buffer, chunk]);
      try {
        const len = readVarInt(buffer, 0);
        if (buffer.length < len.offset + len.value) return;
        let pos = len.offset;
        const packetId = readVarInt(buffer, pos);
        pos = packetId.offset;
        const jsonLen = readVarInt(buffer, pos);
        pos = jsonLen.offset;
        const json = buffer.slice(pos, pos + jsonLen.value).toString('utf8');
        done = true;
        clearTimeout(timer);
        socket.destroy();
        resolve(JSON.parse(json));
      } catch (err) {
        // incomplete frame — wait for more data
      }
    });
  });
}

// --- Minimal RCON (Source RCON protocol) ---------------------------------

class Rcon {
  constructor(host, port, password) {
    this.host = host;
    this.port = port;
    this.password = password;
    this.socket = null;
    this.nextId = 1;
    this.buffer = Buffer.alloc(0);
    this.pending = new Map();
  }

  connect(timeoutMs) {
    return new Promise((resolve, reject) => {
      const socket = net.connect({ host: this.host, port: this.port });
      this.socket = socket;
      let settled = false;
      const timer = setTimeout(() => {
        if (settled) return;
        settled = true;
        reject(new Error('rcon connect timeout'));
      }, timeoutMs);
      socket.on('error', (err) => {
        if (settled) return;
        settled = true;
        clearTimeout(timer);
        reject(err);
      });
      socket.on('data', (chunk) => this._onData(chunk));
      socket.on('connect', async () => {
        try {
          const authId = this.nextId++;
          const authWait = this._waitPacket(authId, timeoutMs);
          socket.write(this._packet(authId, 3, this.password));
          const reply = await authWait;
          if (reply.type !== 2) throw new Error(`rcon auth rejected (type ${reply.type})`);
          if (settled) return;
          settled = true;
          clearTimeout(timer);
          resolve();
        } catch (err) {
          if (settled) return;
          settled = true;
          clearTimeout(timer);
          reject(err);
        }
      });
    });
  }

  _packet(id, type, body) {
    // Source RCON framing: size = id(4) + type(4) + body + NUL(1).
    const payload = Buffer.concat([Buffer.from(body, 'utf8'), Buffer.from([0x00])]);
    const head = Buffer.alloc(12);
    head.writeInt32LE(8 + payload.length, 0);
    head.writeInt32LE(id, 4);
    head.writeInt32LE(type, 8);
    return Buffer.concat([head, payload]);
  }

  _waitPacket(id, timeoutMs) {
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.pending.delete(id);
        reject(new Error('rcon packet timeout'));
      }, timeoutMs);
      this.pending.set(id, (packet) => {
        clearTimeout(timer);
        resolve(packet);
      });
    });
  }

  _onData(chunk) {
    this.buffer = Buffer.concat([this.buffer, chunk]);
    for (;;) {
      if (this.buffer.length < 4) return;
      const size = this.buffer.readInt32LE(0);
      // Minimum is id(4) + type(4) + NUL(1) = 9 (empty body, e.g. auth OK).
      if (size < 9 || size > 1 << 20) {
        this.buffer = Buffer.alloc(0);
        return;
      }
      if (this.buffer.length < 4 + size) return;
      const id = this.buffer.readInt32LE(4);
      const type = this.buffer.readInt32LE(8);
      const body = this.buffer.slice(12, 4 + size - 1).toString('utf8');
      this.buffer = this.buffer.slice(4 + size);
      const handler = this.pending.get(id);
      if (handler) {
        this.pending.delete(id);
        handler({ id, type, body });
      }
    }
  }

  async command(cmd, timeoutMs = 15000) {
    const id = this.nextId++;
    const wait = this._waitPacket(id, timeoutMs);
    this.socket.write(this._packet(id, 2, cmd));
    const reply = await wait;
    return reply.body;
  }

  close() {
    if (this.socket) this.socket.destroy();
  }
}

module.exports = {
  writeVarInt,
  readVarInt,
  writeUtf,
  readUtf,
  writeBool,
  encodeBlockHit,
  encodeLegacyBlockHit,
  emptyItemStack,
  emptyCompoundTag,
  readNetworkNbt,
  NBT,
  clientHandshakeBody,
  parseServerHandshake,
  parseServerPing,
  parseServerPing15_1_5,
  parseServerPing16,
  providerIdList,
  buildBlockRequest,
  buildEntityRequest,
  buildLegacyBlockRequest,
  buildLegacyEntityRequest,
  buildLegacyBlockRequestNoProviders,
  buildLegacyEntityRequestNoProviders,
  statusPing,
  Rcon,
};

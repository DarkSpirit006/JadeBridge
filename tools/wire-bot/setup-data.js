'use strict';

// Installs the pinned Minecraft 26.4 data entry into minecraft-data's generated
// data.js map. The published minecraft-data package predates 26.4, so its static
// map has no pc/26.4 key; the pinned PrismarineJS 26.4 data (PR #1359 head,
// commit recorded by the CI run) supplies data/pc/26.4 plus dataPaths.json, and
// this module wires that entry in through lazy getters without rewriting
// node_modules files. Resolution therefore stays self-consistent: versions,
// protocol.json and registries all come from the same pinned commit.

const fs = require('fs');
const path = require('path');

function install264() {
  installPinned('26.4');
}

// Wires any pinned overlay version (26.1.2, 26.2, 26.3, 26.4, 26.4.1, ...)
// into minecraft-data's generated data.js map when the published package
// predates it. No-op when the version already resolves natively.
function installPinned(mcVersion) {
  const dataJsPath = require.resolve('minecraft-data/data.js');
  require(dataJsPath);
  const dataMap = require.cache[dataJsPath].exports;
  if (dataMap.pc[mcVersion]) {
    return;
  }
  const pkgRoot = path.dirname(dataJsPath);
  const dataPathsFile = path.join(pkgRoot, 'minecraft-data', 'data', 'dataPaths.json');
  const dataPaths = JSON.parse(fs.readFileSync(dataPathsFile, 'utf8'));
  const entry = dataPaths.pc && dataPaths.pc[mcVersion];
  if (!entry) {
    throw new Error(`pinned dataPaths.json has no pc/${mcVersion} entry; overlay the pinned data first`);
  }
  const record = {};
  for (const [group, dir] of Object.entries(entry)) {
    if (group === 'proto') {
      continue; // modern targets use protocol.json, not the legacy proto.yml
    }
    const file = path.join(pkgRoot, 'minecraft-data', 'data', dir, `${group}.json`);
    if (!fs.existsSync(file)) {
      continue; // optional group (e.g. windows) absent for this target
    }
    Object.defineProperty(record, group, {
      enumerable: true,
      configurable: false,
      get() {
        return require(file);
      },
    });
  }
  if (!Object.getOwnPropertyDescriptor(record, 'protocol')) {
    throw new Error(`pinned ${mcVersion} data is missing protocol.json`);
  }
  dataMap.pc[mcVersion] = record;
  installWireTypes();
}

// --- minecraft-protocol 26.4 native types --------------------------------
// The pinned 26.4 protocol.json declares four native types that the
// registry-published minecraft-protocol does not implement (the PrismarineJS
// doc says wire support needs a 26.4 fork of minecraft-protocol with an
// entityDeltaV2 handler). Instead of a fork, the four natives are registered
// here against the specs from the pinned 26.4-rc-1 vanilla decompile:
//   nullableVarInt   EntityDataSerializers.OPTIONAL_UNSIGNED_INT_CODEC
//                    read: v = VarInt; v === 0 ? null : v - 1
//                    write: VarInt.write((value ?? -1) + 1)
//   anonymousNbt     FriendlyByteBuf NBT: network tag = type byte + payload
//                    (no root name); type 0 (END) reads as null
//   anonOptionalNbt  same framing; type 0 byte = absent (null)
//   entityDeltaV2    ClientboundMoveEntityPacket: properties VarInt
//                    (bit0 = onGround, >>>1 = stepCount) then VecDelta:
//                    stepCount > 0 → bool startImmediately + stepCount ×
//                    (VarInt ticks + 3 × i16 BE); else 3 × i16 BE

function throwUnwritable(name) {
  return () => {
    throw new Error(`${name} is receive-only on this client; bot never writes it`);
  };
}

function installWireTypes() {
  const [readVarint, writeVarint, sizeOfVarint] = require('protodef').types.varint;
  const compilerMinecraft = require('minecraft-protocol/src/datatypes/compiler-minecraft');
  const minecraftTypes = require('minecraft-protocol/src/datatypes/minecraft');

  function readNullableVarInt(buffer, offset) {
    const r = readVarint(buffer, offset);
    if (r.error) return r;
    return { value: r.value === 0 ? null : r.value - 1, size: r.size };
  }
  function writeNullableVarInt(value, buffer, offset) {
    return writeVarint((value == null ? -1 : value) + 1, buffer, offset);
  }
  function sizeOfNullableVarInt(value) {
    return sizeOfVarint((value == null ? -1 : value) + 1, {});
  }

  // NBT names and TAG_String payloads use a uint16-BE length prefix (NBT
  // spec / DataOutput.writeUTF), not a VarInt.
  function readNbtString(buffer, offset) {
    if (offset + 2 > buffer.length) throw new Error('nbt string length past end of buffer');
    const len = buffer.readUInt16BE(offset);
    const start = offset + 2;
    const end = start + len;
    if (end > buffer.length) throw new Error('nbt string past end of buffer');
    return { value: buffer.toString('utf8', start, end), size: 2 + len };
  }

  // Network NBT payload parser: type byte + payload (no root name).
  function readTagBody(type, buffer, offset) {
    switch (type) {
      case 1: return { value: buffer.readInt8(offset), size: 1 };
      case 2: return { value: buffer.readInt16BE(offset), size: 2 };
      case 3: return { value: buffer.readInt32BE(offset), size: 4 };
      case 4: return { value: buffer.readBigInt64BE(offset), size: 8 };
      case 5: return { value: buffer.readFloatBE(offset), size: 4 };
      case 6: return { value: buffer.readDoubleBE(offset), size: 8 };
      case 7: {
        const n = buffer.readInt32BE(offset);
        const start = offset + 4;
        if (start + n > buffer.length) throw new Error('byte array past end of buffer');
        return { value: buffer.subarray(start, start + n), size: 4 + n };
      }
      case 8: {
        const s = readNbtString(buffer, offset);
        return { value: s.value, size: s.size };
      }
      case 9: {
        const elementType = buffer.readInt8(offset);
        const count = buffer.readInt32BE(offset + 1);
        let cur = offset + 5;
        const values = [];
        for (let i = 0; i < count; i++) {
          const item = readTagBody(elementType, buffer, cur);
          values.push(item.value);
          cur += item.size;
        }
        const names = {
          1: 'byte', 2: 'short', 3: 'int', 4: 'long', 5: 'float', 6: 'double',
          7: 'byteArray', 8: 'string', 9: 'list', 10: 'compound',
          11: 'intArray', 12: 'longArray',
        };
        return { value: { type: names[elementType] || 'end', value: values }, size: cur - offset };
      }
      case 10: {
        const value = {};
        let cur = offset;
        for (;;) {
          const entryType = buffer.readInt8(cur);
          cur += 1;
          if (entryType === 0) break;
          const name = readNbtString(buffer, cur);
          cur += name.size;
          const body = readTagBody(entryType, buffer, cur);
          value[name.value] = { type: entryType, value: body.value };
          cur += body.size;
        }
        return { value: { type: 'compound', value }, size: cur - offset };
      }
      case 11: {
        const count = buffer.readInt32BE(offset);
        let cur = offset + 4;
        const values = [];
        for (let i = 0; i < count; i++) { values.push(buffer.readInt32BE(cur)); cur += 4; }
        return { value: { type: 'intArray', value: values }, size: cur - offset };
      }
      case 12: {
        const count = buffer.readInt32BE(offset);
        let cur = offset + 4;
        const values = [];
        for (let i = 0; i < count; i++) { values.push(buffer.readBigInt64BE(cur)); cur += 8; }
        return { value: { type: 'longArray', value: values }, size: cur - offset };
      }
      default:
        throw new Error(`unsupported nbt tag type ${type}`);
    }
  }

  function readNetworkTag(buffer, offset) {
    const type = buffer.readInt8(offset);
    if (type === 0) return { value: null, size: 1 };
    const body = readTagBody(type, buffer, offset + 1);
    return { value: { type, payload: body.value }, size: 1 + body.size };
  }

  function readAnonOptionalNbt(buffer, offset) {
    const tag = readNetworkTag(buffer, offset);
    return { value: tag.value, size: tag.size };
  }
  function readAnonymousNbt(buffer, offset) {
    const tag = readNetworkTag(buffer, offset);
    return { value: tag.value, size: tag.size };
  }

  function readEntityDeltaV2(buffer, offset) {
    const props = readVarint(buffer, offset);
    if (props.error) throw new Error(props.error);
    let cur = offset + props.size;
    const stepCount = props.value >>> 1;
    const onGround = (props.value & 1) !== 0;
    const result = { onGround, stepCount, startImmediately: false, steps: [], linear: null };
    if (stepCount > 0) {
      result.startImmediately = buffer[cur] !== 0;
      cur += 1;
      const maxSteps = Math.floor((buffer.length - cur) / 7);
      if (stepCount > maxSteps) throw new Error(`entityDeltaV2 size ${stepCount} bigger than allowed ${maxSteps}`);
      for (let i = 0; i < stepCount; i++) {
        const ticks = readVarint(buffer, cur);
        if (ticks.error) throw new Error(ticks.error);
        cur += ticks.size;
        const xa = buffer.readInt16BE(cur);
        const ya = buffer.readInt16BE(cur + 2);
        const za = buffer.readInt16BE(cur + 4);
        cur += 6;
        result.steps.push({ ticks: ticks.value, xa, ya, za });
      }
    } else {
      result.linear = {
        xa: buffer.readInt16BE(cur),
        ya: buffer.readInt16BE(cur + 2),
        za: buffer.readInt16BE(cur + 4),
      };
      cur += 6;
    }
    return { value: result, size: cur - offset };
  }

  const natives = {
    nullableVarInt: [readNullableVarInt, writeNullableVarInt, sizeOfNullableVarInt],
    anonymousNbt: [readAnonymousNbt, throwUnwritable('anonymousNbt'), throwUnwritable('anonymousNbt')],
    anonOptionalNbt: [readAnonOptionalNbt, throwUnwritable('anonOptionalNbt'), throwUnwritable('anonOptionalNbt')],
    entityDeltaV2: [readEntityDeltaV2, throwUnwritable('entityDeltaV2'), throwUnwritable('entityDeltaV2')],
  };
  for (const [name, impl] of Object.entries(natives)) {
    compilerMinecraft.Read[name] = ['native', impl[0]];
    compilerMinecraft.Write[name] = ['native', impl[1]];
    compilerMinecraft.SizeOf[name] = ['native', impl[2]];
    minecraftTypes[name] = impl;
  }
}

module.exports = { install264, installPinned, installWireTypes };

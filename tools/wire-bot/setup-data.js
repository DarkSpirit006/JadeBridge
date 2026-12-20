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
  const dataJsPath = require.resolve('minecraft-data/data.js');
  require(dataJsPath);
  const dataMap = require.cache[dataJsPath].exports;
  if (dataMap.pc['26.4']) {
    return;
  }
  const pkgRoot = path.dirname(dataJsPath);
  const dataPathsFile = path.join(pkgRoot, 'minecraft-data', 'data', 'dataPaths.json');
  const dataPaths = JSON.parse(fs.readFileSync(dataPathsFile, 'utf8'));
  const entry = dataPaths.pc && dataPaths.pc['26.4'];
  if (!entry) {
    throw new Error('pinned dataPaths.json has no pc/26.4 entry; overlay the pinned 26.4 data first');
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
    throw new Error('pinned 26.4 data is missing protocol.json');
  }
  dataMap.pc['26.4'] = record;
}

module.exports = { install264 };

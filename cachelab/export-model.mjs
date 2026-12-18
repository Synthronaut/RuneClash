import { mkdir, readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { DiskCacheProvider } from '@abextm/cache2';
import './node_modules/osrscachereader/src/cacheReader/helpers/DataView.js';
import { ModelLoader } from './decoders.mjs';

const CACHE_DIR = 'C:/Users/Dev/Documents/RuneClash/cache';
const ASSETS_DIR = 'C:/Users/Dev/Documents/RuneClash/assets';
const MODELS_DIR = path.join(ASSETS_DIR, 'models');

const cache = new DiskCacheProvider({
  getFile: (name) => readFile(path.join(CACHE_DIR, name)),
});

const modelLoader = new ModelLoader();
modelLoader.configureForRevision(241, (await cache.getIndex(7)).revision);

async function loadModel(id) {
  const arch = await cache.getArchive(7, id);
  const data = arch?.getFile(0)?.data;
  if (!data) throw new Error(`Missing model ${id}`);
  return modelLoader.load(Uint8Array.from(data), id);
}

function hslToLinearRgb(hsl16, brightness = 0.8) {
  const h = ((hsl16 >> 10) & 0x3f) / 64 + 0.0078125;
  const s = ((hsl16 >> 7) & 0x07) / 8 + 0.0625;
  const l = (hsl16 & 0x7f) / 128;

  let r = l, g = l, b = l;
  if (s !== 0) {
    const q = l < 0.5 ? l * (1 + s) : l + s - l * s;
    const p = 2 * l - q;
    const hue2rgb = (t) => {
      if (t < 0) t += 1;
      if (t > 1) t -= 1;
      if (t < 1 / 6) return p + (q - p) * 6 * t;
      if (t < 1 / 2) return q;
      if (t < 2 / 3) return p + (q - p) * (2 / 3 - t) * 6;
      return p;
    };
    r = hue2rgb(h + 1 / 3);
    g = hue2rgb(h);
    b = hue2rgb(h - 1 / 3);
  }
  // OSRS brightness curve, then sRGB -> linear for glTF COLOR_0
  const sr = Math.pow(Math.min(1, Math.max(0, r)), brightness);
  const sg = Math.pow(Math.min(1, Math.max(0, g)), brightness);
  const sb = Math.pow(Math.min(1, Math.max(0, b)), brightness);
  const toLinear = (c) => (c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
  return [toLinear(sr), toLinear(sg), toLinear(sb)];
}

function buildRecolorMap(fromArr, toArr) {
  const map = new Map();
  if (!fromArr?.length || !toArr?.length) return map;
  for (let i = 0; i < fromArr.length; i++) {
    map.set(fromArr[i] & 0xffff, toArr[i] & 0xffff);
  }
  return map;
}

/**
 * Convert one or more OSRS Model objects into a glTF 2.0 binary (.glb) Buffer.
 */
export function modelsToGLB(models, recolorMap = new Map(), scale = 1 / 128) {
  let totalFaces = 0;
  for (const m of models) {
    totalFaces += m.faceCount || m.faceVertexIndices1?.length || 0;
  }
  if (totalFaces === 0) throw new Error('Model has 0 faces');

  const vertCount = totalFaces * 3;
  const positions = new Float32Array(vertCount * 3);
  const normals = new Float32Array(vertCount * 3);
  const colors = new Uint8Array(vertCount * 4);

  let minX = Infinity, minY = Infinity, minZ = Infinity;
  let maxX = -Infinity, maxY = -Infinity, maxZ = -Infinity;

  let vOut = 0;
  for (const m of models) {
    const vx = m.vertexPositionsX;
    const vy = m.vertexPositionsY;
    const vz = m.vertexPositionsZ;
    const i1 = m.faceVertexIndices1;
    const i2 = m.faceVertexIndices2;
    const i3 = m.faceVertexIndices3;
    const fc = m.faceColors;
    const fa = m.faceAlphas;
    const count = m.faceCount || i1.length;

    for (let f = 0; f < count; f++) {
      const a = i1[f], b = i2[f], c = i3[f];
      const ax = vx[a] * scale, ay = -vy[a] * scale, az = -vz[a] * scale;
      const bx = vx[b] * scale, by = -vy[b] * scale, bz = -vz[b] * scale;
      const cx = vx[c] * scale, cy = -vy[c] * scale, cz = -vz[c] * scale;

      // Flat normal
      const ux = bx - ax, uy = by - ay, uz = bz - az;
      const wx = cx - ax, wy = cy - ay, wz = cz - az;
      let nx = uy * wz - uz * wy;
      let ny = uz * wx - ux * wz;
      let nz = ux * wy - uy * wx;
      const nLen = Math.hypot(nx, ny, nz) || 1;
      nx /= nLen; ny /= nLen; nz /= nLen;

      const rawColor = (fc?.[f] ?? 0) & 0xffff;
      const mapped = recolorMap.get(rawColor) ?? rawColor;
      const [lr, lg, lb] = hslToLinearRgb(mapped);
      const r8 = Math.round(lr * 255);
      const g8 = Math.round(lg * 255);
      const b8 = Math.round(lb * 255);
      const alpha = fa ? 255 - (fa[f] & 0xff) : 255;

      const pts = [
        [ax, ay, az],
        [bx, by, bz],
        [cx, cy, cz],
      ];
      for (const [px, py, pz] of pts) {
        const pOff = vOut * 3;
        positions[pOff] = px;
        positions[pOff + 1] = py;
        positions[pOff + 2] = pz;
        normals[pOff] = nx;
        normals[pOff + 1] = ny;
        normals[pOff + 2] = nz;

        const cOff = vOut * 4;
        colors[cOff] = r8;
        colors[cOff + 1] = g8;
        colors[cOff + 2] = b8;
        colors[cOff + 3] = alpha;

        if (px < minX) minX = px; if (px > maxX) maxX = px;
        if (py < minY) minY = py; if (py > maxY) maxY = py;
        if (pz < minZ) minZ = pz; if (pz > maxZ) maxZ = pz;
        vOut++;
      }
    }
  }

  const posBuf = Buffer.from(positions.buffer);
  const normBuf = Buffer.from(normals.buffer);
  const colBuf = Buffer.from(colors.buffer);
  const binLen = posBuf.length + normBuf.length + colBuf.length;
  const binPad = (4 - (binLen % 4)) % 4;
  const binChunk = Buffer.concat([posBuf, normBuf, colBuf, Buffer.alloc(binPad)]);

  const gltf = {
    asset: { version: '2.0', generator: 'RuneClash CacheLab' },
    scene: 0,
    scenes: [{ nodes: [0] }],
    nodes: [{ mesh: 0 }],
    meshes: [{
      primitives: [{
        attributes: { POSITION: 0, NORMAL: 1, COLOR_0: 2 },
        material: 0,
      }],
    }],
    materials: [{
      pbrMetallicRoughness: { metallicFactor: 0.05, roughnessFactor: 0.85 },
      doubleSided: true,
    }],
    buffers: [{ byteLength: binLen }],
    bufferViews: [
      { buffer: 0, byteOffset: 0, byteLength: posBuf.length, target: 34962 },
      { buffer: 0, byteOffset: posBuf.length, byteLength: normBuf.length, target: 34962 },
      { buffer: 0, byteOffset: posBuf.length + normBuf.length, byteLength: colBuf.length, target: 34962 },
    ],
    accessors: [
      { bufferView: 0, componentType: 5126, count: vertCount, type: 'VEC3', min: [minX, minY, minZ], max: [maxX, maxY, maxZ] },
      { bufferView: 1, componentType: 5126, count: vertCount, type: 'VEC3' },
      { bufferView: 2, componentType: 5121, normalized: true, count: vertCount, type: 'VEC4' },
    ],
  };

  const jsonRaw = Buffer.from(JSON.stringify(gltf), 'utf8');
  const jsonPad = (4 - (jsonRaw.length % 4)) % 4;
  const jsonChunk = Buffer.concat([jsonRaw, Buffer.alloc(jsonPad, 0x20)]);

  const totalLen = 12 + 8 + jsonChunk.length + 8 + binChunk.length;
  const out = Buffer.allocUnsafe(totalLen);
  out.writeUInt32LE(0x46546c67, 0); // 'glTF'
  out.writeUInt32LE(2, 4);
  out.writeUInt32LE(totalLen, 8);

  out.writeUInt32LE(jsonChunk.length, 12);
  out.writeUInt32LE(0x4e4f534a, 16); // 'JSON'
  jsonChunk.copy(out, 20);

  const binHeaderOff = 20 + jsonChunk.length;
  out.writeUInt32LE(binChunk.length, binHeaderOff);
  out.writeUInt32LE(0x004e4942, binHeaderOff + 4); // 'BIN\0'
  binChunk.copy(out, binHeaderOff + 8);

  return out;
}

async function loadJSON(file) {
  return JSON.parse(await readFile(path.join(ASSETS_DIR, 'data', file), 'utf8'));
}

async function exportItem(item, outDir) {
  const rec = buildRecolorMap(item.recolorFrom, item.recolorTo);
  const exported = [];
  if (item.inventoryModel > 0) {
    const m = await loadModel(item.inventoryModel);
    const p = path.join(outDir, `item_${item.id}_inv.glb`);
    await writeFile(p, modelsToGLB([m], rec));
    exported.push(p);
  }
  const maleIds = [item.maleModel, item.maleModel1, item.maleModel2].filter((x) => x > 0);
  if (maleIds.length) {
    const ms = await Promise.all(maleIds.map(loadModel));
    const p = path.join(outDir, `item_${item.id}_male.glb`);
    await writeFile(p, modelsToGLB(ms, rec));
    exported.push(p);
  }
  return exported;
}

async function exportNPC(npc, outDir) {
  const ids = (npc.models || []).filter((x) => x > 0);
  if (!ids.length) return null;
  const ms = await Promise.all(ids.map(loadModel));
  const rec = buildRecolorMap(npc.recolorFrom, npc.recolorTo);
  const p = path.join(outDir, `npc_${npc.id}.glb`);
  await writeFile(p, modelsToGLB(ms, rec));
  return p;
}

async function exportObj(obj, outDir) {
  const ids = (obj.models || []).map((x) => x.model).filter((x) => x > 0);
  if (!ids.length) return null;
  const ms = await Promise.all(ids.map(loadModel));
  const rec = buildRecolorMap(obj.recolorFrom, obj.recolorTo);
  const p = path.join(outDir, `obj_${obj.id}.glb`);
  await writeFile(p, modelsToGLB(ms, rec));
  return p;
}

async function exportKit(kit, outDir) {
  const ids = (kit.models || []).filter((x) => x > 0);
  if (!ids.length) return null;
  const ms = await Promise.all(ids.map(loadModel));
  const rec = buildRecolorMap(kit.recolorToFind, kit.recolorToReplace);
  const p = path.join(outDir, `kit_${kit.id}.glb`);
  await writeFile(p, modelsToGLB(ms, rec));
  return p;
}

// CLI handling
const args = process.argv.slice(2);
if (args[0] === '--model') {
  const id = Number(args[1]);
  await mkdir(MODELS_DIR, { recursive: true });
  const m = await loadModel(id);
  const p = path.join(MODELS_DIR, `model_${id}.glb`);
  await writeFile(p, modelsToGLB([m]));
  console.log('Exported', p);
} else if (args[0] === '--item') {
  const id = Number(args[1]);
  const items = await loadJSON('items.json');
  const item = items.find((x) => x.id === id);
  if (!item) throw new Error(`Item ${id} not found`);
  const dir = path.join(MODELS_DIR, 'items');
  await mkdir(dir, { recursive: true });
  console.log('Exported', await exportItem(item, dir));
} else if (args[0] === '--npc') {
  const id = Number(args[1]);
  const npcs = await loadJSON('npcs.json');
  const npc = npcs.find((x) => x.id === id);
  if (!npc) throw new Error(`NPC ${id} not found`);
  const dir = path.join(MODELS_DIR, 'npcs');
  await mkdir(dir, { recursive: true });
  console.log('Exported', await exportNPC(npc, dir));
} else if (args[0] === '--obj') {
  const id = Number(args[1]);
  const objs = await loadJSON('objects.json');
  const obj = objs.find((x) => x.id === id);
  if (!obj) throw new Error(`Object ${id} not found`);
  const dir = path.join(MODELS_DIR, 'objects');
  await mkdir(dir, { recursive: true });
  console.log('Exported', await exportObj(obj, dir));
} else if (args[0] === '--starter') {
  const itemsDir = path.join(MODELS_DIR, 'items');
  const npcsDir = path.join(MODELS_DIR, 'npcs');
  const objsDir = path.join(MODELS_DIR, 'objects');
  const kitsDir = path.join(MODELS_DIR, 'kits');
  await Promise.all([
    mkdir(itemsDir, { recursive: true }),
    mkdir(npcsDir, { recursive: true }),
    mkdir(objsDir, { recursive: true }),
    mkdir(kitsDir, { recursive: true }),
  ]);

  const [items, npcs, objs, kits] = await Promise.all([
    loadJSON('items.json'),
    loadJSON('npcs.json'),
    loadJSON('objects.json'),
    loadJSON('kits.json'),
  ]);

  const itemMap = new Map(items.map((x) => [x.id, x]));
  const npcMap = new Map(npcs.map((x) => [x.id, x]));
  const objMap = new Map(objs.map((x) => [x.id, x]));

  // Iconic OSRS weapons, armor, food, logs, runes
  const starterItems = [
    1163, 1127, 1079, 1201, 4587, 4151, 2497, 861, 1381, 10551, 385,
    1333, 1215, 5698, 4718, 4720, 4722, 4716, 6585, 6570, 1511, 1521, 1515, 1513,
  ];
  let count = 0;
  for (const id of starterItems) {
    const it = itemMap.get(id);
    if (it) {
      const res = await exportItem(it, itemsDir);
      count += res.length;
    }
  }

  // Iconic NPCs (Goblin, Guard, Giant spider, Lesser demon, Dragon, TzTok-Jad, Man, Woman)
  for (const id of [3028, 3094, 3017, 2005, 265, 3127, 3078, 3083]) {
    const n = npcMap.get(id);
    if (n && (await exportNPC(n, npcsDir))) count++;
  }

  // Iconic scenery (Tree, Oak, Yew, Magic tree, Rocks, Furnace, Anvil, Bank booth)
  for (const id of [1276, 10820, 10822, 10834, 11360, 11364, 2097, 24009, 10583]) {
    const o = objMap.get(id);
    if (o && (await exportObj(o, objsDir))) count++;
  }

  // Player body kits (first 24 selectable kits)
  for (const k of kits.filter((x) => !x.nonSelectable).slice(0, 24)) {
    if (await exportKit(k, kitsDir)) count++;
  }

  console.log(`Starter pack exported: ${count} GLB files in ${MODELS_DIR}`);
} else if (args[0] === '--all-models') {
  const rawDir = path.join(MODELS_DIR, 'raw');
  await mkdir(rawDir, { recursive: true });
  const ids = await cache.getArchives(7);
  let ok = 0, err = 0;
  for (let i = 0; i < ids.length; i++) {
    try {
      const m = await loadModel(ids[i]);
      await writeFile(path.join(rawDir, `${ids[i]}.glb`), modelsToGLB([m]));
      ok++;
    } catch {
      err++;
    }
    if ((i + 1) % 2500 === 0) console.log(`Models progress: ${i + 1}/${ids.length}`);
  }
  console.log(`Exported ${ok} GLB models (${err} skipped).`);
} else {
  console.log('Usage: node export-model.mjs [--starter | --model <id> | --item <id> | --npc <id> | --obj <id> | --all-models]');
}

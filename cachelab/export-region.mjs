import { mkdir, readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { DiskCacheProvider } from '@abextm/cache2';
import './node_modules/osrscachereader/src/cacheReader/helpers/DataView.js';
import { ModelLoader } from './decoders.mjs';
import { modelsToGLB } from './export-model.mjs';

const CACHE_DIR = 'C:/Users/Dev/Documents/RuneClash/cache';
const ASSETS_DIR = 'C:/Users/Dev/Documents/RuneClash/assets';
const OUT_DIR = 'C:/Users/Dev/Documents/RuneClash/game/assets/models/castlewars';

await mkdir(OUT_DIR, { recursive: true });

const cache = new DiskCacheProvider({
  getFile: (name) => readFile(path.join(CACHE_DIR, name)),
});
const modelLoader = new ModelLoader();
modelLoader.configureForRevision(241, (await cache.getIndex(7)).revision);

async function loadModel(id) {
  const arch = await cache.getArchive(7, id);
  const data = arch?.getFile(0)?.data;
  if (!data) return null;
  return modelLoader.load(Uint8Array.from(data), id);
}

const mapJson = JSON.parse(await readFile(path.join(ASSETS_DIR, 'maps', '37_48.json'), 'utf8'));
const objs = JSON.parse(await readFile(path.join(ASSETS_DIR, 'data', 'objects.json'), 'utf8'));
const objMap = new Map(objs.map((o) => [o.id, o]));

const pairs = new Map();
for (const [id, lx, ly, plane, type, orient] of mapJson.locations) {
  const key = `${id}_${type}`;
  if (!pairs.has(key)) pairs.set(key, { id, type });
}

const meta = {};
let exported = 0, skipped = 0;

for (const [key, { id, type }] of pairs.entries()) {
  const obj = objMap.get(id);
  if (!obj?.models?.length) { skipped++; continue; }

  // Match exact OSRS shape/type if present, else fallback to shape 10 or all
  let matched = obj.models.filter((m) => m.shape === type);
  if (!matched.length) matched = obj.models.filter((m) => m.shape === 10);
  if (!matched.length) matched = obj.models;

  const loaded = (await Promise.all(matched.map((m) => loadModel(m.model)))).filter(Boolean);
  if (!loaded.length) { skipped++; continue; }

  const rec = new Map();
  if (obj.recolorFrom?.length && obj.recolorTo?.length) {
    for (let i = 0; i < obj.recolorFrom.length; i++) {
      rec.set(obj.recolorFrom[i] & 0xffff, obj.recolorTo[i] & 0xffff);
    }
  }

  try {
    const glb = modelsToGLB(loaded, rec);
    await writeFile(path.join(OUT_DIR, `obj_${key}.glb`), glb);
    meta[id] = {
      name: obj.name || '',
      width: obj.width || 1,
      length: obj.length || 1,
      clipType: obj.clipType ?? 2,
      scaleX: (obj.modelSizeX ?? 128) / 128,
      scaleY: (obj.modelSizeHeight ?? 128) / 128,
      scaleZ: (obj.modelSizeY ?? 128) / 128,
    };
    exported++;
  } catch {
    skipped++;
  }
}

await writeFile(path.join(OUT_DIR, 'cw_objects.json'), JSON.stringify(meta));
console.log(`Castle Wars export complete: ${exported} GLBs exported, ${skipped} skipped.`);

import { mkdir, readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import {
  Animation,
  DiskCacheProvider,
  Item,
  NPC,
  Obj,
  Sprites,
  Underlay,
} from '@abextm/cache2';
import './node_modules/osrscachereader/src/cacheReader/helpers/DataView.js';
import {
  KitLoader,
  MapLoader,
  OverlayLoader,
  SpotAnimLoader,
  TextureLoader,
} from './decoders.mjs';
import { encodePNG } from './png.mjs';

if (typeof globalThis.ImageData === 'undefined') {
  globalThis.ImageData = class ImageData {
    constructor(data, width, height) {
      this.data = data;
      this.width = width;
      this.height = height;
    }
  };
}

const CACHE_DIR = 'C:/Users/Dev/Documents/RuneClash/cache';
const OUT_DIR = 'C:/Users/Dev/Documents/RuneClash/assets';
const DATA_DIR = path.join(OUT_DIR, 'data');
const SPRITES_DIR = path.join(OUT_DIR, 'sprites');
const MAPS_DIR = path.join(OUT_DIR, 'maps');

await Promise.all([
  mkdir(DATA_DIR, { recursive: true }),
  mkdir(SPRITES_DIR, { recursive: true }),
  mkdir(MAPS_DIR, { recursive: true }),
]);

const cache = new DiskCacheProvider({
  getFile: (name) => readFile(path.join(CACHE_DIR, name)),
});

function serializeValue(val) {
  if (val instanceof Map) {
    const obj = {};
    for (const [k, v] of val.entries()) obj[k] = serializeValue(v);
    return obj;
  }
  if (Array.isArray(val)) return val.map(serializeValue);
  if (ArrayBuffer.isView(val)) return Array.from(val);
  if (val && typeof val === 'object') {
    const obj = {};
    for (const [k, v] of Object.entries(val)) {
      if (v !== undefined) obj[k] = serializeValue(v);
    }
    return obj;
  }
  return val;
}

function decodeKit(bytes, id) {
  const base = new KitLoader();
  const def = {
    id,
    bodyPartId: -1,
    models: [],
    chatheadModels: [-1, -1, -1, -1, -1],
    nonSelectable: false,
    recolorToFind: undefined,
    recolorToReplace: undefined,
    retextureToFind: undefined,
    retextureToReplace: undefined,
  };
  const dv = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  while (true) {
    const opcode = dv.readUint8();
    if (opcode === 0) break;
    if (opcode === 5) {
      const len = dv.readUint8();
      def.models = [];
      for (let i = 0; i < len; i++) def.models.push(dv.readInt32());
    } else if (opcode >= 70 && opcode <= 74) {
      def.chatheadModels[opcode - 70] = dv.readInt32();
    } else {
      base.handleOpcode(def, opcode, dv);
    }
  }
  return def;
}

async function dumpConfigArchive(indexId, archiveId, decodeFn) {
  const arch = await cache.getArchive(indexId, archiveId);
  const out = [];
  for (const id of arch.files.keys()) {
    const f = arch.getFile(id);
    if (!f?.data?.length) continue;
    const bytes = Uint8Array.from(f.data);
    out.push(await decodeFn(bytes, id));
  }
  return out;
}

if (process.argv.includes('--textures-only')) {
  const loader = new TextureLoader();
  const textures = await dumpConfigArchive(9, 0, (b, id) =>
    loader.load(b, id, null, { loadSprites: false }));
  if (!textures.length || textures.some(t => !t.fileIds?.length)) throw Error('Texture index incomplete');
  await writeFile(path.join(DATA_DIR, 'textures.json'), JSON.stringify(textures));
  console.log('Resolved texture definitions:', textures.length);
  process.exit(0);
}

console.log('1/5 Decoding core configs (items, npcs, objects, animations, underlays)...');
const [items, npcs, objs, anims, underlays] = await Promise.all([
  Item.all(cache),
  NPC.all(cache),
  Obj.all(cache),
  Animation.all(cache),
  Underlay.all(cache),
]);

await Promise.all([
  writeFile(path.join(DATA_DIR, 'items.json'), JSON.stringify(items.map(serializeValue))),
  writeFile(path.join(DATA_DIR, 'npcs.json'), JSON.stringify(npcs.map(serializeValue))),
  writeFile(path.join(DATA_DIR, 'objects.json'), JSON.stringify(objs.map(serializeValue))),
  writeFile(path.join(DATA_DIR, 'animations.json'), JSON.stringify(anims.map(serializeValue))),
  writeFile(path.join(DATA_DIR, 'underlays.json'), JSON.stringify(underlays.map(serializeValue))),
]);
console.log(`   Saved ${items.length} items, ${npcs.length} npcs, ${objs.length} objects, ${anims.length} animations, ${underlays.length} underlays.`);

console.log('2/5 Decoding kits, overlays, spotanims, textures...');
const overlayLoader = new OverlayLoader();
const spotAnimLoader = new SpotAnimLoader();
const textureLoader = new TextureLoader();

const [kits, overlays, spotanims, textures] = await Promise.all([
  dumpConfigArchive(2, 3, decodeKit),
  dumpConfigArchive(2, 4, (b, id) => overlayLoader.load(b, id)),
  dumpConfigArchive(2, 13, (b, id) => spotAnimLoader.load(b, id)),
  dumpConfigArchive(9, 0, (b, id) => textureLoader.load(b, id, null, { loadSprites: false })),
]);

await Promise.all([
  writeFile(path.join(DATA_DIR, 'kits.json'), JSON.stringify(kits)),
  writeFile(path.join(DATA_DIR, 'overlays.json'), JSON.stringify(overlays)),
  writeFile(path.join(DATA_DIR, 'spotanims.json'), JSON.stringify(spotanims)),
  writeFile(path.join(DATA_DIR, 'textures.json'), JSON.stringify(textures)),
]);
console.log(`   Saved ${kits.length} kits, ${overlays.length} overlays, ${spotanims.length} spotanims, ${textures.length} textures.`);

console.log('3/5 Decoding sprites to PNG...');
const spriteIds = await cache.getArchives(8);
const spriteIndex = [];
let spriteFilesWritten = 0;
let spriteErrors = 0;

for (let i = 0; i < spriteIds.length; i++) {
  const id = spriteIds[i];
  try {
    const sp = await Sprites.load(cache, id);
    if (!sp?.sprites?.length) continue;
    const frames = [];
    for (let fIdx = 0; fIdx < sp.sprites.length; fIdx++) {
      const s = sp.sprites[fIdx];
      const img = s.asImageData();
      const fileName = sp.sprites.length === 1 ? `${id}.png` : `${id}_${fIdx}.png`;
      await writeFile(path.join(SPRITES_DIR, fileName), encodePNG(img.width, img.height, img.data));
      frames.push({ file: fileName, width: img.width, height: img.height });
      spriteFilesWritten++;
    }
    spriteIndex.push({ id, width: sp.width, height: sp.height, frames });
  } catch {
    spriteErrors++;
  }
  if ((i + 1) % 2000 === 0) {
    console.log(`   Sprites progress: ${i + 1}/${spriteIds.length}`);
  }
}
await writeFile(path.join(DATA_DIR, 'sprites.json'), JSON.stringify(spriteIndex));
console.log(`   Saved ${spriteFilesWritten} sprite PNGs (${spriteErrors} skipped).`);

console.log('4/5 Decoding map regions...');
const mapIds = await cache.getArchives(5);
const mapLoader = new MapLoader();
const mapsIndex = [];
let mapErrors = 0;

for (let i = 0; i < mapIds.length; i++) {
  const regionId = mapIds[i];
  const regionX = regionId >> 8;
  const regionY = regionId & 0xff;
  try {
    const arch = await cache.getArchive(5, regionId);
    const mFile = arch?.getFile(0)?.data;
    const lFile = arch?.getFile(1)?.data;
    if (!mFile?.length) continue;

    const mapDef = mapLoader.loadMapDef(Uint8Array.from(mFile), regionId, regionX, regionY);
    const planes = [];
    for (let z = 0; z < 4; z++) {
      const heights = new Array(4096);
      const underlays = new Array(4096);
      const overlays = new Array(4096);
      const overlayPaths = new Array(4096);
      const overlayRotations = new Array(4096);
      const settings = new Array(4096);
      let hasData = false;
      for (let x = 0; x < 64; x++) {
        for (let y = 0; y < 64; y++) {
          const idx = x * 64 + y;
          const t = mapDef.tiles[z][x][y];
          heights[idx] = t.height ?? 0;
          underlays[idx] = t.underlayId ?? 0;
          overlays[idx] = t.overlayId ?? 0;
          overlayPaths[idx] = t.overlayPath ?? 0;
          overlayRotations[idx] = t.overlayRotation ?? 0;
          settings[idx] = t.settings ?? 0;
          if (t.height || t.underlayId || t.overlayId || t.settings) hasData = true;
        }
      }
      planes.push(hasData ? { heights, underlays, overlays, overlayPaths, overlayRotations, settings } : null);
    }

    let locations = [];
    if (lFile?.length) {
      const locDef = mapLoader.loadLocationDef(Uint8Array.from(lFile), regionId, regionX, regionY);
      locations = locDef.locations.map((l) => [
        l.id,
        l.position.localX,
        l.position.localY,
        l.position.height,
        l.type,
        l.orientation,
      ]);
    }

    const fileName = `${regionX}_${regionY}.json`;
    await writeFile(
      path.join(MAPS_DIR, fileName),
      JSON.stringify({ id: regionId, regionX, regionY, planes, locations })
    );
    mapsIndex.push({ id: regionId, regionX, regionY, file: fileName, locationCount: locations.length });
  } catch {
    mapErrors++;
  }
  if ((i + 1) % 500 === 0) {
    console.log(`   Maps progress: ${i + 1}/${mapIds.length}`);
  }
}
await writeFile(path.join(DATA_DIR, 'maps_index.json'), JSON.stringify(mapsIndex));
console.log(`   Saved ${mapsIndex.length} map regions (${mapErrors} skipped).`);
console.log('5/5 Done!');

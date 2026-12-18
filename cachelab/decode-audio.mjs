import { mkdir, readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { DiskCacheProvider } from '@abextm/cache2';
import './node_modules/osrscachereader/src/cacheReader/helpers/DataView.js';
const MusicTrackLoader = (await import('./node_modules/osrscachereader/src/cacheReader/loaders/MusicTrackLoader.js')).default;

const CACHE_DIR = 'C:/Users/Dev/Documents/RuneClash/cache';
const OUT_DIR = 'C:/Users/Dev/Documents/RuneClash/assets';
const MUSIC_DIR = path.join(OUT_DIR, 'audio', 'music');
const JINGLES_DIR = path.join(OUT_DIR, 'audio', 'jingles');
const SFX_DIR = path.join(OUT_DIR, 'audio', 'sfx');

await Promise.all([
  mkdir(MUSIC_DIR, { recursive: true }),
  mkdir(JINGLES_DIR, { recursive: true }),
  mkdir(SFX_DIR, { recursive: true }),
]);

const cache = new DiskCacheProvider({
  getFile: (name) => readFile(path.join(CACHE_DIR, name)),
});

import {decodeSoundEffectToWav} from './sound.mjs'
const musicLoader = new MusicTrackLoader();

console.log('1/3 Decoding Music Tracks (Index 6) to .mid...');
const musicIds = await cache.getArchives(6);
let musicOk = 0, musicErr = 0;
for (const id of musicIds) {
  try {
    const a = await cache.getArchive(6, id);
    const data = a?.getFile(0)?.data;
    if (!data?.length) continue;
    const track = musicLoader.load(Uint8Array.from(data), id);
    if (track?.midi?.length) {
      await writeFile(path.join(MUSIC_DIR, `${id}.mid`), track.midi);
      musicOk++;
    }
  } catch {
    musicErr++;
  }
}
console.log(`   Saved ${musicOk} music MIDI files (${musicErr} skipped).`);

console.log('2/3 Decoding Jingles (Index 11) to .mid...');
const jingleIds = await cache.getArchives(11);
let jingleOk = 0, jingleErr = 0;
for (const id of jingleIds) {
  try {
    const a = await cache.getArchive(11, id);
    const data = a?.getFile(0)?.data;
    if (!data?.length) continue;
    const track = musicLoader.load(Uint8Array.from(data), id);
    if (track?.midi?.length) {
      await writeFile(path.join(JINGLES_DIR, `${id}.mid`), track.midi);
      jingleOk++;
    }
  } catch {
    jingleErr++;
  }
}
console.log(`   Saved ${jingleOk} jingle MIDI files (${jingleErr} skipped).`);

console.log('3/3 Decoding Sound Effects (Index 4) to .wav...');
const sfxIds = await cache.getArchives(4);
let sfxOk = 0, sfxErr = 0;
for (let i = 0; i < sfxIds.length; i++) {
  const id = sfxIds[i];
  try {
    const a = await cache.getArchive(4, id);
    const data = a?.getFile(0)?.data;
    if (!data?.length) continue;
    const wav = decodeSoundEffectToWav(Uint8Array.from(data));
    if (wav) {
      await writeFile(path.join(SFX_DIR, `${id}.wav`), wav);
      sfxOk++;
    }
  } catch {
    sfxErr++;
  }
  if ((i + 1) % 3000 === 0) console.log(`   SFX progress: ${i + 1}/${sfxIds.length}`);
}
console.log(`   Saved ${sfxOk} SFX WAV files (${sfxErr} skipped).`);

await writeFile(
  path.join(OUT_DIR, 'data', 'audio_index.json'),
  JSON.stringify({ musicCount: musicOk, jingleCount: jingleOk, sfxCount: sfxOk, musicIds, jingleIds, sfxIds })
);
console.log('Audio decode complete!');

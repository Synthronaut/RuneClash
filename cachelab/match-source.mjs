import {DiskCacheProvider} from '@abextm/cache2'
import {readFile,readdir} from 'node:fs/promises'
import {homedir} from 'node:os'
import {join} from 'node:path'
import {unzipSync} from 'fflate'
const downloads=join(homedir(),'Downloads')
const next=(await readdir(downloads).catch(()=>[])).find(n=>/^cache-oldschool-live-en-b243-.*openrs2#2796( \(\d+\))?\.zip$/i.test(n))
const zip=process.argv[2]||(next?join(downloads,next):null)
const files=zip?unzipSync(await readFile(zip),{filter:f=>/^cache\/main_file_cache\.(dat2|idx\d+)$/.test(f.name)&&f.originalSize<330000000}):null
export const cache=new DiskCacheProvider({getFile:async n=>files?files['cache/'+n]:readFile(new URL('../cache/'+n,import.meta.url))})
const revision=(await cache.getIndex(0)).revision
export const build=revision===1796716980?243:revision===1792425362?241:null
if(!build)throw Error('Unrecognized cache revision '+revision)
console.log('Local OSRS build',build)

import {readFileSync} from 'node:fs'
import {unzipSync} from 'fflate'
import {DiskCacheProvider,Item,Obj,NPC,Animation,Sprites} from '@abextm/cache2'
import './node_modules/osrscachereader/src/cacheReader/helpers/DataView.js'
import {ModelLoader} from './decoders.mjs'
export {Item,Obj,NPC,Animation,Sprites}
const files=unzipSync(readFileSync(process.argv[2]),{filter:f=>/^cache\/main_file_cache\.(dat2|idx\d+)$/.test(f.name)&&f.originalSize<320000000})
export const cache=new DiskCacheProvider({getFile:async name=>files['cache/'+name]})
export async function bytes(index,archive,id=0){
 const a=await cache.getArchive(index,archive)
 const data=a?.getFile(id)?.data
 if(!data)throw Error('Missing '+[index,archive,id].join('/'))
 return Uint8Array.from(data)
}
const loader=new ModelLoader()
loader.configureForRevision(241,(await cache.getIndex(7)).revision)
export async function model(id){return loader.load(await bytes(7,id),id)}

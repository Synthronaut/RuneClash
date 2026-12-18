// Small reproducible Godot test set. No remote assets or game client required.
import {readFile,copyFile,writeFile,mkdir} from 'node:fs/promises'
import {DiskCacheProvider,Animation,Item,Obj} from '@abextm/cache2'
import './node_modules/osrscachereader/src/cacheReader/helpers/DataView.js'
import {ModelLoader,FramesLoader,FramemapLoader} from './decoders.mjs'
const path=p=>new URL('../'+p,import.meta.url)
const out='game/assets/preview/'
await mkdir(path(out),{recursive:true})
const cache=new DiskCacheProvider({getFile:n=>readFile(path('cache/'+n))})
const loader=new ModelLoader()
loader.configureForRevision(241,(await cache.getIndex(7)).revision)
async function bytes(index,group,file=0){
 const d=(await cache.getArchive(index,group))?.getFile(file)?.data
 if(!d)throw Error('Missing file '+[index,group,file])
 return Uint8Array.from(d)
}
const frameCache=new Map(),skeletonCache=new Map()
async function frames(seq){
 const a=await Animation.load(cache,seq)
 const frames=[]
 for(const [group,id] of a.frameIDs){
  const k=group+'/'+id
  if(!frameCache.has(k)){
   const frame=await new FramesLoader().load(await bytes(0,group,id),id,{
    async getFile(idx,num){
     if(!skeletonCache.has(num))skeletonCache.set(num,new FramemapLoader().load(await bytes(1,num),num))
     return {def:skeletonCache.get(num)}
    }
   },{})
   frameCache.set(k,frame)
  }
  frames.push(frameCache.get(k))
 }
 return {frames,ms:a.frameLengths.map(n=>20*n)}
}
const human=await Promise.all([808,819,824].map(frames))
const greataxe=await Promise.all([2065,2064,11466].map(frames))
const textures=JSON.parse(await readFile(path('assets/data/textures.json')))
const textureSet=new Set([129,2])
const round=n=>Math.round(n*10000)/10000
async function bake(name,items,object=null){
 const body={vertexGroups:[],vertexPositionsX:[],vertexPositionsY:[],vertexPositionsZ:[]}
 const surfaces=new Map()
 const defs=object?[await Obj.load(cache,object)]:await Promise.all(items.map(i=>Item.load(cache,i)))
 let anim
 for(const d of defs){
  const ids=object?d.models.map(t=>t.model):[d.maleModel,d.maleModel1,d.maleModel2].filter(i=>i>0)
  const palette=new Map((d.recolorFrom??[]).map((f,i)=>[f&65535,d.recolorTo[i]&65535]))
  for(const id of ids){
   const m=loader.load(await bytes(7,id),id)
   anim=m
   const base=body.vertexPositionsX.length
   for(const axis of ['X','Y','Z'])body['vertexPositions'+axis].push(...m['vertexPositions'+axis])
   m.vertexGroups.forEach((g,i)=>{(body.vertexGroups[i]??=[]).push(...g.map(j=>base+j))})
   for(let f=0;f<m.faceCount;f++){
    if((m.faceAlphas?.[f]&255)>240)continue
    const tex=m.faceTextures?.[f]??-1
    if(tex>=0)textureSet.add(tex)
    if(!surfaces.has(tex))surfaces.set(tex,{tex,indices:[],colors:[],uv:[]})
    const s=surfaces.get(tex)
    const col=m.faceColors[f]&65535
    s.colors.push(palette.get(col)??col)
    for(const k of [0,1,2]){
     s.indices.push(base+m['faceVertexIndices'+(1+k)][f])
     if(tex>=0)s.uv.push(round(m.faceTextureUCoordinates[f]?.[k]??0),round(m.faceTextureVCoordinates[f]?.[k]??0))
    }
   }
  }
 }
 const poses=[]
 if(object){
  poses.push({ms:[1],points:[body.vertexPositionsX.flatMap((x,i)=>[x,-body.vertexPositionsY[i],-body.vertexPositionsZ[i]])]})
 }else{
  for(const clip of (name==='dharok'?greataxe:human)){
   const points=clip.frames.map(f=>anim.loadFrame(body,f,false).vertices.flat().map(Math.round))
   poses.push({ms:clip.ms,points})
  }
 }
 for(const pose of poses)for(const frame of pose.points){
  if(frame.length!==body.vertexPositionsX.length*3||!frame.every(Number.isFinite))throw Error('Bad pose '+name)
 }
 const data={names:defs.map(d=>d.name),ids:defs.map(d=>d.id),surfaces:[...surfaces.values()],poses}
 await writeFile(path(out+name+'.json'),JSON.stringify(data))
 console.log(name,body.vertexPositionsX.length,'vertices',poses.map(p=>p.ms.length),'frames')
}
await bake('rune',[1163,1127,1079,7462,11840,6570,6585,4587,1201])
await bake('armadyl',[11826,11828,11830,7462,2577,10499,6585,861])
await bake('dharok',[4716,4720,4722,7462,11840,6570,6585,4718])
for(const id of [1276,10820,10822,10834,11360,11364,2097,24009,10583])await bake('obj'+id,[],id)
for(const id of textureSet){
 const tex=textures.find(t=>t.id===id)
 if(!tex?.fileIds?.length)throw Error('Missing texture '+id)
 await copyFile(path('assets/sprites/'+tex.fileIds[0]+'.png'),path(out+'tex'+id+'.png'))
}
console.log('Textures',...textureSet)

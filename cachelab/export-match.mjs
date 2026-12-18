// Small reproducible Godot test set. No remote assets or game client required.
import {readFile,copyFile,writeFile,mkdir} from 'node:fs/promises'
import {Animation,Item,Obj,NPC,Sprites} from '@abextm/cache2'
import {cache,build} from './match-source.mjs'
import {hud,sprite} from './match-ui.mjs'
import {TextureLoader} from './decoders.mjs'
import {encodePNG} from './png.mjs'
import './node_modules/osrscachereader/src/cacheReader/helpers/DataView.js'
import {ModelLoader,FramesLoader,FramemapLoader} from './decoders.mjs'
const path=p=>new URL('../'+p,import.meta.url)
const out=process.env.RUNECLASH_STAGE?'cachelab/stage/':'game/assets/preview/'
await mkdir(path(out),{recursive:true})
const loader=new ModelLoader()
loader.configureForRevision(build,(await cache.getIndex(7)).revision)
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
const greataxe=await Promise.all([2065,2064,11466,2066].map(frames))
const textureSet=new Set([129,2,1,0,3,4,5,6,8,60,195,39])
const round=n=>Math.round(n*10000)/10000
async function bake(name,items,object=null,seqs=null,npc=null){
 const body={vertexGroups:[],vertexPositionsX:[],vertexPositionsY:[],vertexPositionsZ:[]}
 const surfaces=new Map()
 const defs=npc?[npc]:object?[await Obj.load(cache,object)]:await Promise.all(items.map(i=>Item.load(cache,i)))
 let anim
 for(const d of defs){
  const ids=npc?d.models:object?d.models.map(t=>t.model):[d.maleModel,d.maleModel1,d.maleModel2].filter(i=>i>0)
  const palette=new Map((d.recolorFrom??[]).map((f,i)=>[f&65535,d.recolorTo[i]&65535]))
  for(const id of ids){
   const m=loader.load(await bytes(7,id),id)
   anim=m
   const base=body.vertexPositionsX.length
   for(const axis of ['X','Y','Z'])body['vertexPositions'+axis].push(...m['vertexPositions'+axis])
   m.vertexGroups.forEach((g,i)=>{(body.vertexGroups[i]??=[]).push(...g.map(j=>base+j))})
   for(let f=0;f<m.faceCount;f++){
    if((m.faceAlphas?.[f]&255)>240)continue
    if((object===8132||object===8135)&&m.faceColors[f]===0)continue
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
 if(object&&!seqs){
  poses.push({ms:[1],points:[body.vertexPositionsX.flatMap((x,i)=>[x,-body.vertexPositionsY[i],-body.vertexPositionsZ[i]])]})
 }else{
  for(const clip of (seqs??human)){
   const points=clip.frames.map(f=>anim.loadFrame(body,f,false).vertices.flat().map(Math.round))
   poses.push({ms:clip.ms,points})
  }
 }
 for(const pose of poses)for(const frame of pose.points){
  if(frame.length!==body.vertexPositionsX.length*3||!frame.every(Number.isFinite))throw Error('Bad pose '+name)
 }
 const data={names:defs.map(d=>d.name),ids:defs.map(d=>d.id),surfaces:[...surfaces.values()],poses}
 await writeFile(path(out+name+'.json'),JSON.stringify(data))
 if(object)console.log(object,defs[0].name, ...[body.vertexPositionsX,body.vertexPositionsY,body.vertexPositionsZ].map(a=>((Math.max(...a)-Math.min(...a))/128).toFixed(1)))
}

// Only runtime assets used by the match. Presets retain the appropriate side's cloak.
for(const id of [1276,10820,10822,10834,11360,11364,11376,2097,24009,10583,4381,4382,4421,4435,4436,4902,4903,744,609,884,362,366,725,409,1173,1253,1033,714,1341,7573,309,375,11017,11018,1296,724,1192,1189,1193,1124,1125,8132,3775,4483,114,23061,42,307,313,10819,1095,8135,4422,2150,2153,4525,593,175,174,1102,5616])await bake('obj'+id,[],id)
for(const [id,attack] of [[2214,390],[7418,390],[3028,6184],[3017,5327],[2005,64],[265,80],[3127,2652],[2090,4658],[3162,6981],[258,80]]){
 const npc=await NPC.load(cache,id)
 await bake('npc'+id,[],null,await Promise.all([npc.standingAnimation,npc.walkingAnimation,npc.walkingAnimation,attack].map(frames)),npc)
}
await bake('campfire',[],5249,[await frames(475)])
const armours={
 black:[1165,1125,1077,7462,11840],white:[6623,6617,6625,7462,11840],
 addy:[1161,1123,1073,7462,11840],rune:[1163,1127,1079,7462,11840],
 range:[1169,2503,2497,7462,2577],
 mystic:[4089,4091,4093,4095,4097],armadyl:[11826,11828,11830,7462,2577],
 dharok:[4716,4720,4722,7462,11840]
}
for(const [id,seq] of [[1637,6613],[234,362]]){
 const npc=await NPC.load(cache,id)
 await bake('npc'+id,[],null,[await frames(seq)],npc)
}

const weapon={1327:390,1331:390,1333:390,4587:390,4151:390,861:426,1381:711,1359:867,1275:624,2347:898,4718:2066}
for(const [armour,ids] of Object.entries(armours)){
 for(const [w,a] of Object.entries(weapon)){
  const k=Number(w)
  if(armour==='white'&&![1327,861,1381,2347,1359,1275].includes(k))continue
  const shield=({black:1195,white:6633,addy:1199,rune:1201})[armour]
  const items=[...ids,armour==='white'?4042:armour==='dharok'?6570:4041,6585,k]
  if(shield&&[1327,1331,1333,4587,4151].includes(k))items.push(shield)
  await bake(armour+'_'+k,items,null,k===4718?greataxe:[...human,await frames(a)])
 }
}
for(const id of textureSet){
 const tex=await new TextureLoader().load(await bytes(9,0,id),id,null,{loadSprites:false})
 if(!tex?.fileIds?.length)throw Error('Missing texture '+id)
 await sprite(tex.fileIds[0],'tex'+id)
}
console.log('Textures',...textureSet)
await hud(loader,bytes)

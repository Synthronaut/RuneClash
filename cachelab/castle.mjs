import {DiskCacheProvider} from '@abextm/cache2'
import {readFile} from 'node:fs/promises'
const c=new DiskCacheProvider({getFile:n=>readFile('../alter/data/cache/'+n)})

import {mkdir,writeFile} from "node:fs/promises"
import assert from "node:assert/strict"
const dest='../rsprox/overlay/'
const verify=process.argv.includes('--verify')
const built=verify&&new DiskCacheProvider({getFile:n=>readFile('../alter/data/castle-cache-v8/'+n)})
await mkdir(dest,{recursive:true})
const files=[]
async function emit(idx,group,id,data){
 const name=[idx,group,id].join('-')+'.bin'
 if(verify)assert.deepEqual(Buffer.from((await built.getArchive(idx,group)).getFile(id).data),data,name)
 else await writeFile(dest+name,data)
 files.push(name)
}

import {frontier} from './frontier.mjs'
import {keepAssets} from './keep.mjs'
await keepAssets(c,emit)
await frontier(c,emit)
// Keep the original home-spell icon and slot across all books. These item
// parameters drive the name, hover text and native cast option.
const items=await c.getArchive(2,10)
for(const id of [9712,11142,11143,21835,24369,26553,26563,26564,26565]){
 const data=Buffer.from(items.getFile(id).data).toString('latin1')
 const home=data.replace(/(Y)[A-Za-z]+ Home Teleport\x00/,'$1Fort Recall\x00')
   .replace(/ZRequires no runes[^\x00]+/,'ZStand still for 4.8s outside combat. No fresh cargo. Recharges in 60s.')
 assert(home.includes("Fort Recall"))
 await emit(2,10,id,Buffer.from(home,'latin1'))
}

// Preserve the two standard spell buttons, rune costs and level checks.
for(const [id,level,desc] of [[3284,'Low','Recover one material from a crafted item.'],[3303,'High','Recover all ingredients of the last crafting step.']]){
 const data=Buffer.from(items.getFile(id).data).toString('latin1')
 assert(data.includes(level+' Level Alchemy'))
 await emit(2,10,id,Buffer.from(data.replace(level+' Level Alchemy',level+' Dismantle').replace(/Converts an item into [^\x00]+/,desc),'latin1'))
}
for(const [id,title] of [[1798,'Saradomin vanguard'],[516,'Zamorak vanguard']]){
 const npcs=await c.getArchive(2,9)
 const data=Buffer.from(npcs.getFile(id).data).toString('latin1')
 await emit(2,9,id,Buffer.from(data.replace(/(White|Black) Knight\x00/,title+'\x00'),'latin1'))
}
// Compact raid variants must fit the same one-tile pass as infantry.
for(const id of [3127,3162]){
 const data=Buffer.from((await c.getArchive(2,9)).getFile(id).data)
 assert(data[0]===12&&data[1]===5&&data.at(-1)===0)
 data[1]=1
 await emit(2,9,id,Buffer.concat([data.subarray(0,-1),Buffer.from([97,0,75,98,0,82,0])]))
}
// Native IF3 components. Group 629 remains the stock subtab switcher.
const word=n=>[n>>8&255,n&255],str=s=>[...Buffer.from(s,'latin1'),0]
const color=n=>[0,n>>16&255,n>>8&255,n&255]
function widget(type,x,y,w,h,body,op='',parent=0,center=false,hidden=false){
 return Buffer.from([255,type,0,0,...word(x),...word(y),...word(w),...word(h),0,0,+center,+center,...word(parent),+hidden,
  ...body,0,0,op?2:0,0,...(op?[1,...str(op)]:[0]),0,0,0,0,...Array(21).fill(0)])
}
const panel=(w,h,modal)=>widget(0,0,0,w,h,[0,0,0,0,+modal],'',-1,true)
const rect=(x,y,w,h,rgb)=>widget(3,x,y,w,h,[...color(rgb),1,0])
const label=(x,y,w,h,text='',op='',rgb=0xffdc86,font=495,align=1)=>
 widget(4,x,y,w,h,[...word(font),...str(text),14,align,1,1,...color(rgb)],op)
const empty=widget(0,0,0,0,0,[0,0,0,0,0],'',0,false,true)
async function group(id,parts){
 const last=Math.max((await c.getArchive(3,id)).maxFile,parts.length-1)
 for(let j=0;j<=last;j++)await emit(3,id,j,parts[j]??empty)
}
for(const [id,name,count,op,dy,top,h] of [
 [712,'Match summary',8,'',21,31,224],
 [399,'Settlement',7,'Read journal',23,32,224],
 [429,'Team roster',5,'Inspect',35,43,252],
 [707,'Clan bank',9,'Manage',21,33,252]
]){
 let w=182
 const p=[panel(w,h,false),rect(1,1,180,26,0x30291f),rect(1,27,180,1,0x98734a),
  label(1,2,180,24,name,'',0xff981f,496)]
 for(let j=0;j<count;j++){
  let y=top+j*dy
  if(j%2===0)p[4+j/2]=rect(2,y,178,dy-1,0x393026)
  p[20+j]=label(5,y,172,dy-1,'',id===399&&j===6?'Switch page':op,op?0xffdd80:0xfff1c9,495,1)
 }
 p[30]=label(1,h-26,180,26,'','',0xd4b588,494)
 await group(id,p)
}
const page=[panel(472,300,true),rect(0,0,472,300,0x211b14),rect(2,2,468,296,0x947950),
 rect(4,4,464,292,0x41382d),rect(6,6,460,288,0x30291f),rect(15,39,442,1,0x9c7643),
 label(10,7,452,31,'','',0xff981f,496),label(431,8,30,26,'X','Close',0xff8460,496),
 label(20,44,432,25),label(20,72,432,76),label(20,150,432,90),
 rect(135,251,202,32,0x806342),rect(136,252,200,30,0x534333),label(136,252,200,30,'','Select',0xffdd80,496)]
await group(275,page)
for(let [g,id] of [[116,29],[116,30],[116,31],[116,33],[629,2],[629,10],[629,26],[629,34]]){
 let b=Buffer.from((await c.getArchive(3,g)).getFile(id).data)
 if(g===116&&id===30)b.writeInt16BE(63,4)
 else if(g===629&&id<18)b=Buffer.from(b.toString('latin1').replace('Character Summary','Match summary').replace('Quest List','Settlement'),'latin1')
 else {b[18]=1;b.writeInt16BE(-2000,6)}
 await emit(3,g,id,b)
}
// Retain the chat history and input scripts. Replace only the public channel strip.
const chat=await c.getArchive(3,162)
assert.equal(chat.maxFile,566)
for(let id of [4,7,11,15,19,23,27,31]){
 const b=Buffer.from(chat.getFile(id).data)
 b[18]=1;b.writeInt16BE(-2000,4);b.writeInt16BE(-2000,6)
 await emit(3,162,id,b)
}
for(let [i,[x,w,txt,op]] of [[3,64,'All','All chat'],[70,65,'Team','Team chat'],[140,85,'',''],[225,115,'',''],[340,175,'','']].entries()){
 const b=label(x,1,w,21,txt,op,0xffdc86,494)
 b.writeUInt16BE(1,16);await emit(3,162,567+i,b)
}
// Hidden, server-owned visibility rows for the local RuneLite scene overlay.
const vision=label(0,0,1,1)
vision[18]=1;vision.writeUInt16BE(1,16)
await emit(3,162,572,vision)
await emit(3,162,573,vision)
await emit(3,162,574,vision)
await emit(3,162,575,vision)
if(!verify)await writeFile(dest+'files.txt',files.join('\n')+'\n')
console.log(verify?'Verified':'Prepared',files.length,'cache entries.')

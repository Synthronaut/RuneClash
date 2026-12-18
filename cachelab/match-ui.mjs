// Render cache inventory models into small pixel sprites with a depth buffer.
import {encodePNG} from './png.mjs'
import {writeFile} from 'node:fs/promises'
import {decodeSoundEffectToWav} from './sound.mjs'
import {Sprites,Item} from '@abextm/cache2'
import {cache,build} from './match-source.mjs'
const path=name=>new URL('../'+(process.env.RUNECLASH_STAGE?'cachelab/stage/':'game/assets/preview/')+name,import.meta.url)
globalThis.ImageData??=class{constructor(data,width,height){Object.assign(this,{data,width,height})}}
export async function sprite(id,name,frame=0){
 const {width,height,data}=(await Sprites.load(cache,id)).sprites[frame].asImageData()
 await writeFile(path(name+'.png'),encodePNG(width,height,data))
}
function color(value,light){
 const hue=(value>>10)/64+1/128,sat=((value>>7&7)+.5)/8,l=(value&127)/128
 const a=Math.min(l,1-l)*sat
 return [0,8,4].map(n=>{const k=(n+12*hue)%12
 return Math.max(1,Math.min(255,Math.round(255*Math.pow(l-a*Math.max(-1,Math.min(1,k-3,9-k)),.82)*light)))})
}
function raster(m,item){
 const rotate=(x,y,t)=>[x*Math.cos(t)-y*Math.sin(t),x*Math.sin(t)+y*Math.cos(t)]
 const verts=m.vertexPositionsX.map((x,i)=>{
  let y=m.vertexPositionsY[i],z=m.vertexPositionsZ[i],d=Math.PI/1024
  ;[x,y]=rotate(x,y,-item.zan2d*d)
  ;[x,z]=rotate(x,z,-item.yan2d*d)
  ;[y,z]=rotate(y,z,item.xan2d*d)
  return [x,y,z]
 })
 const [minX,minY]=[0,1].map(i=>Math.min(...verts.map(v=>v[i])))
 const [w,h]=[0,1].map((i)=>Math.max(...verts.map(v=>v[i]))-[minX,minY][i])
 const s=Math.min(32/(w||1),29/(h||1))
 const out=new Uint8ClampedArray(36*32*4),buf=new Float32Array(36*32).fill(Infinity)
 const p=verts.map(([x,y,z])=>[(x-minX-w/2)*s+17,(y-minY-h/2)*s+15,z*s])
 for(let f=0;f<m.faceCount;f++){
  const a=p[m.faceVertexIndices1[f]],b=p[m.faceVertexIndices2[f]],c=p[m.faceVertexIndices3[f]]
  const [u,v,k]=b.map((j,i)=>j-a[i]),[r,t,l]=c.map((j,i)=>j-a[i]),det=u*t-v*r
  if(Math.abs(det)<.0001||m.faceAlphas?.[f]===255)continue
  const nx=v*l-k*t,ny=k*r-u*l
  const factor=1+.52*Math.sign(det)*(nx+ny*.85+det*.3)/Math.hypot(nx,ny,det)
  const val=m.faceColors[f]&65535,idx=item.recolorFrom.indexOf(val)
  const rgb=color(idx<0?val:item.recolorTo[idx],factor)
  for(let y=Math.ceil(Math.min(a[1],b[1],c[1]));y<=Math.max(a[1],b[1],c[1]);y++)
  for(let x=Math.ceil(Math.min(a[0],b[0],c[0]));x<=Math.max(a[0],b[0],c[0]);x++){
   const i=x+36*y,px=x-a[0],py=y-a[1],beta=(t*px-r*py)/det,gamma=(u*py-v*px)/det,z=a[2]+k*beta+l*gamma
   if(beta<0||gamma<0||beta+gamma>1||buf[i]<z)continue
   out.set([...rgb,255],i*4);buf[i]=z
  }
 }
 for(let i=0;i<buf.length;i++)if(!isFinite(buf[i])&&[1,-1,36,-36].some(j=>isFinite(buf[i+j])))out.set([14,9,5,255],4*i)
 return encodePNG(36,32,out)
}
export async function hud(loader,bytes){
 const span=(i,j)=>Array.from({length:j-i+1},(_,n)=>i+n)
 for(const id of [15,17,19,22,24,25,26,31,33,35,38,115,116,117,127,128,129,133,134,168,169,...span(197,217),220,221,...span(233,242),293,294,295,296,653,654,655,656,657,776,779,780,898,900,901,1017,1018,...span(1026,1031),1059,1060,1062,1063,1064,1066,...span(1067,1072),1173,1174,1175,1176,1177,1358,1359,1607,1608,1610,...span(3051,3056)])await sprite(id,'ui'+id)
 for(let i=0;i<3;i++)await sprite(440,'ui'+(4400+i),i)
 // Retain the cache's exact IF3 component positions in native panel coordinates.
 const layouts={}
 for(const group of [387,320,593,541,218,12]){
  const archive=await cache.getArchive(3,group)
  layouts[group]=Array.from({length:archive.maxFile+1},(_,i)=>{
   const file=archive.getFile(i)
   if(!file)return []
   const data=Buffer.from(file.data)
   if(data[0]!==255)return []
   return [4,6,8,10].map(j=>data.readInt16BE(j)).concat(data[1]===5?data.readInt32BE(19):-1)
  })
 }
 await writeFile(path('panels.json'),JSON.stringify(layouts))
 for(const id of [...span(15,61),...span(115,134),...span(156,166),170,172,173,174,175,176,177,178,182,222,251,266,267,268,269,270,297,319,320,321,352,356,362,363,364,365,502,503,504,505,...span(515,522),535,536,539,540,675,760,904,907,908,910,912,945,946,947,1041,1042,1043,1065,1077,1079,1081,1083,1090,1343,1420,1421,1439])await sprite(id,'ui'+id)
 const click=await Sprites.load(cache,299)
 for(let i=0;i<click.sprites.length;i++)await sprite(299,'click'+i,i)
 for(const id of [495,496]){
  const font=await Sprites.load(cache,id),data=Buffer.alloc(256*256*4)
  for(let j=0;j<256;j++){
   const g=font.sprites[j].asImageData()
   for(let y=0;y<g.height;y++)data.set(g.data.subarray(y*g.width*4,(y+1)*g.width*4),4*((16*(j>>4)+y)*256+16*(j%16)))
  }
  await writeFile(path('ui'+id+'.png'),encodePNG(256,256,data))
  await writeFile(path('font'+id+'.bin'),(await bytes(13,id)).slice(0,256))
 }
 const names={}
 for(const id of [557,21880,6585,11826,11830,1327,1331,1333,4587,4151,861,1381,1359,1275,2347,4718,1165,1125,1077,1195,1161,1123,1073,1199,1163,1127,1079,1201,1169,2503,2497,2577,4089,4091,4093,4095,4097,11826,11828,11830,4716,4720,4722,7462,11840,6585,4041,6570,1511,1521,1515,1513,440,451,590,303,946,882,556,554,555,560,565,558,385,333,317,315,2434,6685,526,249,5318,2351,995,2528,213,314,4207,227,1963,6199,11212,2132,2138,1931,1519,1617,8794,1265,6571,1942,199,201,233,1973,1127,6570,272,1755,1925,11235]){
  const item=await Item.load(cache,id)
  names[id]=item.name
  await writeFile(path('item'+id+'.png'),raster(loader.load(await bytes(7,item.inventoryModel),item.inventoryModel),item))
 }
 await writeFile(path('items.json'),JSON.stringify(names))
 for(const id of [2735,3220,3790,2393,2266,2277,2398,2400,2693,2672,2566,152,3882,2278,2690,2581]){
  const wav=decodeSoundEffectToWav(await bytes(4,id))
  if(wav)await writeFile(path('sound'+id+'.wav'),wav)
 }
 await writeFile(path('version.txt'),String(build))
}

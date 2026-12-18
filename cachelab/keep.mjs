// Flat-shaded stonework in the revision 228 model format. All roof geometry
// belongs to scenery outside the walks. No upper-plane collision or stairs.
import assert from 'node:assert/strict'
import './node_modules/osrscachereader/src/cacheReader/helpers/DataView.js'
import {ModelLoader} from './decoders.mjs'

const word=n=>[n>>>8&255,n&255]
const str=s=>[...Buffer.from(s,'latin1'),0]
const hsl=(h,s,l)=>(h<<10)|(s<<7)|l
const gold=hsl(6,6,69),edge=hsl(7,5,89),lit=hsl(6,7,85)
const mortar=hsl(39,1,24),slate=hsl(40,2,32)
function model(){
 const verts=[],lookup=new Map(),faces=[]
 function index(v){
  const pt=[Math.round(v[0]),-Math.round(v[1]),Math.round(v[2])],key=pt.join('/')
  if(!lookup.has(key)){lookup.set(key,verts.length);verts.push(pt)}
  return lookup.get(key)
 }
 function face(c,...points){
  const ids=points.map(index)
  for(let i=2;i<ids.length;i++)if(new Set([ids[0],ids[i-1],ids[i]]).size===3)faces.push([ids[0],ids[i-1],ids[i],c])
 }
 function mesh(){
  const axis=[[],[],[]],flags=[],indices=[],colors=[]
  const smart=n=>{assert(n>=-16384&&n<16384);return n>=-64&&n<64?[n+64]:word(49152+n)}
  let prev=[0,0,0],prior=0
  for(const v of verts){
   let mask=0
   v.forEach((n,i)=>{if(n!==prev[i]){axis[i].push(...smart(n-prev[i]));mask|=1<<i}})
   flags.push(mask);prev=v
  }
  for(const [a,b,c,col] of faces){
   for(const id of [a,b,c]){indices.push(...smart(id-prior));prior=id}
   colors.push(...word(col))
  }
  return Buffer.from([...flags,...faces.map(()=>1),...faces.map(()=>1),...indices,...colors,...axis.flat(),
   ...word(verts.length),...word(faces.length),0,1,0,0,0,0,...axis.flatMap(a=>word(a.length)),...word(indices.length)])
 }
 return {face,mesh,verts,faces}
}

function tower(side,type){
 const m=model(),f=m.face
 const stone=hsl(side?6:38,1,62),light=stone+14,shade=stone-13
 const gem=hsl(side?0:39,6,44),cloth=hsl(side?0:37,6,58)
 const n=type===0?8:12,pi=Math.PI
 const R=[118,229,352,159][type],height=[201,495,717,408][type]
 function polar(i,r,h){const a=(i-.5)*2*pi/n;return [Math.cos(a)*r,h,Math.sin(a)*r]}
 function ring(h,j,r,s,col,cap=false){
  for(let i=0;i<n;i++){
   const tint=typeof col=='function'?col(i):col
   f(tint,polar(i,r,h),polar(i+1,r,h),polar(i+1,s,j),polar(i,s,j))
   if(cap)f(tint,[0,j,0],polar(i,s,j),polar(i+1,s,j))
  }
 }
 function sidePoint(i,u,y,r){
  const a=2*pi*i/n
  return [r*Math.cos(a)-u*Math.sin(a),y,r*Math.sin(a)+u*Math.cos(a)]
 }
 function panel(i,r,w,lo,hi,tint,tip=0){
  const pt=(x,h)=>sidePoint(i,x,h,r)
  f(tint,pt(-w,lo),pt(w,lo),pt(w,hi),pt(-w,hi))
  if(tip>0)f(tint,pt(-w,hi),pt(w,hi),pt(0,hi+tip))
  if(tip<0)f(tint,pt(-w,lo),pt(0,lo+tip),pt(w,lo))
 }
 function block(i,d,r,w,y,z,c){
  const p=(u,h,t)=>sidePoint(i,u,h,t)
  for(const [a,b,e,k,t] of [[-w,d,w,d,c-6],[w,d,w,r,c-11],[w,r,-w,r,c],[-w,r,-w,d,c-9]])
   f(t,p(a,y,b),p(e,y,k),p(e,z,k),p(a,z,b))
  f(c+9,p(-w,z,d),p(-w,z,r),p(w,z,r),p(w,z,d))
 }
 // Foundation plinth and alternating courses with inset mortar shadows.
 ring(-254,22,R*1.05,R*1.05,shade)
 ring(22,49,R*1.05,R*.96,light)
 ring(49,58,R*.96,R*.96,shade)
 const r=R*.92,d=r*Math.cos(pi/n)
 let h=58,row=0
 while(h<height){
  let end=Math.min(height,h+(type===0?28:42))
  ring(h,end,r,r,i=>stone+((i*17+row*7)%9)-4)
  h=end;row++
 }
 for(const y of [height*.42,height-39]){
  ring(y,y+7,r,R*.975,shade);ring(y+7,y+17,R*.975,R*.975,light);ring(y+17,y+21,R*.975,r,stone)
 }
 for(let i=0;i<n;i++){
  const top=height-59,w=Math.min(23,R*.1)
  const base=top-Math.min(83,height*.22)
  panel(i,d+1,w+6,base-5,top,light,w+8)
  panel(i,d+2,w,base,top,mortar,w+2)
  panel(i,d+3,w*.52,base+4,top-3,lit,w*.55)
  if(type!==0){
   panel(i,d+4,2,base,top+8,mortar)
   panel(i,d+4,w,top-24,top-20,mortar)
   if(i%3===0){
    const y=height*.43,w=R*.145
    panel(i,d+24,w+3,y-100,y+24,gold,-31)
    panel(i,d+25,w,y-96,y+22,cloth,-27)
    panel(i,d+26,3,y-86,y+20,edge)
    const pt=(x,h)=>sidePoint(i,x,y+h,d+27)
    f(edge,pt(-w*.64,-25),pt(0,-54),pt(w*.64,-25),pt(0,5))
   }else block(i,d-6,d+14,R*.08,40,height*.38,stone)
  }
  block(i,d-4,d+16,R*.088,height-30,height+3,shade)
 }
 ring(height-9,height+11,r,R*1.07,light)
 ring(height+11,height+33,R*1.07,R*1.07,stone,true)
 for(let i=0;i<n;i++)block(i,d*.92,R*1.02,R*.137,height+32,height+76,light-5)
 if(type===0)return m
 // Stepped slate roofs and gilded ridge caps behind the active courtyard.
 const rise=[0,285,427,246][type],y=height+34
 for(let j=0;j<5;j++){
  const t=j/5,k=t+.2,rad=R*(.88-.79*t)
  ring(y+rise*t,y+rise*t+6,rad-12,rad+6,slate)
  ring(y+rise*t+6,y+rise*k,rad+6,R*(.88-.79*k),i=>gem-8+(i%3)*5+(j%2)*3)
 }
 const apex=y+rise
 ring(apex-10,apex+18,R*.14,10,gold,true);ring(apex+18,apex+167,6,5,edge,true)
 ring(apex+161,apex+191,12,0,gold)
 for(let j=0;j<4;j++){
  const p=(i,off)=>[i*39,apex+153-i*2-off*(4-i)*18,Math.sin(i*1.6)*22]
  const q=[p(j,1),p(j+1,1),p(j+1,0),p(j,0)]
  f(j===0?gold:cloth+j*3,...q);f(j===0?gold:cloth+j*3,...q.reverse())
 }
 return m
}

// Solid cut-stone borders, corner jewel settings and a taller gilded
// crown at tier 3. These are part of the same loc as the furniture.
function surround(level,n){
 const m=model(),f=m.face,r=64*n-7
 const base=level===2?hsl(5,4,52):hsl(39,4,34),rim=level===2?edge:gold
 function block(x,z,w,d,lo,hi,col){
  const a=[x-w,lo,z-d],b=[x+w,lo,z-d],c=[x+w,lo,z+d],e=[x-w,lo,z+d]
  const top=([x,_,z])=>[x,hi,z]
  const a1=top(a),b1=top(b),c1=top(c),e1=top(e)
  f(col,a,b,b1,a1);f(col-5,b,c,c1,b1);f(col,c,e,e1,c1);f(col-5,e,a,a1,e1);f(col+6,a1,b1,c1,e1)
 }
 for(const x of [-1,1]){
  for(const [lo,hi,col] of [[-7,9,base],[9,13,rim]]){
   block(x*r,0,6,r-7,lo,hi,col);block(0,x*r,r-7,6,lo,hi,col)
  }
  for(const z of [-1,1]){
   const a=x*(r-5),b=z*(r-5),h=level===2?27:46
   block(a,b,11,11,0,h-6,base);block(a,b,12,12,h-6,h,rim)
   if(level===3)for(let i=0;i<4;i++){
    const v=k=>[a+12*Math.cos(k*Math.PI/2),h,b+12*Math.sin(k*Math.PI/2)]
    f(hsl(33,6,65+(i%2)*16),v(i),v(i+1),[a,h+23,b])
   }
  }
 }
 return m
}

export async function keepAssets(c,emit){
 const loader=new ModelLoader()
 loader.configureForRevision(228,(await c.getIndex(7)).revision)
 for(const tier of [2,3])for(const size of [1,2]){
  const id=56033+(tier-2)*2+size-1,m=surround(tier,size),data=m.mesh()
  assert.equal(loader.load(Uint8Array.from(data),id).faceCount,m.faces.length)
  await emit(7,id,0,data)
 }
 for(let side=0;side<2;side++)for(let type=0;type<4;type++){
  const idx=type+4*side,id=56025+idx,m=tower(side,type),data=m.mesh()
  const def=loader.load(Uint8Array.from(data),id)
  assert.equal(def.vertexCount,m.verts.length);assert.equal(def.faceCount,m.faces.length)
  for(let i=0;i<m.faces.length;i++)assert.deepEqual([def.faceVertexIndices1[i],def.faceVertexIndices2[i],def.faceVertexIndices3[i]],m.faces[i].slice(0,3))
  await emit(7,id,0,data)
  const size=[2,4,6,3][type]
  await emit(2,6,15460+idx,Buffer.from([5,1,...word(id),14,size,15,size,2,...str(type?'Citadel':'Gate bastion'),0]))
 }
 // Keep the actual house furniture meshes, animation and native click actions.
 const fixtures=[
  ['Jewellery box space',[0x7d97],['Build','Inspect']],
  ['Basic jewellery box',[32156],['Teleport','Inspect']],
  ['Pool space',[0x7d72],['Build','Inspect']],
  ['Pool of rejuvenation',[32112],['Drink','Inspect'],0x1c88],
  ['Herb garden space',[0x1e76,0x2a14],['Build','Inspect']],
  ['Herb patch',[0x1e79,0x2a14],['Plant','Inspect']],
  ['Growing herbs',[0x1ec0,0x2a14],['Tend','Inspect']],
  ['Mature herbs',[0x1ec2,0x2a14],['Harvest','Inspect']],
  ['Larder space',[0x31aa],['Build','Inspect']],
  ['Wooden larder',[12504],['Take-supplies','Inspect']],
  ['Muster bell',[0x55eb],['Ring','Inspect']],
  ['Spring',[0x05d9],['Fill-vials','Inspect']]
 ]
 const stages=[1,3,5,6,7,9,10,11]
 const titles=[
  ['Fancy jewellery box','Fancy pool of rejuvenation','Raised herb bed','Growing herbs','Mature herbs','Oak larder','Bronze muster bell','Mineral spring'],
  ['Ornate jewellery box','Ornate pool of rejuvenation','Royal herb garden','Growing herbs','Mature herbs','Teak larder','Royal muster bell','Runic spring']]
 const stock=[[32149,32108,0,0,0,12502,0,0],[32158,32101,0,0,0,12503,0,0]]
 const write=async(id,i,level)=>{
  const [original,parts,actions,anim]=fixtures[i],k=stages.indexOf(i)
  const extra=level>1,size=i===10?1:2
  const name=extra?titles[level-2][k]:original
  const models=[...parts]
  if(extra){
   if(stock[level-2][k])models[0]=stock[level-2][k]
   models.push(56033+(level-2)*2+(i===1?0:size-1))
  }
  const ops=k>=0&&level<3?[...actions,'Upgrade']:actions
  await emit(2,6,id,Buffer.from([5,models.length,...models.flatMap(word),2,...str(name),14,size,15,size,
    ...((i===0||i===1)?[65,0,185,66,0,160,67,0,185]:[]),
    ...(anim?[24,...word(anim)]:[]),...ops.flatMap((op,k)=>[30+k,...str(op)]),0]))
 }
 for(const i of fixtures.keys())await write(15470+i,i,1)
 for(let l=2;l<=3;l++)for(const [k,i] of stages.entries())await write(56080+(l-2)*8+k,i,l)
}


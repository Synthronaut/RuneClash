import {encodePNG} from './png.mjs'
import {writeFile,mkdir} from 'node:fs/promises'
import assert from "node:assert/strict"

// All coordinates are relative to the river island. Keep the surface and cellar
// separate so only the cavern entrances change the player's region vertically.
export async function frontier(c,emit){
 const pads=[[88,-73],[71,-89],[96,-58],[57,-97],[64,-57],[37,-41]]
 // Keep a fighting space at each camp and a route around both sides of each watchpost.
 const camps=[[91,-64],[64,-91],[77,-71],[71,-77],[93,-63],[63,-93],[69,-62],[80,-49],[49,-80],
  [47,-68],[68,-47],[56,-32],[32,-56],[39,-37],[84,-14],[14,-84],[61,-8],[8,-61],
  [17,-32],[32,-17],[65,20],[20,65],[89,37],[37,89],[86,69],[69,86],[16,19],[66,62]]
 const mines=[[85,-74],[84,-74],[74,-85],[74,-84],[58,-34],[60,-36],[68,-30],[62,-24],[34,-58],[36,-60],[30,-68],[24,-62]]
 const veins=[[66,26],[26,66],[94,43],[43,94],[91,65],[65,91],[99,94],[94,99],[8,1],[1,8]]
 // Quarry, timber ring and sheltered wharf pairs are deliberate breaks in the forest.
 camps.push([62,-30],[30,-62],[44,-75],[75,-44])
 const reserved=[...pads,...camps,...mines,...veins,[72,-72],[87,93],[101,-73],[98,-72],[72,-101],[71,-104]]
 // Keep a continuous path between each camp and its nearest road.
 const trails=new Set()
 const land=new Map(), used=new Set()
 const key=(x,y)=>x+','+y
 function put(id,x,y,shape=10,rot=0){
  const rx=x>>6,ry=y>>6,k=key(rx,ry)
  if(!land.has(k))land.set(k,[])
  land.get(k).push({id,loc:((x&63)<<6)+(y&63),attr:shape*4+rot})
 }
 function set(id,u,v,r=0,w=1,h=1){
  for(let i=0;i<w;i++)for(let j=0;j<h;j++)used.add(key(u+i,v+j))
  const ash=u+v>65 || u+v>=-65&&u<v
  if(ash){
   if([1276,1278,2091].includes(id))id=((u+v)&1)?1282:30852
   if(id===1192||id===1298)id=(u*v)%3===0?404:3825
  }else if(id===1192&&u%3===0)id=1189
  put(id,u+2400,v+3104,10,r)
 }
 function pair(id,u,v,r=0,w=1,h=1){
  set(id,u,v,r,w,h);set(id,-u-w,-v-h,(r+2)%4,w,h)
 }
 function wall(x,y,r){
  x+=38;y-=38
  put(4409,2400+x,3104+y,0,r)
  put(4409,2399-x,3103-y,0,(r+2)%4)
 }
 const keep=(id,x,y,...args)=>pair(id,x+38,y-38,...args)
 // A twin-gate bailey opens into a gallery and a walled kitchen garden.
 // East and south are positive here. Mirror footprints, including even sizes.
 const profile=(u,v)=>Math.max(80-u,80-v,u-118,v-118,u+v-225,Math.abs(u-v)-31.5)
 const inside=(u,v)=>profile(u+.5,v+.5)<0
 const terrace=(u,v)=>u>=106&&v>=106&&u<=120&&v<=120
 const detail=(id,u,v,r=0,w=1,h=1)=>pair(id,u,-v-h,r,w,h)
 function turret(type,u,v){
  const id=15460+type,n=[2,4,6,3][type]
  set(id,u,-v-n,0,n,n)
  set(id+4,-u-n,v,2,n,n)
 }
 for(let u=80;u<118;u++)for(let v=80;v<118;v++)if(inside(u,v)){
  if(!inside(u,v-1)&&(u<91||u>95))wall(u-38,37-v,1)
  if(!inside(u-1,v)&&(v<91||v>95))wall(u-38,37-v,0)
  if(!inside(u,v+1))wall(u-38,37-v,3)
  // Stagger the join at the chamfered parapet so a second wall doesn't replace the first.
  if(!inside(u+1,v))wall(u-37,37-v,0)
 }
 turret(0,80,80)
 for(const k of [89,96]){turret(0,k,80);turret(0,80,k)}
 for(const [u,v] of [[114,87],[87,114],[114,104],[104,114]])turret(1,u,v)
 turret(2,113,113)
 for(const [u,v] of [[110,111],[114,110],[106,81],[81,106]])turret(3,u,v)
 // Light the two gatehouses and frame the bell court with the faction's statues.
 for(const [u,v] of [[90,82],[96,82],[82,90],[82,96],[105,109],[109,105],[110,110],
    [90,108],[97,108],[104,108],[108,90],[108,97],[108,104]])detail(10658,u,v)
 for(const [u,v] of [[105,110],[110,105]]){
  set(585,u,-v-1,0);set(587,-u-1,v,2)
 }
 // Rose beds and hedges surround the pool. Keep all four site entrances open.
 for(const k of [91,97,104]){
  for(const i of [110,111,112,113,114])detail(i%2?1116:k===97?9189:9192,i,k)
  for(const i of [110,114])detail(2440,k,i)
 }
 for(const i of [92,96,100,104]){
  detail(7138,116,i);detail(10658,i,116)
 }
 for(const [u,v] of [[115,92],[115,100],[90,111]])detail(1104,u,v,1,1,2)
 detail(309,103,113);detail(362,103,112);detail(1812,103,111)
 detail(860,99,115);detail(309,100,115)
 for(const [x,y] of [[47,-49],[54,-49],[62,-49],[47,-63],[62,-63]]){
  keep(309,x-1,y-1);keep(362,x+2,y-1)
 }

 keep(7138,51,-56);keep(7138,59,-56)
 keep(574,51,-66);keep(574,59,-66,2)
 keep(1104,46,-56,1,1,2);keep(1104,64,-56,3,1,2)
 keep(307,63,-67,0,2,3);keep(1812,46,-66);keep(362,47,-66)
 keep(860,56,-60);keep(309,54,-60)
 const abs=Math.abs, max=Math.max,min=Math.min, d=Math.hypot
 const hash=(x,y)=>{let k=Math.imul(31+x,754877)+Math.imul(501+y,590077); k=Math.imul(k^(k>>>16),0x45d9f3b);return ((k^(k>>>16))>>>0)/4294967296}
 function zone(x,y){
  if(x<0){x=-x-1;y=-y-1}
  const a=x+.5,b=y+.5
  const ax=a-38,by=b+38
  const base=profile(a,-b)
  const north=abs(ax-55.5)<3.5 && by>=-42&&by<-36
  const west=abs(by+55.5)<3.5 && ax<=42&&ax>36
  const outer=max(abs(a),abs(b)),middle=d(a,b)
  const den=d(a-93,b-93)
  const dock=min(d(ax-63,by+31),d(ax-31,by+63))
  const pit=min(d(a-62,b+30),d(a-30,b+62))
  const river=abs(a-b-6*Math.sin((a+b)/17)-3*Math.sin((a+b)/7))
  const causeway=abs(a-52)<3||abs(a-93)<3||abs(b-93)<3
  // Flooded trenches cut the open fields into lanes, flanking paths and fords.
  const ribbon=(u,v)=>u>18&&u<93&&abs(v+70+6*Math.sin(u/10))<2.4&&abs(u-52)>3&&abs(u-78)>3
  const trench=(ribbon(a,b)||ribbon(-b,-a)) && abs(a+b)>5 && d(a-72,b+72)>6
    && !reserved.some(([u,v])=>abs(x-u)<5&&abs(y-v)<5)
  const water=base>=0 && (trench || outer>109.99 || outer>=109.5+Math.sin((a+b)/4)*.49 || dock<4.25 ||
    (river<5.3 && middle>12 && den>11 && !causeway))
  const lane=min(abs(a+b+3*Math.sin((a-b)/14)),abs(ax-55+3*Math.sin((b+88)/12)),abs(abs(b)-93+3*Math.sin((a-88)/12)))
  const path=lane<3.2 || abs(a-52)<2.5&&b>=-53&&b<=93 || abs(abs(b)-52)<2.5&&a>51&&a<94 || (river<11&&causeway) || north || west
  return {trench,base,north,west,water,path,pit,middle,outer,den,river,dock,lane}
 }
 // Raised, walled boss courts and the ladder shafts beyond them.
 for(const [u,v,radius] of [[0,0,10],[93,93,9]]){
  for(let n=0;n<32;n++){
   if(n%8<2||n%8>6)continue
   let a=Math.PI*n/16
   let x=Math.round(u+radius*Math.cos(a)),y=Math.round(v+radius*Math.sin(a))
   if(n%8===4)continue
   if(u===0&&n>=16)continue
   pair(n%2===0?2440:10658,x,y)
  }
 }
 for(const [x,y] of [[87,93],[5,0],[72,-72]]){
  if(x!==5)pair(10658,x-1,y+1)
  pair(10658,x+1,y+1)
 }
 // Broken ridgelines, pine forest and cliff passes. The elevated spine is
 // solid on the server and the visible rocks also obstruct projectile rays.
 for(const [x,y] of [...reserved,...veins.map(([a,b])=>[a+2,b+1])]){
  let dest
  for(let r=1;r<=42&&!dest;r++)for(let dx=-r;dx<=r&&!dest;dx++)for(let dy=-r;dy<=r;dy++){
   if(Math.max(abs(dx),abs(dy))!==r)continue
   const other=zone(x+dx,y+dy)
   if(other.path&&!other.water&&other.base>0){dest=[dx,dy];break}
  }
  if(!dest)continue
  const n=max(abs(dest[0]),abs(dest[1]))
  for(let i=0;i<=n;i++)for(let u=-1;u<=1;u++)for(let v=-1;v<=1;v++)
   trails.add(key(x+Math.round(dest[0]*i/n)+u,y+Math.round(dest[1]*i/n)+v))
 }
 const ridge=new Set()
 function clear(x,y,margin){
  if(trails.has(key(x,y)))return false
  if(reserved.some(([u,v])=>abs(x-u)<margin&&abs(y-v)<margin))return false
  const z=zone(x,y)
  return z.base>2&&!z.water&&!z.path&&z.dock>6&&z.middle>13&&z.den>12&&z.river>6&&!used.has(key(x,y))
 }
 for(let x=1;x<118;x++)for(let y=-118;y<118;y++){
  if(!clear(x,y,5))continue
  const spine=(u,v)=>min(abs(u-79-5*Math.sin(v/9)),abs(u-30-7*Math.cos(v/13)),abs(u-105+5*Math.sin(v/11)))
  const contour=min(spine(x,y),spine(-y,-x),abs(y-76-5*Math.cos(x/9)),abs(y-30-7*Math.sin(x/10)))
  const ruined=abs(x+y+Math.round(9*Math.sin(x/11+1)))<1.8 && x>15 && x<83
  if((contour<1.48&&abs(Math.sin((x+y)/9))>.30)||ruined){
   ridge.add(key(x,y));ridge.add(key(-x-1,-y-1))
   pair(15447,x,y,Math.floor(hash(x,y)*4))
  }
 }
 for(const [x,y] of pads){
  pair(10658,x-1,y+1)
  pair(10658,x+2,y+1)
 }
 for(const [i,[x,y]] of mines.entries())pair(i<4?11364:i%3?11372:11370,x,y)
 for(const [x,y] of veins)pair(11376,x,y)
 for(const [x,y] of [[49,-37],[59,-38],[37,-50],[37,-60],[23,-49],[27,-53],[50,-27],[52,-22]])keep(1276,x,y,0,2,2)
 // Each work site has a distinct silhouette and a clear approach from the road.
 function prop(id,x,y,r=0,w=1,h=1){
  for(let i=x;i<x+w;i++)for(let j=y;j<y+h;j++){
   const z=zone(i,j)
   if(z.water||z.base<=0||z.north||z.west||used.has(key(i,j))||
      trails.has(key(i,j))||reserved.some(([u,v])=>abs(u-i)<2&&abs(v-j)<2))return
  }
  pair(id,x,y,r,w,h)
 }
 for(const [x,y] of [[62,-30],[30,-62],[87,-74],[74,-87]]){
  for(const [i,j,id] of [[-6,2,637],[-6,3,1812],[-5,3,10658],[4,-4,637],[5,-4,362],[5,-5,10658],[6,1,10160],[-4,-5,309]])prop(id,x+i,y+j,1)
 }
 for(const [x,y] of [[44,-75],[75,-44]]){
  for(let n=0;n<12;n++){
   let angle=n*Math.PI/6
   let i=Math.round(6*Math.cos(angle)),j=Math.round(6*Math.sin(angle))
   if(n%3)prop(n%2?2091:1276,x+i,y+j,0,2,2)
   else prop(309,x+i,y+j)
  }
  for(const [i,j,id] of [[3,3,4027],[3,4,309],[-4,1,309],[-4,2,309],[-4,3,1812],[2,-4,1104]])prop(id,x+i,y+j,0,id===1104?2:1,1)
 }
 for(const [x,y] of [[101,-69],[69,-101]]){
  for(const [i,j,id] of [[-3,1,362],[-4,0,1812],[-3,0,362],[3,1,860],[4,1,10160],[4,0,362],[0,5,10658]])prop(id,x+i,y+j)
 }
 for(const [x,y] of [[65,20],[20,65],[89,37],[37,89],[86,69],[69,86],[93,93],[0,0]]){
  for(const [i,j,id] of [[-6,3,14475],[-5,4,10658],[6,-4,14475],[7,-3,2440],[2,6,14475],[5,5,10658]]){
   if(x+i>0)prop(id,x+i,y+j)
  }
 }
 // Camps have their own clearings, standing torches and supplies.
 for(const [x,y] of camps){
  for(const [dx,dy,id] of [[-3,-2,10658],[-3,-3,362],[-2,-3,y>0?2440:309],[4,3,10658]]){
   if(clear(x+dx,y+dy,2))pair(id,x+dx,y+dy)
  }
 }
 for(let x=0;x<118;x++)for(let y=-118;y<118;y++){
  if(!clear(x,y,5))continue
  const f=hash(x,y),canopy=Math.sin(x*.22)+Math.cos(y*.31)+Math.sin((x+y)*.37)
  if(f<(canopy>0?.28:.07)){
   if([[1,0],[0,1],[1,1]].some(([i,j])=>!clear(x+i,y+j,5)))continue
   pair(y>10?2091:hash(y,x)>.45?1278:1276,x,y,0,2,2)
  }else if(f>.82)pair(f>.94?1192:1298,x,y)
 }
 // Hill shrines, a hillside cemetery and a farmyard on the two approaches.
 for(const [u,v] of [[48,80],[80,48],[75,85],[85,75]]){
  for(let i=-4;i<=4;i+=2)for(let j=-2;j<=2;j+=2){
   const x=u+i,y=v+j
   if(clear(x,y,2)&&clear(x+1,y,2)){
    set(i===0?587:j===0?405:404,x,y)
    set(i===0?585:j===0?1192:1189,-x-1,-y-1)
   }
  }
 }
 for(const [u,v] of [[90,-65],[66,-91],[46,-69],[68,-46]]){
  for(const [i,j] of [[3,4],[4,4],[5,4],[5,3],[-4,-3],[-4,-4]]){
   const x=u+i,y=v+j
   if(clear(x,y,2)){
    set(i===3?304:i===4?362:i===5?1192:1116,x,y)
    set(i===3?10658:i===4?405:i===5?3825:404,-x-1,-y-1)
   }
  }
 }
 // Each fishing NPC is on water and has an open bank immediately beside it.
 for(const [x,y] of [[101,-73],[98,-72],[72,-101],[71,-104]]){
  assert(zone(x,y).water,key(x,y))
  assert([[1,0],[0,1],[-1,0],[0,-1]].some(([i,j])=>!zone(x+i,y+j).water),key(x,y))
 }
 const vertex=(x,y)=>{
  if(x<0){x=-x;y=-y}
  let dist=profile(x,-y)
  if(terrace(x,-y))return 58
  let ramp=(x>=90&&x<=97&&y>=-80)||(y>=-97&&y<=-90&&x<=80)
  if(dist<=0)return 58
  if(ramp&&dist<=6)return 58-Math.floor(dist/2)*8
  if(dist<=1)return 44
  if(zone(x,y).water||zone(x-1,y).water||zone(x,y-1).water||zone(x-1,y-1).water)return 26
  let z=zone(x,y)
  if(ridge.has(key(x,y))&&ridge.has(key(x-1,y))&&ridge.has(key(x,y-1)))return 54
  if(z.den<10||z.middle<11)return 36
  if(z.pit<5)return 31
  return 34+Math.round(min(1,max(0,(z.lane-2)/5))*(2*Math.sin(x/4)+2*Math.cos(y/4)+Math.sin((x+y)/2)))
 }
 function surface(x,y){
  const z=zone(x,y),v=vertex(x,y)
  if(ridge.has(key(x,y)))return [50,184,1,v]
  if(z.water&&terrace(x<0?-x-1:x,x<0?y:-y-1))return [50,175,1,v]
  if(z.water)return [2,6,50,144,1,v]
  if(z.base<0){
   if(x<0){x=-x-1;y=-y-1}
   const east=x,south=-y-1
   const bell=d(east-107,south-107),spring=d(east-92.5,south-101.5)
   if(bell<=4.4||spring<3.9){
    const r=min(bell,spring)
    return r>3.4||r<1.3?[2,26,145,1,v]:r>2.7?[137,1,v]:[173,1,v]
   }
   if(east>=106||south>=106){
    const n=max(east,south),k=min(east,south)
    const centre=min(abs(k-93.5),abs(k-100.5))
    if(n>=116||n<=107||centre<=1.5&&n<111)return [2,26,145,1,v]
    if(east>=106&&south<106)return d(east-111.5,south-93.5)<2.6?[149,1,v]:[hash(east,south)>.45?129:131,1,v]
    return centre===2.5||n===114?[137,1,v]:[(east+south)%2?173:179,1,v]
   }
   if(east>=96&&abs(east-south)<=1)return [2,26,145,1,v]
   x-=38;y+=38
   const pad=[[47,-49],[54,-49],[62,-49],[47,-63],[62,-63]].some(([a,b])=>x>=a-1&&x<=a+2&&abs(y-b)<=1)
   return pad?[2,15,179,1,v]:abs(x-55)<=2||abs(y+56)<=2||z.base>=-1.6?[2,26,145,1,v]:[173,1,v]
  }
  if(z.north||z.west||z.river<6&&z.path&&z.den>11&&z.middle>12)return [2,26,145,1,v]
  if(z.den<10||z.middle<11)return [abs(min(z.den,z.middle)-7)<1?137:175,1,v]
  const a=x>=0?x:-x-1,b=x>=0?y:-y-1
  if(z.pit<7)return [hash(a,b)>.55?137:175,1,v]
  if(z.dock<6.5)return [hash(a,b)>.33?149:173,1,v]
  if(min(d(a-44,b+75),d(a-75,b+44))<6.5)return [hash(a,b)>.66?149:129,1,v]
  if(trails.has(x>=0?key(x,y):key(-x-1,-y-1)))return [149,1,v]
  if(z.path)return [z.lane<1.5?145:173,1,v]
  if(x*y>0 && z.river>9 && z.middle>25)return [hash(x>>2,y>>2)>.55?175:137,1,v]
  if(camps.some(([a,b])=>d(abs(x)-a,(x>=0?y:-y)-b)<4.6))return [149,1,v]
  if(z.dock<5.5||z.river<5.5)return [149,1,v]
  if(z.pit<6)return [hash(x,y)>.5?137:175,1,v]
  return [Math.cos(x/6)+Math.sin(y/5)>.4?129:y*x>0?130:131,1,v]
 }
 // Two different sets of landscape materials, with matched approaches to the peaks.
 const rgb=n=>[1,n>>16&255,n>>8&255,n&255,0]
 const palette=[0x50404a,0x332f3b,0x844236,0x586d43,0x79a750,0x457350,0x8298ad,0xc3dbdc,0x304143,0x236154,0x614936]
 for(const [i,c] of palette.entries())await emit(2,1,229+i,Buffer.from(rgb(c)))
 for(const [i,c] of [0xff4913,0xffae23,0x4ab5ce,0x78d2e8].entries())await emit(2,4,410+i,Buffer.from(rgb(c)))
 const peak=(x,y)=>min(1,max(0,(min(x,y)-29)/50))
 function alpine(x,y){
  const u=Math.abs(x+.5),v=Math.abs(y+.5)
  if(x*y<=0||min(u,v)<33)return 0
  const r=d(u-93,v-93),angle=Math.atan2(v-93,u-93)
  const ravine=abs(r-14-1.7*Math.sin(angle*6))
  const brook=abs(u-70-6*Math.sin(v/6)-1.6*Math.sin(v/2))
  const fork=abs(v-68-6*Math.cos(u/9))
  const bridge=min(abs(u-93),abs(v-93),abs(u-52),abs(v-52),abs(u-v))
  if(bridge<3.5||r<11||veins.some(([a,b])=>d(a-u,b-v)<4))return 0
  if(min(ravine,brook,fork)<1.5 && max(u,v)<108)return x>0?411+(hash(x,y)>.68):413+(hash(x,y)>.7)
  return 0
 }
 const rawSurface=surface
 function dressed(x,y){
  let row=rawSurface(x,y),v=row.at(-1),z=zone(x,y)
  if(z.base<0||z.water||z.north||z.west||z.middle<12||z.dock<5)return row
  const u=abs(x+.5),w=abs(y+.5),dark=x+y>65||x+y>=-65&&x<y
  const a=x*y>0?peak(u,w):0
  const height=v+Math.round(a*(28+Math.sin(u/5)*3+Math.cos(w/6)*3))
  row[row.length-1]=height
  if(a>0&&row[0]!==50){
   const stream=alpine(x,y)
   if(stream)return [2,stream,50,dark?314:317,1,height]
  }
  if(row[0]===50||z.path||z.pit<7||trails.has(key(x<0?-x-1:x,x<0?-y-1:y)))return row
  const crag=d(u-93,w-93),band=Math.sin(x/4)+Math.cos(y/5)+.55*Math.sin((x+y)/2)
  if(a>.54){
   if(crag<10)return [dark?(crag<6?312:314):(crag<6?318:319),1,height]
   return [dark?(band>0?313:312):(band>.25?319:318),1,height]
  }
  return [dark?(band>1?314:band<-.4?313:312):(band>1?315:band<-.65?317:316),1,height]
 }
 // The cavern is in a separate, complete 7x7 group of source map regions.
 // Its origin is exactly 640 east and 6656 north of the surface origin.
 const cx=3040,cy=9760,underground=new Set()
 function cavernShape(x,y){
  const u=abs(x),v=abs(y)
  const diagonal=abs(u-v-3*Math.sin(u/10))*.71-4
  const ring=abs(d(x,y)-66-4*Math.sin((x+y)/11))-4
  const cross=min(abs(x+3*Math.sin(y/9)),abs(y-4*Math.cos(x/10)))-3.6
  let r=min(d(x,y)-15,d(u-89,v-91)-15,d(u-72,v-72)-9,d(u-56,v-54)-16,
      d(u-32,v-32)-11,d(u-65,v)-12,d(u,v-65)-12,d(u-44,v-44)-8,
      min(d(u-60,v-27),d(u-27,v-60))-9,
      max(diagonal,max(u,v)-94),ring,max(cross,max(u,v)-67))
  return max(r+.72*Math.sin(x*.55)*Math.cos(y*.33),max(u,v)-108)
 }
 function cave(x,y){
  const r=cavernShape(x,y)
  if(r>0){
   if(r<1.6&&hash(x,y)>.53)put(3825,x+cx,y+cy)
   return [50,184,1,r>2?64:r>1?49:40]
  }
  const ore=min(abs(x),abs(y))<15
  const floor=ore?(r>-2?137:175):x>0&&y>0?(r>-3?314:313):x>0?(r>-3?317:321):y>0?(r>-2?318:320):(r>-2?315:317)
  return [floor,1,34]
 }
 function below(id,x,y,w=1){
  for(let i=0;i<w;i++)for(let j=0;j<w;j++)assert(cavernShape(x+i,y+j)<=0,'cave prop '+key(x+i,y+j))
  assert(!underground.has(key(x,y)));underground.add(key(x,y))
  put(id,cx+x,cy+y)
 }
 for(const i of [-1,1]){
  // Four gem mines on the ring and iron/gold on the descent.
  for(const [x,y] of [[65*i,0],[0,65*i]]){
   for(const [j,k,id] of [[6,4,11380],[7,2,11381],[-6,-4,11380],[-7,-2,11381],[-4,6,11374],[4,-6,11372],[0,8,10658],[0,-8,10658],[5,6,30015]])below(id,x+j,y+k,id===30015?2:1)
  }
  for(const j of [-1,1]){
   below(11376,8*i,7*j);below(11376,86*i,85*j)
   for(const [x,y,id] of [[32,27,11370],[27,32,11372],[70,68,11364],[68,70,11370],[60,58,11374],[59,49,11380],[77,74,10658],[51,60,10658]])below(id,x*i,y*j)
   const cluster=i===1&&j===-1?2073:i===1?30852:j===1?30015:2091
   for(const [x,y] of [[46,55],[61,43],[54,63],[96,96],[83,99],[98,86]])below(cluster,x*i,y*j,2)
   for(const [x,y]of [[51,50],[58,63],[66,56],[54,42],[87,99],[94,82],[82,88]])below(i>0&&j>0?404:i>0?1204:1166,x*i,y*j)
  }
 }
 function encodeLocs(list){
  let bytes=[],id=-1,last=0
  function smart(n){assert(n>=0&&n<32768);if(n<128)bytes.push(n);else bytes.push(128+(n>>8),n&255)}
  for(let o of list.sort((a,b)=>a.id-b.id||a.loc-b.loc)){
   if(o.id!==id){if(id!==-1)smart(0);smart(o.id-id);last=0;id=o.id}
   smart(o.loc-last+1);last=o.loc;bytes.push(o.attr)
  }
  if(id!==-1)smart(0)
  smart(0);return Buffer.from(bytes)
 }
 // The tactical map is sampled from the same terrain rows the server loads.
 const atlas=[new Uint8Array(240*240*4),new Uint8Array(240*240*4)]
 function dot(below,x,y,color){
  const size=240
  if(x<0||y<0||x>=size||y>=size)return
  const i=4*((size-1-y)*size+x),a=atlas[+below]
  a[i]=color>>16;a[i+1]=color>>8;a[i+2]=color;a[i+3]=255
 }
 async function build(rx,ry,below){
  let m=await c.getArchiveByName(5,'m'+rx+'_'+ry),l=await c.getArchiveByName(5,'l'+rx+'_'+ry)
  if(!m||!l)return
  const data=[]
  for(let x=0;x<64;x++)for(let y=0;y<64;y++){
   let row=below?cave(rx*64+x-cx,ry*64+y-cy):dressed(rx*64+x-2400,ry*64+y-3104)
   const tint={312:0x4b404b,313:0x382e3a,314:0x89402f,315:0x698843,316:0x82ab56,317:0x457958,318:0x829bab,319:0xd4e6e8,320:0x37575e,321:0x306357,129:0x62854e,130:0x547853,131:0x667e48,137:0x907965,175:0x79695b,149:0xada16a,145:0xc8b67f,173:0x9e8f65,179:0xac8b64,184:0x262a27,144:0x2e728c}
   dot(below,rx*64+x-(below?2920:2280),ry*64+y-(below?9640:2984),
    row[0]===2&&row[1]>=411?(row[1]<413?0xff6824:0x63cce4):tint[row.at(-3)]??0x776344)
   for(let i=0;i<row.length-1;i++)data.push(row[i]>>8,row[i]&255)
   data.push(row.at(-1))
  }
  for(let i=0;i<12288;i++)data.push(0,0)
  await emit(5,m.archive,0,Buffer.from(data))
  await emit(5,l.archive,0,encodeLocs(land.get(key(rx,ry))??[]))
 }
 for(let rx=34;rx<=40;rx++)for(let ry=45;ry<=51;ry++)await build(rx,ry,false)
 for(let rx=44;rx<=50;rx++)for(let ry=149;ry<=155;ry++)await build(rx,ry,true)
 for(const [k,list] of land){
  const [rx,ry]=k.split(',').map(Number),b=ry>=149
  for(const {id,loc} of list){
   const x=rx*64+(loc>>6)-(b?2920:2280),y=ry*64+(loc&63)-(b?9640:2984)
   if([2091,1276,1278].includes(id)){dot(b,x,y,0x25462b);dot(b,x+1,y,0x304e36);dot(b,x,y+1,0x3f633b)}
   if(id>=15460&&id<=15467){
    const n=[2,4,6,3][(id-15460)%4]
    for(let i=0;i<n;i++)for(let j=0;j<n;j++)dot(b,x+i,y+j,id<15464?0x4773b5:0xad4342)
   }
   if(id===1282||id===30852||id===404||id===405)dot(b,x,y,0x251b23)
   if(id===11380||id===11381)dot(b,x,y,0x5fffe4)
   if(id===15447||id===4409)dot(b,x,y,id===4409?0xe2d3ae:0x343433)
   if(id>=11364&&id<=11376)dot(b,x,y,0xb8e1ec)
  }
 }
 await mkdir('../rsprox/guest-build/local',{recursive:true})
 for(const [i,size]of [240,240].entries())await writeFile('../rsprox/guest-build/local/map'+i+'.png',encodePNG(size,size,atlas[i]))
 const locs=await c.getArchive(2,6)
 const raw=Buffer.from(locs.getFile(15439).data).toString('latin1')
 assert(raw.includes('Workbench space'))
 await emit(2,6,15439,Buffer.from(raw.replace('Workbench space','Building plot'),'latin1'))
 // The defence sites reuse unused workshop variants from this local cache.
 const str=s=>[...Buffer.from(s,'latin1'),0]
 await emit(2,6,15447,Buffer.from([5,1,5,108,2,...str("Cliff"),65,0,184,66,1,72,67,0,175,0]))
 for(const [i,[title,model]] of [['Defence plot',12658],['Barbed ballista',2225],['Frost crystal',9721],
   ['Flame brazier',10991],['Venom cannon',2328],['Spiked trap',1731],['Healing totem',1789]].entries()){
   const w=2
   const ops=i?[30,...str('Inspect'),31,...str('Attack'),32,...str('Repair'),33,...str('Upgrade')]:[30,...str('Build'),31,...str('Build ballista')]
   await emit(2,6,15440+i,Buffer.from([5,1,model>>8,model&255,2,...str(title),14,w,15,w,65,0,w===2?82:128,66,0,128,67,0,w===2?82:128,...ops,0]))
 }
 for(const lit of [0,1]){
  const model=lit?2260:10991
  await emit(2,6,15448+lit,Buffer.from([5,1,model>>8,model&255,2,...str(lit?'Lit beacon':'Watch beacon'),17,18,30,...str(lit?'Extinguish':'Light'),31,...str('Inspect'),0]))
 }
 for(const [i,team] of ['Saradomin','Zamorak'].entries()){
  await emit(2,6,15450+i,Buffer.from([5,1,7,18,2,...str(team+' core'),14,2,15,2,65,0,186,66,0,192,67,0,186,30,...str('Inspect'),31,...str('Attack'),0]))
 }
 console.log('Frontier: 220x220 field with corner citadels, same-scale underworld,', [...land.values()].flat().length,'static objects')
}

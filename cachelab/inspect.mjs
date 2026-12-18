import {cache,model,Item,Obj,NPC,Animation,Sprites} from './archive.mjs'
for(const i of [0,1,2,3,4,5,6,7,8,9,13,14])console.log(i,(await cache.getArchives(i)).length)
for(const i of [1163,1127,1079,1201,4587,4151,2497,861,1381,10551,385]){
 const it=await Item.load(cache,i);console.log(i,it.name,it.inventoryModel,it.maleModel,it.maleModel1,it.maleModel2,it.recolorFrom,it.recolorTo)
 const m=await model(it.maleModel>0?it.maleModel:it.inventoryModel)
 if(i===1163)console.log(Object.keys(m))
 console.log('mesh',m.vertexPositionsX?.length,m.faceColors?.length)
}
console.log(await Obj.load(cache,1276))
for(const i of [808,819,824])console.log(i,(await Animation.load(cache,i)).frameIDs?.slice(0,3))
console.log((await Sprites.load(cache,138)).width)

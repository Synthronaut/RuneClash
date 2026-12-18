import {bases,clampFocus} from './field.mjs'

export const tabs=['Combat','Inventory','Prayer','Magic','Equipment','Skills']

// Camera state belongs to the viewer, independent of the position of any unit.
export class Camera {
  yaw=0
  pitch=Math.PI/3
  distance=30
  fov=Math.PI/4
  constructor(focus=bases[0]){this.focus=clampFocus(focus)}
  pan(right,down){
    const c=Math.cos(this.yaw),s=Math.sin(this.yaw)
    this.focus=clampFocus({x:this.focus.x+right*c+down*s,y:this.focus.y-right*s+down*c})
  }
  drag(dx,dy){
    this.yaw-=dx*.007
    this.pitch=Math.min(1.47,Math.max(.37,this.pitch+dy*.006))
  }
  zoom(delta){this.distance=Math.min(64,Math.max(6,this.distance*Math.exp(delta*.001)))}
  project(p,w,h){
    const dx=p.x-this.focus.x,dy=p.y-this.focus.y
    const c=Math.cos(this.yaw),s=Math.sin(this.yaw)
    const across=c*dx-s*dy,down=s*dx+c*dy
    const depth=this.distance-down*Math.cos(this.pitch)
    if(depth<=0)return null
    const scale=h/(2*Math.tan(this.fov/2)*depth)
    return {x:w/2+across*scale,y:h/2+down*Math.sin(this.pitch)*scale}
  }
  ground(x,y,w,h){
    const f=h/(2*Math.tan(this.fov/2))
    const v=(y-h/2)/f
    const divisor=Math.sin(this.pitch)+v*Math.cos(this.pitch)
    if(divisor<=0)return null
    const down=v*this.distance/divisor
    const across=(x-w/2)/f*(this.distance-down*Math.cos(this.pitch))
    const c=Math.cos(this.yaw),s=Math.sin(this.yaw)
    return {x:this.focus.x+across*c+down*s,y:this.focus.y-across*s+down*c}
  }
  tile(x,y,w,h){
    const p=this.ground(x,y,w,h)
    return p&&{x:Math.round(p.x)||0,y:Math.round(p.y)||0}
  }
  outline(tile,w,h){
    return [[-.5,-.5],[.5,-.5],[.5,.5],[-.5,.5]].map(([dx,dy])=>
      this.project({x:tile.x+dx,y:tile.y+dy},w,h))
  }
}

// Minimap spans the whole battlefield and stays north-up while the camera rotates.
export function bindControls({world,map,camera,player,openTab,interact}){
  const controller=new AbortController()
  function listen(el,event,fn){
    el.addEventListener(event,fn,{signal:controller.signal,passive:false})
  }
  const point=(el,e)=>{
    const {width,height,left,top}=el.getBoundingClientRect()
    return [e.clientX-left,e.clientY-top,width,height]
  }
  let rotation=null,edge=null,mapPan=false
  const stop=()=>{rotation=null;edge=null;mapPan=false}
  for(const el of [world,map])listen(el,'contextmenu',e=>e.preventDefault())
  listen(world,'pointerdown',e=>{
    const p=camera.tile(...point(world,e))
    if(e.button===2&&p)player.moveTo(p)
    if(e.button===0&&p)interact?.(p)
    if(e.button===1){
      e.preventDefault()
      world.setPointerCapture(e.pointerId)
      edge=null
      rotation={x:e.clientX,y:e.clientY}
    }
  })
  listen(world,'pointermove',e=>{
    if(rotation){
      camera.drag(e.clientX-rotation.x,e.clientY-rotation.y)
      rotation={x:e.clientX,y:e.clientY}
    }else edge=point(world,e)
  })
  listen(world,'pointerleave',()=>{edge=null})
  listen(world,'wheel',e=>{e.preventDefault();camera.zoom(e.deltaY)})
  function onMap(e){
    const [x,y,w,h]=point(map,e)
    const p={x:(x/w-.5)*120,y:(y/h-.5)*120}
    if(mapPan)camera.focus=clampFocus(p)
    else if(e.button===2)player.moveTo({x:Math.round(p.x),y:Math.round(p.y)})
  }
  listen(map,'pointerdown',e=>{
    edge=null
    if(e.button===0){
      mapPan=true
      map.setPointerCapture(e.pointerId)
    }
    onMap(e)
  })
  listen(map,'pointermove',e=>{if(mapPan)onMap(e)})
  for(const type of ['pointerup','pointercancel','blur'])listen(window,type,stop)
  listen(window,'keydown',e=>{
    if(e.target.isContentEditable||e.target.closest?.('input,textarea,select')||
       e.ctrlKey||e.metaKey||e.altKey||e.repeat)return
    if(/^[1-6]$/.test(e.key))openTab(tabs[Number(e.key)-1])
  })
  return {
    update(ms){
      if(!edge||rotation||mapPan)return
      const [x,y,w,h]=edge
      const dir=(a,b)=>a<12?-1:a>b-12?1:0
      const dx=dir(x,w),dy=dir(y,h)
      const speed=Math.min(50,ms)*.026/(Math.hypot(dx,dy)||1)
      if(dx||dy)camera.pan(dx*speed,dy*speed)
    },
    dispose(){stop();controller.abort()}
  }
}

// Grid coordinates increase east and south. The origin is the central crossing.
export const TICK_MS = 600
export const bases = [{x:-42,y:32}, {x:42,y:-32}]
export const lanes = [
  [bases[0], {x:-42,y:8}, {x:-39,y:-24}, {x:-31,y:-40}, {x:0,y:-36}, bases[1]],
  [bases[0], {x:-20,y:14}, {x:0,y:0}, {x:20,y:-14}, bases[1]],
  [bases[0], {x:0,y:36}, {x:31,y:40}, {x:39,y:24}, {x:42,y:-8}, bases[1]]
]
const key=({x,y})=>x+','+y
const delta=(a,b)=>Math.max(Math.abs(a.x-b.x),Math.abs(a.y-b.y))
export function inside({x,y}){
  return Math.max(Math.abs(4*x-3*y),Math.abs(3*x+4*y))<=300
}

// Rotate into the two axes of the diamond to clamp panning along its edges.
export function clampFocus({x,y}){
  const limit=n=>Math.max(-300,Math.min(300,n))
  const a=limit(4*x-3*y), b=limit(3*x+4*y)
  return {x:(4*a+3*b)/25,y:(4*b-3*a)/25}
}

const directions=[[-1,0],[1,0],[0,1],[0,-1],[-1,1],[1,1],[-1,-1],[1,-1]]
export class Field {
  blocked=new Set()
  open(p){
    return Number.isInteger(p.x)&&Number.isInteger(p.y)&&inside(p)&&!this.blocked.has(key(p))
  }
  block(p,solid=true){
    if(solid)this.blocked.add(key(p))
    else this.blocked.delete(key(p))
  }
  allows(a,b){
    if(!this.open(b)||delta(a,b)!==1)return false
    return a.x===b.x||a.y===b.y||
      (this.open({x:b.x,y:a.y})&&this.open({x:a.x,y:b.y}))
  }
  route(start,end){
    if(!this.open(start)||!this.open(end))return null
    const queue=[start], parent=new Map([[key(start),null]])
    for(let n=0;n<queue.length;n++){
      const a=queue[n]
      if(delta(a,end)===0){
        const path=[]
        for(let b=a;b!==start;b=parent.get(key(b)))path.push(b)
        return path.reverse()
      }
      for(const [dx,dy] of directions){
        const b={x:a.x+dx,y:a.y+dy}
        if(parent.has(key(b))||!this.allows(a,b))continue
        parent.set(key(b),a)
        queue.push(b)
      }
    }
    return null
  }
}

export class Walker {
  running=false
  destination=null
  path=[]
  elapsed=0
  constructor(field,spawn=bases[0]){
    if(!field.open(spawn))throw Error('Invalid spawn')
    this.field=field
    this.tile={...spawn}
    this.trace=[this.tile]
  }
  moveTo(p){
    const path=this.field.route(this.tile,p)
    if(!path)return false
    this.path=path
    this.destination=path.at(-1)??null
    return true
  }
  tick(){
    this.trace=[this.tile]
    for(let i=0;i<(this.running?2:1)&&this.path.length;i++){
      if(!this.field.allows(this.tile,this.path[0])){
        this.path=this.field.route(this.tile,this.destination)??[]
        if(!this.path.length)break
      }
      this.tile=this.path.shift()
      this.trace.push(this.tile)
    }
    if(!this.path.length)this.destination=null
  }
  advance(ms){
    if(!Number.isFinite(ms)||ms<0)throw Error('Invalid time')
    this.elapsed+=ms
    while(this.elapsed>=TICK_MS){
      this.tick()
      this.elapsed-=TICK_MS
    }
  }
  // Interpolate each legal step separately so a two-step turn stays on the path.
  position(){
    const t=this.elapsed/TICK_MS*(this.trace.length-1), i=Math.floor(t)
    const a=this.trace[i], b=this.trace[i+1]??a
    return {x:a.x+(b.x-a.x)*(t-i),y:a.y+(b.y-a.y)*(t-i)}
  }
}

import test from 'node:test'
import assert from 'node:assert/strict'
import {Field,Walker,bases,inside,lanes} from './field.mjs'
import {Camera} from './input.mjs'

test('opposite corner bases with three connected lanes inside a diamond',()=>{
  const field=new Field()
  assert.ok(bases[0].x<0&&bases[0].y>0)
  assert.deepEqual(bases[1],{x:-bases[0].x,y:-bases[0].y})
  for(const p of [{x:48,y:-36},{x:36,y:48},{x:-48,y:36},{x:-36,y:-48}]){
    assert(inside(p))
    assert(!inside({x:p.x+Math.sign(p.x),y:p.y}))
  }
  for(const lane of lanes){
    assert.deepEqual(lane[0],bases[0])
    assert.deepEqual(lane.at(-1),bases[1])
    for(let i=1;i<lane.length;i++)assert(field.route(lane[i-1],lane[i])?.length)
  }
})
test('one walking step or two running steps per 600 ms',()=>{
  const p=new Walker(new Field(),{x:0,y:0})
  p.moveTo({x:4,y:-4})
  p.advance(599)
  assert.deepEqual(p.tile,{x:0,y:0})
  p.advance(1)
  assert.deepEqual(p.tile,{x:1,y:-1})
  p.running=true
  p.advance(600)
  assert.deepEqual(p.tile,{x:3,y:-3})
  p.advance(300)
  assert.deepEqual(p.position(),{x:2,y:-2})
  p.advance(300)
  assert.deepEqual(p.tile,{x:4,y:-4})
  assert.equal(p.destination,null)
})
test('a newly blocked corner forces a reroute',()=>{
  const f=new Field(),p=new Walker(f,{x:0,y:0})
  p.moveTo({x:1,y:1})
  f.block({x:1,y:0})
  p.advance(600)
  assert.deepEqual(p.tile,{x:0,y:1})
  p.advance(600)
  assert.deepEqual(p.tile,{x:1,y:1})
  assert(!p.moveTo({x:1,y:0}))
})
test('camera stays across the map and clicks resolve to the correct tile at different angles',()=>{
  const p=new Walker(new Field()),cam=new Camera(bases[1])
  p.moveTo({x:0,y:0})
  p.advance(4200)
  assert.deepEqual(cam.focus,bases[1])
  for(const [w,h] of [[1280,720],[2560,1440],[800,800]]){
    for(const yaw of [0,.34,1.57,3.14,-1]){
      cam.yaw=yaw
      for(const pitch of [.37,.9,1.47]){
        cam.pitch=pitch
        const tile={x:40,y:-34}
        const {x,y}=cam.project(tile,w,h)
        assert.deepEqual(cam.tile(x,y,w,h),tile)
        assert.equal(cam.outline(tile,w,h).length,4)
      }
    }
  }
})

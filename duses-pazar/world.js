import * as T from 'three'
import {markets} from './economy.js'
import {town} from './town.js'
import {localPoint, person, stall} from './market.js'

// Convert from the plaza into a stall's rotated local coordinates.
function relative(point,market) {
  const x = point.x-market.x, z = point.z-market.z
  const c = Math.cos(market.yaw), s = Math.sin(market.yaw)
  return {side:x*c-z*s, front:x*s+z*c}
}

function clear(point) {
  return Math.abs(point.x)<9.25 && point.z<15.5 && point.z> -15 &&
    !markets.some(m=>{
      const {side,front} = relative(point,m)
      if(Math.abs(side)>3.07) return false
      return front> -1.74 && front<(Math.abs(side)>.69 ? 2.78 : 1.77)
    }) &&
    ![-16,-5,5.6,13].some(z=>Math.hypot(Math.abs(point.x)-8.1,point.z-z)<.58) &&
    ![-12.8,-3.6,6.5,12].some(z=>Math.hypot(Math.abs(point.x)-6.7,point.z-z)<.64)
}

const routes = [
  [-2.15,-1,1,-10], [1.2,-2,-2.4,-12], [-1.1,-13.4,3.4,-12],
  [-6,10,6,11], [-1.34,5.4,.4,-1.5], [-4,-4.9,4.4,-3.2],
  [-2,13,4.63,7], [4.21,-14,-4.33,-14],
]

export function createWorld(canvas,labels,paused,visit) {
  const renderer = new T.WebGLRenderer({canvas,antialias:false,alpha:false})
  renderer.shadowMap.enabled = true
  renderer.shadowMap.type = T.BasicShadowMap
  renderer.shadowMap.autoUpdate = false
  renderer.shadowMap.needsUpdate = true
  const scene = new T.Scene()
  scene.fog = new T.FogExp2('#ffefd8',.014)
  const camera = new T.PerspectiveCamera(63,1,.045,130)
  camera.position.set(0,1.73,8.6)
  camera.rotation.order = 'YXZ'
  let yaw = 0, pitch = -.025
  const sun = new T.DirectionalLight('#fff0d1',2.37)
  sun.position.set(-10,19,8)
  sun.target.position.set(0,0,-3)
  sun.castShadow = true
  sun.shadow.mapSize.set(2048,2048)
  Object.assign(sun.shadow.camera,{left:-20,right:20,bottom:-22,top:22,near:.5,far:55})
  sun.shadow.normalBias = .028
  sun.shadow.bias = -.0002
  sun.shadow.radius = 2
  scene.add(sun,sun.target,new T.HemisphereLight('#fffbff','#ffdec9',1.96))
  town(scene)
  const vendors = markets.map((market,i)=>{
    stall(scene,i)
    const model = person(scene,i,true)
    model.group.position.copy(localPoint(market,0,.02))
    model.group.rotation.y = market.yaw
    return model
  })
  const people = routes.map((_,i)=>person(scene,i+2))
  const buyer = person(scene,8)
  const counter = localPoint(markets[3],0,2.3)
  let elapsed = 0, cycle = 0, step = 0, closest = -1
  const keys = new Set()
  let dragged = false, down = false
  function release() {
    keys.clear()
    down = false
    if(document.pointerLockElement) document.exitPointerLock()
  }
  window.addEventListener('blur',release)
  window.addEventListener('keydown',e=>{
    if(!paused()) keys.add(e.code)
  })
  window.addEventListener('keyup',e=>keys.delete(e.code))
  canvas.addEventListener('mousedown',e=>{
    if(e.button!==0 || paused()) return
    down = true
    dragged = false
  })
  window.addEventListener('mouseup',e=>{
    if(!dragged && down && !paused() && e.target===canvas && !document.pointerLockElement) {
      canvas.requestPointerLock?.()?.catch(()=>{})
    }
    down = false
  })
  window.addEventListener('mousemove',e=>{
    if(paused() || (!down && !document.pointerLockElement)) return
    dragged = true
    yaw -= e.movementX*.0028
    pitch = T.MathUtils.clamp(pitch-e.movementY*.0028,-1.09,1.05)
  })
  let lowDetail = false
  function resize() {
    camera.aspect = innerWidth/innerHeight
    camera.fov = camera.aspect<1.4 ? 73 : 63
    camera.updateProjectionMatrix()
    const pixels = lowDetail ? 365000 : 2073600
    renderer.setPixelRatio(Math.min(devicePixelRatio,1.5,Math.sqrt(pixels/(innerWidth*innerHeight))))
    renderer.setSize(innerWidth,innerHeight,false)
  }
  window.addEventListener('resize',resize)
  resize()

  function move(dt) {
    const p = camera.position
    const axis = (a,b) => Number(keys.has(a))-Number(keys.has(b))
    yaw += axis('ArrowLeft','ArrowRight')*dt*1.93
    const dir = new T.Vector3(axis('KeyD','KeyA'),0,axis('KeyS','KeyW') || axis('ArrowDown','ArrowUp'))
    dir.normalize().applyAxisAngle(new T.Vector3(0,1,0),yaw)
    const speed = keys.has('ShiftLeft')?6.7:4.17
    dir.multiplyScalar(dt*speed)
    if(clear({x:p.x+dir.x,z:p.z})) p.x+=dir.x
    if(clear({x:p.x,z:p.z+dir.z})) p.z+=dir.z
    step += dir.length()*2.3
    p.y = 1.73+Math.sin(step)*.031
    camera.rotation.set(pitch,yaw,0)
    camera.updateMatrixWorld()
    closest = -1
    let best = 4.38
    markets.forEach((m,i)=>{
      const {side,front} = relative(p,m)
      const dist = Math.hypot(side,front)
      if(dist<best && front>.75) {
        closest = i
        best = dist
      }
      const v = localPoint(m,0,1.51)
      v.y = 3.38
      v.project(camera)
      const label = labels[i]
      label.hidden = v.z>1 || v.z<0 || Math.abs(v.x)>1.09 || Math.abs(v.y)>1.03 || dist>23
      if(label.hidden) return
      const size = T.MathUtils.clamp(11/dist,.7,1.12)
      label.style.transform = `translate(${(v.x+1)*innerWidth/2}px,${(1-v.y)*innerHeight/2}px) translate(-50%,-50%) scale(${size})`
      label.style.zIndex = Math.floor(25-dist)
    })
    return dir.length()>0
  }
  function walk(model,x,z,angle,moving=true) {
    const {group,torso,legs} = model
    group.visible = Math.hypot(x-camera.position.x,z-camera.position.z)>.98
    group.position.set(x,0,z)
    group.rotation.y = angle
    const swing = moving?Math.sin(elapsed*7+x):0
    legs[0].rotation.x = swing*.47
    legs[1].rotation.x = -swing*.47
    torso.position.y = Math.abs(swing)*.045
  }
  let slowFrames = 0, lastMotion = 0
  function tick(dt) {
    elapsed+=dt
    const turning = camera.rotation.y!==yaw || camera.rotation.x!==pitch || keys.has('ArrowLeft') || keys.has('ArrowRight')
    const moving = move(dt)
    // Software WebGL can struggle at full desktop resolution. Keep text and
    // the stationary view sharp while prioritising control latency in motion.
    if(!lowDetail && dt>.062) slowFrames++
    if(moving || turning) lastMotion = elapsed
    const reduce = slowFrames>=3 && elapsed-lastMotion<.35
    if(reduce!==lowDetail) {
      lowDetail = reduce
      resize()
    }
    vendors.forEach(({torso},i)=>{
      torso.rotation.y = Math.sin(elapsed+i)*.14
      torso.position.y = Math.sin(elapsed*2.1+i)*.019
    })
    routes.forEach(([x,z,endX,endZ],i)=>{
      const dx=endX-x, dz=endZ-z
      const phase=(elapsed*1.08/Math.hypot(dx,dz)+i*.471+.27)%2
      const t = 1-Math.abs(phase-1)
      walk(people[i],x+dx*t,z+dz*t,Math.atan2(dx,dz)+(phase>1?Math.PI:0))
    })
    const was = cycle
    cycle = (cycle+dt)%7
    const t = Math.min(1,cycle/3,(7-cycle)/3)
    walk(buyer,counter.x-3.2*(1-t),counter.z+2.95*(1-t),markets[3].yaw+(cycle<4?Math.PI:0),t<1)
    if(was<3 && cycle>=3) visit()
    renderer.render(scene,camera)
    return {moving,closest}
  }
  return {tick, release, current:()=>closest}
}

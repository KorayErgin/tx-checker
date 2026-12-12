import * as T from 'three'
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js'

let seed = 496
export function random() {
  seed = (seed * 16807) % 2147483647
  return seed / 2147483647
}
export const pick = colors => colors[Math.floor(random() * colors.length)]
export const tau = Math.PI*2
const cube = new T.BoxGeometry()
const soft = new RoundedBoxGeometry(1,1,1,1,.19)
const rock = new T.IcosahedronGeometry(.5)
const ball = new T.IcosahedronGeometry(.5,1)
const cylinders = new Map()
const material = new T.MeshLambertMaterial({vertexColors:true})
const matrix = new T.Matrix4(), scale = new T.Vector3(), position = new T.Vector3()
const orientation = new T.Quaternion(), euler = new T.Euler(), normal = new T.Matrix3()
const point = new T.Vector3(), color = new T.Color()

// Static scenery is baked into a few vertex-coloured meshes, not a draw per fruit.
export class Batch {
  positions = []
  normals = []
  colors = []
  indices = []
  basis = new T.Matrix4()
  at(x,y,z,yaw,build) {
    const parent = this.basis
    this.basis = new T.Matrix4().makeRotationY(yaw).setPosition(x,y,z).premultiply(parent)
    build()
    this.basis = parent
  }
  add(shape,c,x,y,z,w,h,d,rx=0,ry=0,rz=0) {
    matrix.compose(position.set(x,y,z),orientation.setFromEuler(euler.set(rx,ry,rz,'YXZ')),scale.set(w,h,d))
    matrix.premultiply(this.basis)
    normal.getNormalMatrix(matrix)
    color.set(c)
    const start = this.positions.length / 3
    const vertices = shape.attributes.position
    for (let i=0;i<vertices.count;i++) {
      point.fromBufferAttribute(vertices,i).applyMatrix4(matrix)
      this.positions.push(point.x,point.y,point.z)
      point.fromBufferAttribute(shape.attributes.normal,i).applyNormalMatrix(normal)
      this.normals.push(point.x,point.y,point.z)
      this.colors.push(color.r,color.g,color.b)
    }
    const index = shape.index
    for (let i=0;i<(index?.count ?? vertices.count);i++) this.indices.push(start+(index ? index.getX(i) : i))
  }
  box(...args) { this.add(cube,...args) }
  rounded(...args) { this.add(soft,...args) }
  blob(...args) { this.add(rock,...args) }
  ball(...args) { this.add(ball,...args) }
  tube(c,x,y,z,top,bottom,height,sides=10,rx=0,ry=0,rz=0) {
    const key = `${top/bottom}:${sides}`
    if (!cylinders.has(key)) cylinders.set(key,new T.CylinderGeometry(top/bottom,1,1,sides))
    this.add(cylinders.get(key),c,x,y,z,bottom,height,bottom,rx,ry,rz)
  }
  beam(c,a,b,r) {
    const line = new T.Vector3(...b).sub(new T.Vector3(...a))
    this.box(c,...a.map((n,i)=>(n+b[i])/2),r,r,line.length(),
      -Math.asin(line.y/line.length()),Math.atan2(line.x,line.z))
  }
  mesh(parent,cast=true) {
    const geo = new T.BufferGeometry()
    for (const [key, values] of [['position',this.positions],['normal',this.normals],['color',this.colors]]) {
      geo.setAttribute(key,new T.Float32BufferAttribute(values,3))
    }
    geo.setIndex(this.indices)
    const mesh = new T.Mesh(geo,material)
    mesh.castShadow = cast
    mesh.receiveShadow = true
    parent.add(mesh)
    return mesh
  }
}

function texture(size, draw) {
  const canvas = document.createElement('canvas')
  canvas.width = canvas.height = size
  draw(canvas.getContext('2d'))
  const tex = new T.CanvasTexture(canvas)
  tex.colorSpace = T.SRGBColorSpace
  return tex
}

const shade = new T.MeshBasicMaterial({
  transparent:true, depthWrite:false,
  map:texture(64,ctx=>{
    const g = ctx.createRadialGradient(32,32,0,32,32,32)
    g.addColorStop(0,'#482120a0')
    g.addColorStop(.6,'#48212048')
    g.addColorStop(1,'#48212000')
    ctx.fillStyle = g
    ctx.fillRect(0,0,64,64)
  })
})
const plane = new T.PlaneGeometry(1,1)
export function shadow(parent,x,z,w,d,yaw=0) {
  const mesh = new T.Mesh(plane,shade)
  mesh.rotation.set(-Math.PI/2,yaw,0,'YXZ')
  mesh.position.set(x,.012,z)
  mesh.scale.set(w,d,1)
  parent.add(mesh)
}

export function street(scene) {
  const map = texture(1024,ctx=>{
    ctx.fillStyle = '#c3aa91'
    ctx.fillRect(0,0,1024,1024)
    const rect = (x,y,w,h,r,c) => {
      ctx.fillStyle = c
      ctx.beginPath()
      ctx.roundRect(x,y,w,h,r)
      ctx.fill()
    }
    for(let row=0;row<16;row++) {
      for(let col=0;col<8;col++) {
        const x = (col+(row%2)*.5)*128, y = row*64
        const tint = pick(['#ebd7b8','#e0c9ac','#eddbbc','#e8d1af','#d9c1a9','#f1dbb8','#e1c5a1'])
        const r = 5+random()*10
        for(const offset of x>896 ? [0,-1024] : [0]) {
          rect(x+offset+1,y+1,126,63,r,'#b89a81')
          rect(x+offset+1,y+1,125,60,r,'#fff0cf')
          rect(x+offset+1,y+4,125,58,r,tint)
          for(let i=0;i<14;i++) rect(x+offset+random()*112+5,y+random()*48+7,random()*8,random()*4,2,pick(['#78392c14','#ffffff2a']))
        }
      }
    }
  })
  map.wrapS = map.wrapT = T.RepeatWrapping
  map.repeat.set(9,10)
  map.anisotropy = 4
  const floor = new T.Mesh(new T.PlaneGeometry(43.2,48),new T.MeshLambertMaterial({map}))
  floor.rotation.x = -Math.PI/2
  floor.position.z = -1
  floor.receiveShadow = true
  scene.add(floor)
}

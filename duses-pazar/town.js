import * as T from 'three'
import { Batch, pick, random, street, tau, shadow } from './shapes.js'
import {planter} from './market.js'

function house(b,x,z,yaw,height) {
  const walls = pick(['#f4b87b','#ffe3a7','#fff1d3','#f0a07a','#f6c98d'])
  const paint = pick(['#267d85','#478386','#965643','#538c9a','#43836c'])
  const wood = '#8a5238'
  b.at(x,0,z,yaw,()=>{
    b.box(walls,0,height/2,-2.5,6.15,height,5)
    b.box('#c48a63',0,.3,0,6.15,.6,.14)
    b.box(wood,0,3,.08,6.25,.23,.25)
    b.box(wood,0,height,.02,6.54,.32,.81)
    for(let s of [-1,1]) {
      b.box(wood,s*3,height/2,.05,.214,height,.22)
      b.box('#9e412c',0,height+.62,-2.5+s*1.55,6.5,.238,3.42,s*.39)
      for(let i=-9;i<=9;i++) b.box(pick(['#d36039','#c55536','#c74b2d']),i*.35,height+.754,-2.5+s*1.55,.343,.14,3.41,s*.39)
    }
    b.box('#ebbd93',1.97,height+1.07,-1.67,.57,2.1,.62)
    b.box('#ae4228',1.97,height+2.12,-1.67,.77,.256,.76)
    for(let k=0;k<3;k++) {
      const x = (k-1)*1.88
      for(let y=1.65;y<height-.8;y+=2.81) {
        const door = k===1 && y===1.65
        b.box('#fff1cb',x,y,.08,1.26,1.96,.18)
        b.box(door?wood:'#365265',x,door?1.22:y,.183,1.06,door?2.44:1.76,.05)
        if(door) {
          b.box('#ffc149',x+.38,1.13,.24,.076,.085,.04)
          continue
        }
        b.box('#74a2a8',x,y+.49,.215,1.04,.748,.025)
        b.box('#f3d5aa',x,y,.241,.078,1.83,.047)
        b.box('#f3d5aa',x,y+.1,.241,1.067,.086,.047)
        b.box(wood,x,y-.98,.246,1.43,.12,.42)
        for(let s of [-1,1]) {
          b.box(paint,x+s*.743,y,.149,.323,1.89,.124)
          for(let j=-2;j<=2;j++) b.box(paint,x+s*.743,y+j*.31,.227,.316,.058,.086)
        }
        if(random()>.4) {
          b.box('#ad5531',x,y-.771,.41,1.13,.332,.38)
          for(let j=-3;j<=3;j++) {
            b.blob('#488638',x+j*.16,y-.57,.423,.284,.32,.35)
            b.blob(pick(['#f83364','#ffb1cf','#ff4c5f']),x+j*.16,y-.41+random()*.1,.494,.172,.163,.177)
          }
        }
      }
    }
    if(height>6.5) {
      b.box(wood,0,5.87,.04,6.15,.19,.23)
      b.box(wood,0,3,.43,4.91,.22,1.54)
      b.box(paint,0,3.89,1.16,4.91,.122,.12)
      for(let j=-9;j<=9;j++) b.box(paint,j*.26,3.43,1.16,.08,.914,.08)
    }
    planter(b,-1,1,1.6)
  })
}

function tree(b,x,z,scale) {
  b.at(x,0,z,random()*tau,()=>{
    const h = 3*scale
    b.tube('#754124',0,h*.5,0,.115,.27,h,8)
    for(let i=0;i<5;i++) {
      const a = i*tau/5
      const u = Math.cos(a)*scale, v = Math.sin(a)*scale
      b.beam('#81512d',[0,h*.5,0],[u,h,v],.18)
      b.blob('#448332',u,h,v,2.4*scale,2*scale,2.5*scale,0,a)
      for(let j=0;j<5;j++) b.blob(pick(['#75ae37','#86bd36','#5e9836','#97c334']),u+random()-.5,h+.48+random()*.56,v+random()-.5,1.74*scale,1.62*scale,1.83*scale,random(),a)
    }
    b.blob('#87b934',0,h*1.5,0,2.94*scale,2.74*scale,2.78*scale)
    b.blob('#a9cd40',.23,h*1.65,.43,1.9*scale,1.92*scale,2.31*scale)
  })
}

function tower(scene) {
  const b = new Batch()
  const cream = '#ffe6b8', clay = '#ba6f42', roof = '#287f83'
  for(let i=0;i<3;i++) b.tube('#d8b993',0,.09+i*.18,0,3.4-i*.28,3.4-i*.28,.18,8)
  b.box('#ebbf84',0,2,0,3.38,3.33,3.38)
  b.box(cream,0,6.6,0,2.61,6.1,2.61)
  for(const y of [3.4,4,7,9.51]) {
    b.box(clay,0,y,0,3.08,.35,3.08)
    b.box(cream,0,y+.179,0,3.28,.155,3.28)
  }
  for(let i=0;i<4;i++) {
    b.at(0,0,0,i*Math.PI/2,()=>{
      b.box('#765043',0,1.57,1.7,1.62,2,.06)
      b.tube('#765043',0,2.49,1.7,.81,.81,.06,16,Math.PI/2)
      for(const s of [-1,1]) {
        b.tube(cream,s*1.31,1.98,1.76,.245,.28,2.97)
        b.box(clay,s*1.11,6.7,1.31,.19,5.4,.16)
        b.box('#518690',s*.414,5.4,1.322,.394,1.53,.07)
        b.tube('#518690',s*.414,6.13,1.322,.198,.198,.07,10,Math.PI/2)
      }
      b.tube('#604231',0,8.345,1.361,.96,.96,.095,24,Math.PI/2)
      b.tube('#ffefc2',0,8.345,1.445,.844,.844,.085,24,Math.PI/2)
      for(let j=0;j<12;j++) {
        const a = j*tau/12
        b.box('#433434',.716*Math.sin(a),8.345+.716*Math.cos(a),1.5,.068,.16,.047,0,0,-a)
      }
      b.beam('#4c3429',[0,8.345,1.51],[.41,8.7,1.51],.093)
      b.beam('#4c3429',[0,8.345,1.51],[-.33,8.569,1.51],.119)
    })
  }
  b.tube(roof,0,10.21,0,1.04,2.58,.97,4,0,Math.PI/4)
  b.tube(cream,0,11.1,0,.81,.86,.9,8)
  b.tube(roof,0,12.25,0,.06,1.14,1.63,8)
  b.tube('#c68022',0,13.23,0,.056,.078,.64)
  b.ball('#ffc743',0,13.47,0,.36,.38,.37)
  const mesh = b.mesh(scene)
  mesh.position.set(0,0,-20)
  mesh.rotation.y = -.19
  shadow(scene,0,-20,9,8)
}

function flags(b,z,height,skew) {
  const n = 28
  const colors = ['#ff5841','#fdb31c','#169f93','#fff4cb','#e54367','#38a7ca']
  const p = i => {
    const u = (i-n/2)/(n/2)
    return [u*10,height+1.8*u*u,z+skew*u]
  }
  for(let i=0;i<n;i++) {
    const a = p(i), d = p(i+1)
    b.beam('#764728',a,d,.035)
    b.tube(colors[i%6],(a[0]+d[0])/2,(a[1]+d[1])/2-.4,(a[2]+d[2])/2,.37,.005,.82,3,.12+random()*.28,-Math.atan(skew/10),.32*(i/n-.5))
  }
}

export function town(scene) {
  street(scene)
  tower(scene)
  for(const side of [-1,1]) {
    for(let i=-2;i<3;i++) {
      const b = new Batch()
      house(b,side*10.9,i*6.19,-side*Math.PI/2,random()>.46?8.74:6.05)
      if(i!==0) house(b,i*6.18,side===1?17:-32,side===1?Math.PI:0,6.07)
      b.mesh(scene)
    }
    const trees = new Batch()
    for(const z of [-16,-5,5.6,13]) {
      const x = side*(z===-16?6.2:8.1)
      tree(trees,x,z,z===-16?1.23:1.46)
      shadow(scene,x,z,4,3)
    }
    for(let i=0;i<5;i++) {
      const x = (4+i*1.2)*side, z = -22+random()*2
      trees.blob('#36724b',x,3,z,1.68,7+random()*6,1.8)
    }
    trees.mesh(scene)
  }
  const detail = new Batch()
  flags(detail,1.1,5.46,3.3)
  flags(detail,-7,5.12,-3)
  flags(detail,10.32,5.12,-2)
  for(let s of [-1,1]) {
    for(const z of [-12.8,-3.6,6.5,12]) {
      const x = s*6.88
      detail.tube('#414047',x,1.76,z,.067,.108,3.5)
      detail.tube('#363744',x,.36,z,.15,.23,.71)
      detail.tube('#ffde87',x,3.69,z,.271,.179,.573,6)
      detail.tube('#484048',x,4.056,z,.06,.362,.229,6)
      detail.tube('#383843',x,3.42,z,.246,.159,.209,6)
      detail.ball('#ae723c',x,4.236,z,.136,.22,.139)
      planter(detail,x-s*.64,z,.98)
    }
  }
  for(let i=0;i<170;i++) {
    const x = random()*16-8,z = random()*28-14
    detail.blob(pick(['#ba823e','#d79544','#99a32a','#ffd15b']),x,.022,z,.064,.03,.156,0,random()*tau)
  }
  detail.mesh(scene)
  const sky = new T.Mesh(new T.SphereGeometry(102,32,16), new T.ShaderMaterial({
    side:T.BackSide,
    vertexShader:`varying vec3 v;
      void main(){v=position;gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);}`,
    fragmentShader:`varying vec3 v;
      void main(){
        gl_FragColor=vec4(mix(vec3(.86,.94,.95),vec3(.04,.49,.94),smoothstep(.0,.61,normalize(v).y)),1.);
        #include <colorspace_fragment>
      }`
  }))
  sky.renderOrder = 10
  scene.add(sky)
  const clouds = new Batch()
  for(let i=0;i<22;i++) {
    clouds.at(0,0,0,i*tau/22,()=>{
      const y = 10+random()*20
      for(let j=-3;j<=3;j++) clouds.ball('#fffefa',j*2,y+random()*.91,-60,6,9-2*Math.abs(j),6)
    })
  }
  const cloudMesh = clouds.mesh(scene,false)
  cloudMesh.material = new T.MeshBasicMaterial({color:'#fffdf2',fog:false})
}

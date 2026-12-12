import * as T from 'three'
import { Batch, pick, random, shadow, tau } from './shapes.js'
import {markets} from './economy.js'

const boards = ['#bd6931','#d28842','#cf7e34','#b55f2c','#cf7431']
const browns = ['#773e24','#864323','#915128']
const fruitColors = [
  ['#ef3020','#ff4930','#cf231c'],['#ff9c0a','#ff7607','#ffb20e'],
  ['#743794','#9c48ac','#5f329a'],['#b1cf22','#79b82d','#d7d639'],
  ['#491d74','#682392','#532789'],['#348445','#56a63c','#2c8c40'],
]

export function crate(b,x,y,z,i,w=1.12) {
  b.at(x,y,z,0,()=>{
    b.box('#6a381d',0,.07,0,w,.14,.84)
    for (let s of [-1,1]) {
      for(let k=0;k<2;k++) {
        b.box(pick(boards),0,.1+k*.16,s*.42,w,.145,.055)
        b.box(pick(boards),s*(w/2-.025),.1+k*.16,0,.06,.145,.84)
      }
      for(let t of [-1,1]) {
        b.box('#9b4f26',s*(w/2-.06),.18,t*.45,.09,.36,.045)
        b.box('#56341f',s*(w/2-.06),.26,t*.48,.03,.03,.02)
      }
    }
    if(i===undefined) return
    const cols = i===5 ? 3 : 5
    const rows = i===5 ? 2 : 4
    const size = Math.min(.37,w/cols)
    for(let j=0;j<cols;j++) for(let k=0;k<rows;k++) {
      const x = w*((j+.5)/cols-.5)+random()*.04-.02
      const z = .82*((k+.5)/rows-.5)
      const y = .31+random()*.08+(k===1?.045:0)
      const c = pick(fruitColors[i])
      b.blob(c,x,y,z,size,size*[1,1,1.3,1.25,1.65,1][i],size,random()*.34,random(),random()-.5)
      if(i===5) {
        for(let s of [-1,1]) b.blob('#85c443',x+size*.21*s,y,z,size*.14,size*.94,size*.97)
      } else if(i===2) {
        for(let s of [-1,1]) b.blob(pick(fruitColors[i]),x+s*.055,y+.035,z+.06,.13,.13,.13)
      } else if(i!==1 || random()>.6) {
        b.blob('#478526',x,y+size*(i===4?.75:.48),z,.118,.075,.08,0,random(),.3)
      }
    }
  })
}

export function planter(b,x,z,scale=1) {
  const h = .46*scale
  b.tube('#cb6135',x,h/2,z,h*.69,h*.45,h)
  b.tube('#ee8852',x,h*.9,z,h*.77,h*.74,h*.21)
  b.tube('#713829',x,h,z,h*.62,h*.63,.02)
  const bloom = pick(['#ff4477','#fff0a4','#f46029','#ff90ae'])
  for(let i=0;i<12;i++) {
    const a = tau*i/12
    const r = h*(.7+random()*.7)
    b.blob(pick(['#58832c','#6c9f29','#8abe2e']),x+Math.sin(a)*r*.42,h*1.32,z+Math.cos(a)*r*.42,h*.48,h*.45,r*1.4,.76,a)
    if(i%2) b.blob(bloom,x+Math.sin(a)*h*.5,h*(1.8+random()*.6),z+Math.cos(a)*h*.5,h*.43,h*.45,h*.5)
  }
}

export function stall(scene,m) {
  const {x,z,yaw,color} = markets[m]
  const b = new Batch()
  const trim = '#fff1cf'
  // Timber frame, sloping canvas and scalloped valance.
  for (const s of [-1,1]) {
    for (const t of [-1,1]) {
      b.box('#874427',s*2.43,1.47,t*1.11,.14,2.94,.14)
      b.box('#a86233',s*2.43,2.52,t*1.11,.19,.12,.19)
      b.beam('#995028',[s*2.43,2.2,t*1.11],[s*1.88,2.8,t*1.11],.11)
    }
    b.box('#69381f',0,2.75,s*1.16,5.35,.15,.13)
    b.beam('#914a25',[s*2.43,2.73,1.38],[s*2.43,3.55,0],.14)
    b.beam('#914a25',[s*2.43,2.73,-1.38],[s*2.43,3.55,0],.14)
    b.box('#72371d',s*2.43,3.24,0,.14,.92,.14)
  }
  for(let j=-6;j<=6;j++) {
    const fabric = j%2 ? trim : color
    const x = j*.438
    for(const s of [-1,1]) {
      b.box(fabric,x,3.21,s*.776,.442,.072,1.78,s*.503)
      b.box(fabric,x,2.685,s*1.563,.44,.2,.065)
      b.tube(fabric,x,2.59,s*1.563,.22,.22,.066,12,Math.PI/2)
    }
  }
  b.box('#854729',0,.45,.83,4.64,.9,.87)
  for(let i=-9;i<=9;i++) b.box(pick(boards),i*.245,.47,1.29,.232,.84,.08)
  for(const s of [-1,1]) b.box('#774026',0,.48+s*.37,1.36,4.8,.12,.07)
  b.box('#e4a25c',0,.93,.84,4.97,.13,1.19)
  b.box('#723921',0,.58,-1.05,4.75,1.16,.52)
  const stock = [[0,3,1,4],[5,1,0,3],[2,4,3,0],[3,2,1,0]][m]
  stock.forEach((id,j)=>{
    const x = (j-1.5)*1.19
    crate(b,x,.99,.955,id)
    crate(b,x,1.15,-1.05,stock[3-j])
    // Front apron with light strips.
    b.box(j%2 ? trim : color,x,.8,1.457,1.19,.39,.034)
    b.box(j%2 ? color : trim,x,.68,1.478,1.19,.038,.01)
  })
  for(let s of [-1,1]) {
    const id = m===1 ? 1 : m===2 ? 2 : 0
    b.at(s*2.15,0,1.96,-s*.18,()=>{
      crate(b,0,0,0)
      crate(b,0,.36,0,stock[s<0?0:3])
      crate(b,-s*.98,0,.14,id,.81)
    })
    planter(b,s*2.92,1.4,1.12)
    b.tube('#593426',s*1.93,2.34,1.1,.019,.02,.72)
    b.tube('#ffe997',s*1.93,2.07,1.1,.14,.13,.3,8)
    for(const t of [-1,1]) b.tube('#65412d',s*1.93,2.07+t*.18,1.1,.12,.18,.09,8)
  }
  const stand = b.mesh(scene)
  stand.position.set(x,0,z)
  stand.rotation.y = yaw
  shadow(scene,x+Math.sin(yaw),z+Math.cos(yaw),8,4.6,yaw)
}

const clothes = ['#ffd36a','#db5140','#23898b','#f28a42','#6795d5','#ac678f','#a5bc4c','#f4d7a1']
export function person(scene,id,vendor=false) {
  const b = new Batch()
  const group = new T.Group()
  scene.add(group)
  const skin = ['#ffc18b','#e69562','#f8ae78','#df905c'][id%4]
  const hair = ['#4d281b','#74361c','#392627','#4b2b1d','#b95125'][id%5]
  const shirt = vendor ? '#fff4da' : clothes[id%clothes.length]
  const pants = vendor ? markets[id].color : pick(['#395575','#324060','#754e3c'])
  const hat = id%3===0
  // Head, ears, hair and face.
  b.rounded(skin,0,1.536,0,.515,.55,.5)
  b.rounded(hair,0,1.776,-.039,.57,.24,.55)
  b.rounded(hair,0,1.57,-.18,.55,.36,.22)
  for(let s of [-1,1]) {
    b.ball(skin,s*.26,1.5,0,.11,.145,.12)
    b.rounded(hair,s*.243,1.65,0,.071,.2,.29)
    b.ball('#412622',s*.107,1.55,.251,.052,.085,.032)
    b.box(hair,s*.107,1.62,.251,.087,.019,.014,0,0,s*.12)
    b.ball('#ed8c64',s*.16,1.472,.246,.095,.047,.02)
    b.box('#743622',s*.026,1.383,.251,.062,.018,.015,0,0,s*.23)
    if(id%2===0) b.ball(hair,s*.062,1.43,.27,.164,.071,.064,0,0,-s*.26)
  }
  b.rounded(skin,0,1.474,.26,.082,.08,.088)
  if(hat) {
    b.tube('#f5be65',0,1.846,0,.425,.428,.05,16)
    b.tube('#edad4c',0,1.94,0,.23,.29,.192,14)
    b.tube(pants,0,1.9,0,.281,.297,.065,14)
  } else if(id%2) {
    b.ball(hair,0,1.91,-.158,.34,.32,.38)
    b.rounded(shirt,0,1.803,-.038,.586,.094,.566)
    b.rounded(hair,0,1.34,-.204,.54,.56,.19)
  } else {
    b.rounded(pants,0,1.848,0,.61,.183,.594)
    b.rounded(pants,0,1.79,.22,.55,.065,.37)
  }
  b.tube(skin,0,1.242,0,.12,.12,.19)
  b.rounded(shirt,0,.934,0,.54,.68,.38)
  b.rounded('#fff1da',0,1.208,.11,.32,.088,.19)
  b.rounded(pants,0,.65,0,.52,.22,.355)
  if(vendor) {
    b.rounded(pants,0,.862,.186,.44,.55,.069)
    for(const s of [-1,1]) b.box(pants,s*.17,1.186,.186,.07,.136,.06)
  } else {
    b.rounded('#935030',0,.95,-.217,.42,.461,.23)
    b.rounded('#c07837',0,1.031,-.302,.44,.179,.103)
    b.box('#ffc666',0,.954,-.366,.08,.074,.014)
    for(const s of [-1,1]) b.box('#75412b',s*.17,1.096,.187,.068,.34,.034)
  }
  for(let s of [-1,1]) {
    b.rounded(skin,.33*s,.906,.063,.15,.4,.157,-.34,0,s*.139)
    b.rounded(shirt,.313*s,1.093,0,.199,.305,.268,-.24,0,s*.16)
  }
  const torso = b.mesh(group,vendor)
  const legs = [-1,1].map(s=>{
    const leg = new Batch()
    leg.rounded(pants,0,-.316,0,.213,.58,.289)
    leg.rounded('#53302b',0,-.57,.044,.231,.157,.361)
    const mesh = leg.mesh(group,vendor)
    mesh.position.set(.141*s,.65,0)
    return mesh
  })
  if(!vendor) shadow(group,0,0,1.23,.92)
  group.scale.setScalar(vendor ? 1.17 : .84+random()*.15)
  return {group,torso,legs}
}

export function localPoint(m,x,z) {
  const s = Math.sin(m.yaw), c = Math.cos(m.yaw)
  return new T.Vector3(m.x+x*c+z*s,0,m.z+z*c-x*s)
}

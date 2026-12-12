import '@fontsource-variable/nunito'
import './style.css'
import { markets, goods, capacity, closingTime, newGame, nextDay, cheapest, load, buy, minPrice, list, visit } from './economy.js'
import { createWorld } from './world.js'
import { icon } from './icons.js'

const $ = selector => document.querySelector(selector)
const dialog = $('dialog')
const key = 'duses-pazar:v1'
let game = newGame()
let saving = true
try {
  const saved = JSON.parse(localStorage.getItem(key))
  if (saved?.bag?.length===goods.length && Number.isInteger(saved.cash) &&
      saved.offers?.length===3 && saved.offers.every(row=>
        row.length===goods.length && row.every(offer=>Number.isInteger(offer.price) && offer.price>0)
      )) game = saved
} catch { saving = false }
function save() {
  try { localStorage.setItem(key,JSON.stringify(game)) }
  catch { saving = false }
}

let audio
function chime(sale=false) {
  if (!audio || game.muted) return
  const time = audio.currentTime
  for(const [i,note] of (sale?[660,880,1320]:[587,784]).entries()) {
    const tone = audio.createOscillator(), volume = audio.createGain()
    const t = time+i*.075
    tone.frequency.value = note
    volume.gain.setValueAtTime(.045,t)
    volume.gain.exponentialRampToValueAtTime(.001,t+.3)
    tone.connect(volume).connect(audio.destination)
    tone.start(t)
    tone.stop(t+.31)
  }
}
function enableAudio() {
  if(window.AudioContext && !audio) audio = new AudioContext()
}
window.addEventListener('pointerdown',enableAudio,{once:true})
window.addEventListener('keydown',enableAudio,{once:true})

const currency = value => `${value} ₺`
const stock = () => `${load(game)}/${capacity}`
const stats = () => `<div class="summary"><span>Bakiye: <b>${currency(game.cash)}</b></span><span>Çanta: ${stock()}</span><span>Günlük kâr: ${currency(game.daily)}</span></div>`
const product = i => `<span>${icon(goods[i].icon)}${goods[i].name}</span>`
const button = (action,text,secondary=false,disabled=false) =>
  `<button class="cta ${secondary?'secondary':''}" data-action="${action}" ${disabled?'disabled':''}>${text}</button>`
const nameplates = $('#labels')
nameplates.innerHTML = markets.map((m,i)=>`<div class="sign ${i===3?'mine':''}">${icon(m.icon)}${m.name}</div>`).join('')
$('#mouse').innerHTML = `${icon('mouse')} Bakış`
let alertTimer
function toast(text) {
  $('#toast').textContent = text
  $('#toast').classList.add('active')
  clearTimeout(alertTimer)
  alertTimer = setTimeout(()=>$('#toast').classList.remove('active'),3200)
}
function clock() {
  const num = n => String(Math.floor(n)).padStart(2,'0')
  $('#clock').innerHTML = `${icon('sun')} ${game.day}. Gün <span>${num(9+game.minutes/60)}:${num(game.minutes%60)}</span>`
}
function hud() {
  $('#wallet').innerHTML = `${icon('coin')}${currency(game.cash)}`
  $('#bag').innerHTML = `${icon('bag')}${load(game)}<span>/ ${capacity}</span>`
  $('#audio').innerHTML = icon(game.muted?'muted':'sound')
  $('#audio').title = game.muted ? 'Sesi aç' : 'Sesi kapat'
  $('#audio').setAttribute('aria-label',$('#audio').title)
  const listed = game.bag.some(item=>item.listed)
  const task = game.sold===0 ? 'İlk satışın' : `Günlük kâr: ${game.daily} / 100 ₺`
  const hint = game.daily>=100 ? 'Hedef tamam! Satışa devam edebilirsin.' :
    listed ? 'Müşteriler tezgâhına uğruyor.' :
    load(game) ? 'Sarı tezgâhında fiyat belirle.' : 'Bir pazara yaklaş ve ürün al.'
  $('#goal').innerHTML = `<b>${icon('star')}${task}</b>${hint}`
  clock()
}
function customer() {
  const result = visit(game)
  if(!result) return
  const name = goods[result.i].name
  if(result.price) {
    chime(true)
    toast(`${name} satıldı!  +${currency(result.price)}  •  Kâr: ${currency(result.profit)}`)
    hud()
    save()
  } else toast(`${name} pahalı geldi. Müşterinin bütçesi: ${currency(result.budget)}`)
}

const world = createWorld($('#view'),nameplates.children,()=>dialog.open,customer)
let page
function show(title,image,content) {
  world.release()
  dialog.innerHTML = `<header>${icon(image)}<h1>${title}</h1>
    <button aria-label="Kapat" data-action="close" class="plate circle">×</button></header>
    <section>${content}</section>`
  if(!dialog.open) dialog.showModal()
}
function shop(id,message='') {
  const m = markets[id]
  const rows = game.offers[id].map(({price,qty},i)=>{
    const issue = !qty?'Tükendi':load(game)>=capacity?'Çanta dolu':game.cash<price?'Bakiye az':''
    return `<div class="row">${product(i)}
      <span class="${price===cheapest(game,i)&&qty?'best':''}">${currency(price)}</span>
      <span>${qty} adet</span>${button(`buy:${i}`,issue||'Satın al',false,!!issue)}</div>`
  }).join('')
  show(m.name,m.icon,`${stats()}<div class="row head"><span>Ürün</span><span>Birim fiyat</span><span>Stok</span><span>1 adet</span></div>${rows}
    <div class="dialogFoot"><small>${message || 'Yeşil fiyatlar çarşının en ucuzu.'}</small>${button('compare','Fiyatları kıyasla',true)}</div>`)
}
function compare() {
  const rows = goods.map((_,i)=>`<div class="row">${product(i)}${game.offers.map(row=>{
    const {qty,price} = row[i]
    return `<span class="${price===cheapest(game,i)&&qty?'best':''}">${qty?currency(price):'—'}</span>`
  }).join('')}</div>`).join('')
  show('Fiyat defteri','shop',`${stats()}<div class="row head"><span>Ürün</span>${markets.slice(0,3).map(m=>`<span>${m.name}</span>`).join('')}</div>${rows}
    <div class="dialogFoot"><small>En ucuz fiyatlar yeşil. Her sabah fiyatlar ve stoklar yenilenir.</small>
    ${world.current()!==-1?button('trade','Tezgâha dön'):''}</div>`)
}
function inventory(own,message='') {
  const items = game.bag.map((item,i)=>{
    if(!item.qty) return ''
    const {qty,cost,price,listed} = item
    return `<div class="line">${icon(goods[i].icon)}
      <div>${goods[i].name} × ${qty}
        <small>Ort. maliyet: ${currency(Math.round(cost/qty*10)/10)} · Piyasa: ${currency(goods[i].value)}</small>
        <small id="demand-${i}">${demand(i,price)}</small>
      </div>
      ${own?`<label><input aria-label="${goods[i].name} satış fiyatı" type="number" step="1" min="${minPrice(item)}" max="999" value="${price}" data-item="${i}"> ₺</label>
      ${button(`list:${i}`,listed?'Güncelle':'Satışa koy')}`:`<span>${listed?`${currency(price)} · Satışta`:'Çantada'}</span>`}
      ${listed && own ? `<button title="Satıştan çek" aria-label="Satıştan çek" data-action="remove:${i}">✕</button>`:''}
      </div>`
  }).join('')
  const empty = '<p>Çantan boş. Bir pazarın önüne git ve <b>E</b> ile alışverişe başla.</p>'
  show(own?'Tezgâhım':'Çantam',own?'star':'bag',`${stats()}
    ${items||empty}
    <p class="muted">${own?'Fiyat bir adet içindir. Paneli kapatınca satış başlar. Piyasa fiyatında her müşteri alır; daha yüksek fiyatlar risklidir.':'Satış yapmak için sarı tenteli tezgâhına git. Satıştaki ürünler de çantada yer kaplar.'}</p>
    <div class="dialogFoot"><b id="feedback">${message}</b>${button('close','Çarşıya dön',true)}</div>`)
}
function demand(i,price) {
  if(!Number.isInteger(price) || price<minPrice(game.bag[i]) || price>999) return `Fiyat: ${minPrice(game.bag[i])}–999 ₺ arası tam sayı`
  const value = goods[i].value
  if(price>Math.ceil(value*1.28)-1) return 'Bu fiyata alıcı çıkmaz.'
  return price>value?'Satış şansı düşük':'Kolay satılır'
}
function daySummary() {
  show(`${game.day}. gün`,'sun',`${stats()}<p>Bugünkü satış: ${game.sales} adet</p>
    <p>Toplam satış: ${game.sold} adet · Toplam kâr: ${currency(game.profit)}</p>
    <b>${game.daily>=100?'100 ₺ kâr hedefine ulaştın!':`Günlük hedefe ${currency(100-game.daily)} kaldı.`}</b>
    <p>Her gün 17.00’de pazar kapanır. Ertesi gün stoklar ve fiyatlar yenilenir; paran, çantan ve satış ilanların korunur.</p>
    <div class="dialogFoot">${button('close','Devam et',true)}${button('next','Sonraki güne geç')}</div>`)
}
function help() {
  show('Düşeş Pazar','shop',`
    <p><b>1. Ucuza al.</b> Tab ile fiyatları karşılaştır. Köy Pazarı solda, Liman Pazarı sağda, Han Pazarı sol ileride. Tezgâhın önüne yaklaş, E ile alışveriş yap.</p>
    <p><b>2. Fiyatını koy.</b> Saat kulesine doğru ilerle. Sağdaki sarı tezgâh senin. E ile aç ve ürünlerini satışa koy.</p>
    <p><b>3. Kâr et.</b> Paneli kapat. Müşteriler sen gezerken de alışveriş yapar. Her gün 100 ₺ kâr hedefle!</p>
    <p><b>WASD</b> yürü · <b>Shift</b> koş · <b>B</b> çanta · <b>← →</b> dön</p>
    <p>Bakış için fareyi sürükle veya ekrana tıkla ve fareyi hareket ettir. <b>Esc</b> imleci serbest bırakır veya paneli kapatır.</p>
    <small>${saving?'Oyun bu tarayıcıya otomatik kaydedilir.':'Tarayıcı kayda izin vermiyor.'} Saat düğmesiyle günü bitirebilirsin.</small>
    <div class="dialogFoot">${button('reset','Baştan başla',true)}${button('close','Anladım')}</div>`)
}
function open(target) {
  page = target
  if(target==='trade') {
    const i = world.current()
    if(i<0) return toast('Önce bir tezgâhın önüne yaklaş.')
    if(i===3) inventory(true)
    else shop(i)
  }
  if(target==='compare') compare()
  if(target==='bag') inventory(false)
  if(target==='day') daySummary()
  if(target==='help') help()
}
dialog.addEventListener('input',e=>{
  const i = e.target.dataset.item
  $(`#demand-${i}`).textContent = demand(i,Number(e.target.value))
})
dialog.addEventListener('click',e=>{
  const target = e.target.closest('[data-action]')
  if(!target) return
  const [action,id] = target.dataset.action.split(':')
  const i = Number(id)
  if(action==='close') return dialog.close()
  if(action==='compare'||action==='trade') return open(action)
  if(action==='buy') {
    if(!buy(game,world.current(),i,1)) return
    chime()
    shop(world.current(),`Çantana 1 ${goods[i].name.toLocaleLowerCase('tr')} eklendi.`)
  }
  if(action==='remove') {
    game.bag[i].listed = false
    inventory(true,'Ürün satıştan çekildi.')
  }
  if(action==='list') {
    const price = Number($(`[data-item="${i}"]`).value)
    if(!list(game.bag[i],price)) {
      $('#feedback').textContent = demand(i,price)
      return
    }
    chime()
    inventory(true,`${goods[i].name} ${currency(price)} fiyatla satışta!`)
  }
  if(action==='next') {
    nextDay(game)
    dialog.close()
    toast('Yeni gün başladı. Stoklar ve fiyatlar yenilendi!')
  }
  if(action==='reset') {
    show('Baştan başla','bag',`Kayıtlı ilerlemen silinecek. Emin misin?
      <div class="dialogFoot">${button('close','Vazgeç',true)}${button('confirm','Evet, baştan başla')}</div>`)
    return
  }
  if(action==='confirm') {
    game = newGame()
    save()
    location.reload()
  }
  save()
  hud()
})
for(const [id,target] of Object.entries({help:'help',clock:'day',bag:'bag',prices:'compare',inventory:'bag',action:'trade',interact:'trade'})) {
  $('#'+id).onclick = ()=>open(target)
}
$('#audio').onclick = ()=>{
  game.muted=!game.muted
  chime()
  hud()
  save()
}
window.addEventListener('keydown',e=>{
  if(e.repeat || e.ctrlKey || e.metaKey || e.altKey) return
  const target = {KeyE:'trade',Tab:'compare',KeyB:'bag',KeyH:'help'}[e.code]
  if(!target || (dialog.open && e.target.tagName==='INPUT')) return
  e.preventDefault()
  if(dialog.open && target===page) dialog.close()
  else open(target)
})
window.addEventListener('pagehide',save)
let last = performance.now(), near = -1, started = false
function frame(now) {
  const dt = Math.min((now-last)/1000,.2)
  last = now
  if(!dialog.open && !document.hidden) {
    const {moving,closest} = world.tick(dt)
    if(closest!==near) {
      near = closest
      $('#interact').hidden = near<0
      if(near>=0) $('#interact').innerHTML = `<kbd>E</kbd>${markets[near].name} · ${near===3?'Satış yap':'Alışveriş yap'}`
    }
    started ||= moving || game.bag.some(item=>item.listed)
    if(started) {
      const before = Math.floor(game.minutes)
      game.minutes = Math.min(closingTime,game.minutes+dt*1.6)
      if(before!==Math.floor(game.minutes)) {
        clock()
        if(Math.floor(game.minutes)%5===0) save()
      }
      if(game.minutes>=closingTime) {
        nextDay(game)
        hud()
        save()
        toast(`${game.day}. gün başladı. Fiyatlar yenilendi!`)
      }
    }
  }
  requestAnimationFrame(frame)
}
hud()
requestAnimationFrame(frame)

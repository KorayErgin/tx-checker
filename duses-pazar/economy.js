export const markets = [
  {name: 'Köy Pazarı', x: -4.75, z: 1.5, yaw: .64, color: '#ed5242', icon: 'tomato'},
  {name: 'Liman Pazarı', x: 4.75, z: 1.5, yaw: -.64, color: '#168f86', icon: 'orange'},
  {name: 'Han Pazarı', x: -5, z: -8, yaw: .63, color: '#965cb8', icon: 'grape'},
  {name: 'Tezgâhım', x: 4.6, z: -8.4, yaw: -.57, color: '#efa625', icon: 'star'},
]
export const goods = [
  {name:'Domates', icon:'tomato', value:18},
  {name:'Portakal', icon:'orange', value:26},
  {name:'Üzüm', icon:'grape', value:35},
  {name:'Armut', icon:'pear', value:23},
  {name:'Patlıcan', icon:'eggplant', value:29},
  {name:'Karpuz', icon:'melon', value:48},
]
export const capacity = 12
export const closingTime = 480

export function newGame() {
  return nextDay({
    day:0, cash:250, profit:0, sold:0, muted:false,
    bag:goods.map(({value}) => ({qty:0, cost:0, price:value, listed:false})),
  })
}

export function nextDay(game) {
  game.day++
  game.minutes = game.daily = game.sales = 0
  game.offers = markets.slice(0,3).map((_, m) => goods.map(({value}, i) => {
    // Rotate the best source for each product, with a fresh quote every morning.
    const tier = (m - (i % 3) + game.day + 2) % 3
    const price = Math.round(value * ([.52,.72,.88][tier] + Math.random() * .1))
    return {price, qty: 3 + Math.floor(Math.random() * 6)}
  }))
  return game
}

export const load = game => game.bag.reduce((sum,item) => sum + item.qty, 0)
export const cheapest = (game, i) => Math.min(...game.offers.map(row => row[i].qty ? row[i].price : Infinity))

export function buy(game, market, i, qty) {
  const offer = game.offers[market][i]
  const total = offer.price * qty
  if (!Number.isInteger(qty) || qty <= 0 || offer.qty < qty ||
      load(game) + qty > capacity || game.cash < total) return false
  game.cash -= total
  offer.qty -= qty
  const item = game.bag[i]
  item.qty += qty
  item.cost += total
  // A top-up must not turn an existing listing into a loss.
  item.price = Math.max(item.price, minPrice(item))
  return true
}

export const minPrice = item => item.qty ? Math.ceil(item.cost / item.qty) : 1

export function list(item, price) {
  if (!item.qty || !Number.isInteger(price) || price < minPrice(item) || price > 999) return false
  item.price = price
  item.listed = true
  return true
}

export function visit(game, rand = Math.random) {
  const offers = game.bag.map((item,i) => ({item,i})).filter(({item}) => item.listed)
  if (!offers.length) return
  const {item,i} = offers[Math.floor(rand() * offers.length)]
  const budget = Math.floor(goods[i].value * (1 + rand() * .28))
  if (item.price > budget) return {i, budget}
  const cost = Math.floor(item.cost / item.qty)
  item.cost -= cost
  item.qty--
  if (!item.qty) item.listed = false
  const profit = item.price - cost
  game.cash += item.price
  game.daily += profit
  game.profit += profit
  game.sales++
  game.sold++
  return {i, profit, price:item.price}
}

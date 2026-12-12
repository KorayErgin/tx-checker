import test from 'node:test'
import assert from 'node:assert/strict'
import {newGame, goods, capacity, buy, list, load, visit, cheapest, nextDay} from './economy.js'

test('every product has three valid prices throughout the rotation',()=>{
  const game = newGame()
  for(let day=0;day<3;day++) {
    goods.forEach(({value},i)=>{
      const prices = game.offers.map(row=>row[i].price)
      assert.ok(prices.every(price=>Number.isInteger(price) && price>0 && price<=value))
      assert.equal(new Set(prices).size,3)
      assert.equal(cheapest(game,i),prices[(i-day+3)%3])
    })
    nextDay(game)
  }
})

test('each day has bargains, with exhausted inventory excluded from comparisons',()=>{
  const game = newGame()
  assert.equal(cheapest(game,0),game.offers[0][0].price)
  assert.ok(buy(game,0,0,game.offers[0][0].qty))
  assert.equal(cheapest(game,0),game.offers[1][0].price)
  nextDay(game)
  assert.equal(cheapest(game,0),game.offers[2][0].price)
  assert.ok(game.offers[0][0].qty>0)
})

test('rejects invalid quantities, stock, budget or bag overflow atomically',()=>{
  const game = newGame()
  game.offers[0][0].qty = 8
  game.offers[1][0].qty = 8
  for (const n of [NaN,-1,0,.5,9]) assert.equal(buy(game,0,0,n),false)
  game.cash = 1
  assert.equal(buy(game,0,0,1),false)
  assert.equal(game.cash,1)
  assert.equal(game.offers[0][0].qty,8)
  game.cash = 250
  assert.ok(buy(game,0,0,8))
  assert.ok(buy(game,1,0,4))
  assert.equal(load(game),capacity)
  const before = structuredClone(game)
  assert.equal(buy(game,0,1,1),false)
  assert.deepEqual(before,game)
})

test('customers buy only listed items, reject overpriced offers, and preserve exact cost',()=>{
  const game = newGame()
  game.offers[0][0].price=10
  game.offers[1][0].price=13
  const item = game.bag[0]
  assert.equal(list(item,18),false)
  buy(game,0,0,1)
  buy(game,1,0,1)
  assert.equal(visit(game),undefined)
  for (const price of [11,12.5,Infinity,1000]) assert.equal(list(item,price),false)
  assert.ok(list(item,40))
  const before = structuredClone(game)
  assert.equal(visit(game,()=>0).budget,18)
  assert.deepEqual(game,before)
  assert.ok(list(item,goods[0].value))
  assert.equal(visit(game).profit,7)
  nextDay(game)
  assert.equal(game.daily,0)
  assert.equal(visit(game).profit,6)
  assert.equal(game.sold,2)
  assert.equal(game.profit,13)
  assert.equal(game.cash,263)
  assert.equal(item.cost,0)
  assert.equal(item.listed,false)
})

test('buying more at a higher price keeps ongoing sales solvent',()=>{
  const game = newGame()
  const item = game.bag[0]
  buy(game,0,0,1)
  list(item,item.cost)
  buy(game,2,0,2)
  for(let i=0;i<3;i++) assert.ok(visit(game).profit>=0)
  assert.ok(game.cash>=250)
})

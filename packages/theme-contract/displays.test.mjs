import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'

const fixtures = JSON.parse(readFileSync(new URL('./examples/displays.json', import.meta.url)))

test('the companion extends the same main display', () => {
  assert.deepEqual(fixtures.single.map(screen => screen.role), ['main'])
  assert.deepEqual(fixtures.dual.map(screen => screen.role), ['main', 'companion'])
  assert.deepEqual(fixtures.dual[0], fixtures.single[0])
})

test('all sample displays have usable pixel dimensions', () => {
  for (const {width, height} of Object.values(fixtures).flat()) {
    for (const size of [width, height]) assert.ok(Number.isInteger(size) && size > 0)
  }
})

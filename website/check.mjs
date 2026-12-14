// Run with node website/check.mjs. No browser or network required.
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { Script } from 'node:vm'

const html = readFileSync(new URL('index.html', import.meta.url), 'utf8')
const ids = [...html.matchAll(/\sid="([^"]+)"/g)].map(match => match[1])
assert.equal(new Set(ids).size, ids.length, 'Duplicate element ID')
for (const [, target] of html.matchAll(/href="#([^"]+)"/g)) {
  assert.ok(ids.includes(target), 'Missing target ' + target)
}
const tabs = [...html.matchAll(/<button role="tab"[^>]*>/g)].map(match => match[0])
assert.equal(tabs.length, 4)
assert.equal(tabs.filter(tab => tab.includes('aria-selected="true"')).length, 1)
assert.ok(tabs.every(tab => tab.includes('data-alt="Bluke ')))
const assets = [...html.matchAll(/data:([^;]{1,32});base64,([a-zA-Z0-9+/=]+)/g)]
for (const [type, expected] of [['image/webp', 6], ['audio/mpeg', 16], ['font/woff2', 3]]) {
  const matches = assets.filter(([, mime]) => mime === type)
  assert.equal(matches.length, expected, type)
  for (const [, , payload] of matches) {
    const data = Buffer.from(payload, 'base64')
    assert.ok(data.length > 100 && data.toString('base64') === payload)
    if (type === 'image/webp') assert.equal(data.toString('ascii', 8, 12), 'WEBP')
    if (type === 'font/woff2') assert.equal(data.toString('ascii', 0, 4), 'wOF2')
  }
}
const scripts = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)]
assert.ok(scripts.length)
for (const [, source] of scripts) new Script(source)
console.log('Bluke site checks passed for anchors, mode tabs, embedded assets and script syntax')

// Writes public/item-names.json: item id -> Korean name, for the trade list. The names come from the installed
// Minecraft client and are not committed (see wiki/scripts/mc-jar.mjs). Without a client the page shows item ids.
import { mkdirSync, writeFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { koLang } from '../../wiki/scripts/mc-jar.mjs'

const out = resolve(dirname(fileURLToPath(import.meta.url)), '../public/item-names.json')
try {
  const lang = koLang()
  const names = {}
  for (const [key, value] of Object.entries(lang)) {
    const match = /^(item|block)\.minecraft\.([a-z0-9_]+)$/.exec(key)
    // An item's own name wins over the block of the same id.
    if (match && (match[1] === 'item' || !names[match[2]])) names[match[2]] = value
  }
  mkdirSync(dirname(out), { recursive: true })
  writeFileSync(out, JSON.stringify(names))
  console.log(`item names: ${Object.keys(names).length}`)
} catch (error) {
  console.warn(`item names: skipped (${error.message})`)
}

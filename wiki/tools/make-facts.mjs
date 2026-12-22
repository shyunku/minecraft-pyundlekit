// Collects the numbers of the wiki's item and mob pages into scripts/dex/facts.json (committed, numbers only).
// Sources, all made from the game itself:
//   <reports>/minecraft/components/item/*.json  - the server jar's data generator (--reports)
//   <blocks>                                    - tools/DexFacts.java
//   <mobs>, <items>                             - client game test WikiMobCapture (wiki-mobs.json, wiki-items.json)
// node tools/make-facts.mjs <reports> <blocks> <mobs> <items>
import { readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const [reports, blocksFile, mobsFile, itemsFile] = process.argv.slice(2)
const json = (path) => JSON.parse(readFileSync(path, 'utf8'))
const bare = (id) => id.replace('minecraft:', '')
const round = (v) => Math.round(v * 1000) / 1000

const items = {}
const dir = join(reports, 'minecraft/components/item')
for (const file of readdirSync(dir)) {
  const c = json(join(dir, file)).components
  const get = (k) => c['minecraft:' + k]
  const o = {}
  if (get('max_stack_size') !== 64) o.stack = get('max_stack_size')
  if (get('max_damage')) o.durability = get('max_damage')
  if (get('food') && get('consumable')) o.food = [get('food').nutrition, round(get('food').saturation), get('food').can_always_eat ? 1 : 0]
  for (const m of get('attribute_modifiers') ?? []) {
    const key = { attack_damage: 'damage', attack_speed: 'speed', armor: 'armor', armor_toughness: 'toughness', knockback_resistance: 'knockback' }[bare(m.type)]
    if (key) o[key] = round((o[key] ?? { damage: 1, speed: 4 }[key] ?? 0) + m.amount)
  }
  if (get('equippable')) o.slot = get('equippable').slot
  if (get('repairable')) o.repair = get('repairable').items
  if (get('cooking_fuel')) o.fuel = bare(get('cooking_fuel').burn_time)
  if (get('compostable')) o.compost = bare(get('compostable').layers)
  if (get('provides_trim_material')) o.trim = 1
  if (get('use_remainder')) o.remainder = bare(get('use_remainder').id)
  if (get('entity_data')) o.entity = bare(get('entity_data').id)
  if (get('rarity') !== 'common') o.rarity = get('rarity')
  if (get('damage_resistant')) o.fireproof = 1
  items[file.slice(0, -5)] = o
}

const blocks = {}
const code = json(blocksFile)
for (const [id, b] of Object.entries(code.blocks)) {
  blocks[id] = [round(b.hardness), round(b.resistance), ...b.light, b.tool ? 1 : 0, b.item]
}

const mobs = {}
for (const [id, m] of Object.entries(json(mobsFile))) {
  mobs[id] = { type: m.category, size: [round(m.width), round(m.height)], health: round(m.max_health) }
  for (const [k, v] of [['attack', m.attack_damage], ['armor', m.armor], ['knockback', m.knockback_resistance]]) if (v) mobs[id][k] = round(v)
  if (m.fire_immune) mobs[id].fireproof = 1
}

const lines = (o) => '{\n' + Object.entries(o).map(([k, v]) => `    ${JSON.stringify(k)}: ${JSON.stringify(v)}`).join(',\n') + '\n  }'
const order = json(itemsFile).order.map(bare)
const out = resolve(dirname(fileURLToPath(import.meta.url)), '../scripts/dex/facts.json')
writeFileSync(out, `{\n  "order": ${JSON.stringify(order)},\n  "items": ${lines(items)},\n  "blocks": ${lines(blocks)},\n  "mobs": ${lines(mobs)},\n  "potions": ${lines(code.potions)}\n}\n`)
console.log(`${order.length} items, ${Object.keys(blocks).length} blocks, ${Object.keys(mobs).length} mobs`)

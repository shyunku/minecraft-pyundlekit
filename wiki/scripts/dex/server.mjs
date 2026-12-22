// What our server changes about vanilla items, read from the plugin's config.yml. The item pages show a vanilla value
// that we changed struck through with ours next to it. Elite mob and boss materials are left out on purpose.
import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const here = dirname(fileURLToPath(import.meta.url))
const lines = readFileSync(resolve(here, '../../../plugin/src/main/resources/config.yml'), 'utf8').split(/\r?\n/)

/** The lines under a path of keys ("food", "foods"), without the indent. */
function section(...path) {
  let l = lines
  path.forEach((key) => {
    const at = l.findIndex((x) => x === `${key}:`)
    if (at < 0) throw new Error(`config.yml has no ${path.join('.')}`)
    const rest = l.slice(at + 1)
    const end = rest.findIndex((x) => x.trim() && !x.trim().startsWith('#') && !x.startsWith(' '))
    l = (end < 0 ? rest : rest.slice(0, end)).map((x) => x.replace(/^ {2}/, ''))
  })
  return l
}
const values = (l) => Object.fromEntries(l.map((x) => /^([a-zA-Z_]+): ([^#]+)/.exec(x)).filter(Boolean).map((m) => [m[1], m[2].trim()]))
const words = (v) => v.replace(/^\[|\]$/g, '').split(',').map((x) => x.trim().replace(/^"|"$/g, ''))

const drink = values(section('thirst', 'drink'))
const quench = { ...values(section('thirst', 'drinks')), ...values(section('thirst', 'foods')), water_bottle: drink.waterBottle, potion: drink.effectPotion }
export const thirst = { stack: Number(values(section('thirst')).waterStackSize), of: (id) => Number(quench[id] ?? 0) }

const tags = values(section('food', 'tags'))
/** Dishes of the cooking pot: id -> { name, needs: item ids }. */
export const POT_DISHES = {}
{
  let dish = null
  for (const x of section('food', 'foods')) {
    const head = /^([a-z_]+):$/.exec(x)
    if (head) dish = { id: head[1] }
    const v = /^ {2}(name|where|ingredients): (.+)$/.exec(x)
    if (!dish || !v) continue
    dish[v[1]] = v[2]
    if (dish.name && dish.where?.startsWith('pot') && dish.ingredients) {
      POT_DISHES[dish.id] = { name: words(dish.name)[0], needs: words(dish.ingredients).flatMap((i) => (i.startsWith('#') ? words(tags[i.slice(1)]) : [i.replace(/\*\d+$/, '')])) }
    }
  }
}

const PAGES = [
  ['/play/ores#아스트라이트', /^astrite|^meteor_block$/],
  ['/play/ores#아다만타이트', /^adamantite/],
  ['/play/gun#만들기', /^pistol|^bullet$/],
  ['/play/food#조리-냄비', /^cooking_pot$/],
  ['/play/food#작업대·훈연기-요리', /^(sandwich|field_ration|jerky)$/],
  ['/play/food#음료', /^(iced_water|cactus_juice)$/],
  ['/play/thirst#마실-것', /^boiled_water$/],
]
/** The wiki page of one of our items, or nothing when it has none. */
export const OWN_PAGES = (id) => (POT_DISHES[id] ? '/play/food#냄비-요리' : PAGES.find(([, re]) => re.test(id))?.[0])

// What our server changes about vanilla items, read from the plugin's config.yml. The item pages show a vanilla value
// that we changed struck through with ours next to it.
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
/** Dishes of the cooking pot: id -> { name, needs: item ids, parts: [[item ids, count]], water, container, count }. */
export const POT_DISHES = {}
{
  let dish = null
  for (const x of section('food', 'foods')) {
    const head = /^([a-z_]+):$/.exec(x)
    if (head) dish = { id: head[1] }
    const v = /^ {2}(name|where|ingredients|container|count|water): (.+)$/.exec(x)
    if (!dish || !v) continue
    dish[v[1]] = v[2]
    if (dish.name && dish.where?.startsWith('pot') && dish.ingredients) {
      const parts = words(dish.ingredients).map((i) => {
        const [, id, n] = /^([^*]+)(?:\*(\d+))?$/.exec(i)
        return [id.startsWith('#') ? words(tags[id.slice(1)]) : [id], Number(n ?? 1)]
      })
      POT_DISHES[dish.id] = { name: words(dish.name)[0], needs: parts.flatMap(([l]) => l), parts, water: dish.water === 'true', container: dish.container, count: Number(dish.count ?? 1) }
    }
  }
}

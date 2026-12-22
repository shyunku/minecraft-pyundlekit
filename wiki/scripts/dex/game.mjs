// Reads what the item and mob pages show from the 26.3 client jar: names, tags, recipes, loot chances, trades.
import { readFileSync } from 'node:fs'
import { koLang, readZip } from '../mc-jar.mjs'

export const bare = (id) => String(id).replace(/^minecraft:/, '')
const list = (v) => (v === undefined ? [] : Array.isArray(v) ? v : [v])
const type = (o) => bare(typeof o === 'string' ? o : o.type)

export function openGame(jarPath) {
  const read = readZip(readFileSync(jarPath))
  const lang = koLang()
  const cache = new Map()
  const json = (path) => {
    if (!cache.has(path)) {
      const raw = read(`data/minecraft/${path}.json`)
      cache.set(path, raw ? JSON.parse(raw.toString()) : null)
    }
    return cache.get(path)
  }
  const names = read.names.filter((n) => n.startsWith('data/minecraft/') && n.endsWith('.json')).map((n) => n.slice(15, -5))
  const files = (dir) => names.filter((n) => n.startsWith(dir + '/'))

  const tag = (kind, id, seen = new Set()) => {
    if (seen.has(id)) return []
    seen.add(id)
    const values = json(`tags/${kind}/${bare(id)}`)?.values ?? []
    return [...new Set(values.flatMap((v) => {
      const ref = typeof v === 'string' ? v : v.id
      return ref.startsWith('#') ? tag(kind, ref.slice(1), seen) : [bare(ref)]
    }))]
  }
  /** An ingredient or item list ("#tag", id, or an array of them) as plain ids. */
  const ids = (v, kind = 'item') => [...new Set(list(v).flatMap((r) => {
    if (r && typeof r === 'object') r = r.id ?? r.item ?? (r.tag ? '#' + r.tag : '')
    return !r ? [] : r.startsWith('#') ? tag(kind, r.slice(1)) : [bare(r)]
  }))]

  const itemName = (id) => {
    if (id === 'water_bottle') return '물병'
    const disc = id.startsWith('music_disc_') && lang[`jukebox_song.minecraft.${id.slice(11)}`]
    if (disc) return `음반 (${disc})`
    const pattern = id.endsWith('_banner_pattern') && lang[`item.minecraft.${id}.desc`]
    return lang[`item.minecraft.${id}.new`] ?? (pattern ? `현수막 무늬 (${pattern})` : null) ?? lang[`item.minecraft.${id}`] ?? lang[`block.minecraft.${id}`] ?? id
  }
  const mobName = (id) => lang[`entity.minecraft.${id}`] ?? id
  const potionName = (item, potion) => lang[`item.minecraft.${item}.effect.${bare(potion).replace(/^(long|strong)_/, '')}`] ?? potion

  // ---- loot ----

  const range = (v) => {
    if (typeof v === 'number') return [v, v]
    const t = type(v)
    if (t === 'uniform') return [range(v.min)[0], range(v.max)[1]]
    if (t === 'constant') return range(v.value)
    if (t === 'binomial') return [0, range(v.n)[1]]
    throw new Error(`unknown number ${JSON.stringify(v)}`)
  }

  /** What an entry really gives: books that get enchanted, water in a potion bottle. */
  const given = (entry) => {
    const id = bare(entry.name)
    const mods = list(entry.modifier)
    if (id === 'book' && mods.some((m) => type(m).startsWith('enchant_'))) return 'enchanted_book'
    if (id === 'potion' && mods.some((m) => type(m) === 'set_potion' && bare(m.id) === 'water')) return 'water_bottle'
    return id
  }
  const counts = (mods) => {
    let count = [1, 1]
    for (const m of list(mods)) {
      if (type(m) !== 'set_count') continue
      const r = range(m.count)
      count = m.add ? [count[0] + r[0], count[1] + r[1]] : r
    }
    return [Math.max(0, count[0]), count[1]]
  }

  /**
   * For every item a container can hold: the chance to find at least one, the count of one stack, and a biome when it
   * is found only there. Luck is 0.
   */
  const tables = new Map()
  const container = (ref) => {
    if (tables.has(ref)) return tables.get(ref)
    const out = new Map()
    for (const pool of json(`loot_table/${ref}`).pools ?? []) {
      let share = 1
      let biome = null
      for (const c of list(pool.condition)) {
        if (type(c) === 'random_chance') share *= c.chance
        else if (type(c) === 'location_check') biome = c.predicate.biomes
      }
      const only = (e) => list(e.condition).find((c) => type(c) === 'location_check')
      const total = pool.entries.filter((e) => !only(e)).reduce((n, e) => n + (e.weight ?? 1), 0)
      const hits = new Map()
      const add = (id, p, min, max, at) => {
        const h = hits.get(id) ?? { p: 0, min: Infinity, max: 0, biome: at }
        hits.set(id, { p: h.p + p, min: Math.min(h.min, min), max: Math.max(h.max, max), biome: at })
      }
      for (const e of pool.entries) {
        const here = only(e)?.predicate.biomes ?? biome
        const w = (e.weight ?? 1) / (only(e) ? total + (e.weight ?? 1) : total)
        if (type(e) === 'item') add(given(e), w, ...counts(e.modifier), here)
        else if (type(e) === 'loot_table') for (const [id, r] of container(bare(e.value))) add(id, w * r.p, r.min, r.max, r.biome ?? here)
        else if (type(e) !== 'empty') throw new Error(`${ref}: ${e.type}`)
      }
      const [a, b] = range(pool.rolls).map(Math.trunc)
      for (const [id, h] of hits) {
        let none = 0
        for (let n = a; n <= b; n++) none += (1 - h.p) ** n / (b - a + 1)
        const p = share * (1 - none)
        const old = out.get(id)
        out.set(id, old ? { p: 1 - (1 - old.p) * (1 - p), min: Math.min(old.min, h.min), max: Math.max(old.max, h.max), biome: old.biome && h.biome } : { p, min: h.min, max: h.max, biome: h.biome })
      }
    }
    tables.set(ref, out)
    return out
  }

  const cooked = {}
  for (const n of files('recipe')) {
    const r = json(n)
    if (type(r) === 'smelting') for (const i of ids(r.ingredient)) cooked[i] = bare(r.result.id ?? r.result)
  }

  /** Conditions of mob and block drops as flags; what is unknown is kept by name so a new version cannot slip by. */
  const flags = (cond, out = {}, not = false) => {
    for (const c of list(cond)) {
      const t = type(c)
      const p = c.predicate ?? {}
      const own = p['minecraft:components'] ?? {}
      if (t === 'all_of') flags(c.terms, out, not)
      else if (t === 'inverted') flags(c.term, out, !not)
      else if (t === 'any_of') {
        const inner = c.terms.map((x) => (typeof x === 'string' ? bare(x) : null))
        if (inner.includes('tool/can_shear') && inner.includes('tool/can_silk_touch')) out[not ? 'noShearSilk' : 'shearSilk'] = 1
        else if (c.terms.every((x) => type(x) === 'match_block')) (out.states ??= []).push(...c.terms.map((x) => ({ block: bare(x.blocks), state: x.state ?? {}, not })))
        else (out.unknown ??= []).push(JSON.stringify(c))
      } else if (t === 'tool/can_silk_touch') out[not ? 'noSilk' : 'silk'] = 1
      else if (t === 'tool/can_shear') out[not ? 'noShear' : 'shear'] = 1
      else if (t === 'survives_explosion') continue
      else if (t === 'killed_by_player') out.player = 1
      else if (t === 'random_chance') out.chance = [c.chance]
      else if (t === 'random_chance_with_enchanted_bonus') out.chance = [c.unenchanted_chance, c.enchanted_chance.base + 2 * c.enchanted_chance.per_level_above_first]
      else if (t === 'table_bonus') out.table = c.chances
      else if (t === 'match_block') (out.states ??= []).push({ block: bare(c.blocks), state: c.state ?? {}, not })
      else if (t === 'match_tool') (out.tools ??= []).push(...ids(c.predicate?.items ?? c.items))
      else if (own['minecraft:sheep/color']) out.color = own['minecraft:sheep/color']
      else if (own['minecraft:mooshroom/variant']) out.variant = own['minecraft:mooshroom/variant']
      else if (own['minecraft:chicken/variant']) out.variant = bare(own['minecraft:chicken/variant'])
      else if (p['minecraft:type_specific/raider']) out.captain = 1
      else if (p['minecraft:type_specific/cube_mob']) out.size = p['minecraft:type_specific/cube_mob'].size
      else if (p['minecraft:vehicle']) {
        out.riding = bare(p['minecraft:vehicle']['minecraft:entity_type'])
        if (p['minecraft:flags']?.is_baby) out.baby = 1
      } else if (c.entity === 'attacker') out.attacker = bare(p['minecraft:entity_type'].replace('#', ''))
      else if (t === 'damage_source_properties') {
        const by = p.source_entity ?? p.direct_entity
        if (by) out[not ? 'notBy' : 'by'] = [bare(by['minecraft:entity_type']), bare(by['minecraft:components']?.['minecraft:frog/variant'] ?? '')]
        else out.source = p.tags.map((x) => bare(x.id.replace('#', '')))
      } else if (t === 'location_check' && c.predicate?.block) continue // the other half of a two-block plant
      else if (t === 'entity_properties' && c.entity === 'this' && !Object.keys(p).length) continue // anything that breaks it
      else if (t === 'entity_properties' && c.entity === 'this' && Object.keys(p).join() === 'minecraft:entity_type') out.victim = bare(p['minecraft:entity_type'])
      else (out.unknown ??= []).push(JSON.stringify(c))
    }
    return out
  }

  /** The rows of a drop table: one per pool entry; entries of one weighted pool stay together. */
  const drops = (ref, outer = {}) => {
    const rows = []
    const table = json(`loot_table/${ref}`)
    for (const pool of table?.pools ?? []) {
      const base = flags(pool.condition, structuredClone(outer))
      const total = pool.entries.reduce((n, e) => n + (e.weight ?? 1), 0)
      const visit = (e, from) => {
        const f = flags(e.condition, structuredClone(from))
        const t = type(e)
        if (t === 'alternatives') return e.children.forEach((c) => visit(c, f))
        if (t === 'loot_table') return rows.push(...drops(bare(e.value), f))
        if (t === 'empty' || t === 'dynamic') return
        const mods = [...list(e.modifier), ...list(pool.modifier), ...list(table.modifier)]
        const row = { items: t === 'tag' ? tag('item', bare(e.items.replace('#', ''))) : [given(e)], count: counts(mods.filter((m) => !m.condition)), flags: f, share: (e.weight ?? 1) / total, pool: pool.entries.length }
        for (const m of mods) {
          if (type(m) === 'enchanted_count_increase') row.looting = range(m.count)[1]
          if (type(m) === 'furnace_smelt') row.cooked = cooked[row.items[0]]
          if (type(m) === 'apply_bonus') row.bonus = { formula: bare(m.formula), ...m.parameters }
          if (type(m) === 'limit_count') row.limit = typeof m.limit === 'object' ? m.limit.max : m.limit
          if (type(m) === 'set_count' && m.condition) (row.more ??= []).push({ count: range(m.count), add: !!m.add, flags: flags(m.condition) })
        }
        rows.push(row)
      }
      const [a, b] = range(pool.rolls)
      const before = rows.length
      pool.entries.forEach((e) => visit(e, base))
      if (b !== 1) for (const r of rows.slice(before)) r.rolls = [a, b]
    }
    return rows
  }

  return { read, lang, json, files, tag, ids, itemName, mobName, potionName, range, container, drops, cooked, type, list }
}

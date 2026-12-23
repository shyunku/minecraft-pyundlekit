// Makes the item and mob pages (#61): docs/dex/**.md, their pictures and the data of the two list pages.
// Nothing made here is committed: recipes, chances and names are read from the client jar at build time and the
// pictures come from .local/wiki-dex (see tools/README.md). Our own parts are committed next to this file in dex/:
// numbers (facts.json), page groups (groups.mjs) and the written texts (items.mjs, mobs.mjs, and own.mjs for what
// only our server has).
import { existsSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync, copyFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { bare, openGame } from './dex/game.mjs'
import { CATEGORIES, CONTAINERS, JOBS, LEVELS, SKIPPED, VILLAGES, category, pages as groupPages } from './dex/groups.mjs'
import { ITEMS } from './dex/items.mjs'
import { MOBS, MOB_GROUPS } from './dex/mobs.mjs'
import { AFTER, LATER, OWN_ITEMS, OWN_MOBS, SECRET } from './dex/own.mjs'
import { POT_DISHES, thirst } from './dex/server.mjs'
import { VERSION, decodePng, downloadJar, encodePng, findJar } from './mc-jar.mjs'

const here = dirname(fileURLToPath(import.meta.url))
const docs = resolve(here, '../docs')
const out = join(docs, 'dex')
const publicDir = join(docs, 'public/dex')
const dataDir = join(docs, '.vitepress/data')
const pictures = resolve(process.env.WIKI_DEX || resolve(here, '../../.local/wiki-dex'))
const base = process.env.WIKI_BASE || '/'

const facts = JSON.parse(readFileSync(join(here, 'dex/facts.json'), 'utf8'))
const own = JSON.parse(readFileSync(join(dataDir, 'recipes.json'), 'utf8'))

rmSync(out, { recursive: true, force: true })
rmSync(publicDir, { recursive: true, force: true })
for (const d of [join(out, 'items'), join(out, 'mobs'), join(publicDir, 'mobs'), dataDir]) mkdirSync(d, { recursive: true })

const game = openGame(findJar() ?? (await downloadJar()))
const { ids, json, files, itemName, mobName, potionName, type, list, lang } = game
const { pages, pageOf } = groupPages(facts.order, itemName)
const problems = []

// ---- pictures: one sheet for all item icons, one for the small mob pictures ----

function sheet(dir, names, columns, size, file) {
  const place = {}
  const rows = Math.ceil(names.length / columns)
  const pixels = Buffer.alloc(columns * size * rows * size * 4)
  names.forEach(([id, path], n) => {
    const at = [n % columns, Math.floor(n / columns)]
    place[id] = at
    if (!existsSync(path)) return problems.push(`no picture: ${path}`)
    const img = decodePng(readFileSync(path))
    const k = Math.max(1, Math.floor(size / Math.max(img.width, img.height)))
    const [ox, oy] = [Math.floor((size - img.width * k) / 2), Math.floor((size - img.height * k) / 2)]
    for (let y = 0; y < img.height * k; y++) {
      for (let x = 0; x < img.width * k; x++) {
        const from = (Math.floor(y / k) * img.width + Math.floor(x / k)) * 4
        img.pixels.copy(pixels, ((at[1] * size + oy + y) * columns * size + at[0] * size + ox + x) * 4, from, from + 4)
      }
    }
  })
  writeFileSync(join(publicDir, file), encodePng({ width: columns * size, height: rows * size, pixels }))
  return place
}

const havePictures = existsSync(join(pictures, 'items'))
if (!havePictures) console.warn(`[dex] ${pictures} not found; building the item and mob pages without pictures.`)
// copy-recipes.mjs has drawn the icons of our items with a recipe; the pot dishes come straight from the mod
const ownIcon = (id) => (POT_DISHES[id] ? resolve(here, `../../client-mod/src/main/resources/assets/pyundlekit/textures/item/${id}.png`) : join(docs, `public/mc/pyundlekit/${id}.png`))
const ownIds = Object.values(AFTER).flat()
for (const id of Object.keys(OWN_ITEMS)) if (!ownIds.includes(id)) problems.push(`no place in the list for ${id}`)
const spots = sheet('', [
  ...[...facts.order].map((id) => [id, join(pictures, 'items', `${id}.png`)]),
  ['water_bottle', join(docs, 'public/mc/minecraft/water_bottle.png')],
  ...ownIds.map((id) => [`pyundlekit:${id}`, ownIcon(id)]),
], 40, 32, 'items.png')
const mobIds = Object.keys(MOBS)
const ownMobIds = Object.keys(OWN_MOBS)
const mobSpots = sheet('', [...mobIds, ...ownMobIds].map((id) => [id, join(pictures, 'mobs-small', `${id}.png`)]), 10, 80, 'mobs.png')
for (const id of [...mobIds, ...ownMobIds]) if (existsSync(join(pictures, 'mobs', `${id}.png`))) copyFileSync(join(pictures, 'mobs', `${id}.png`), join(publicDir, 'mobs', `${id}.png`))
{
  const heart = decodePng(game.read('assets/minecraft/textures/gui/sprites/hud/heart/container.png'))
  const full = decodePng(game.read('assets/minecraft/textures/gui/sprites/hud/heart/full.png'))
  for (let i = 0; i < heart.pixels.length; i += 4) if (full.pixels[i + 3]) full.pixels.copy(heart.pixels, i, i, i + 4)
  writeFileSync(join(publicDir, 'heart.png'), encodePng(heart))
}

// ---- pieces of a page ----

const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/"/g, '&quot;').replace(/'/g, '&#39;')
const isOwn = (id) => id.startsWith('pyundlekit:')
const ownName = (id) => OWN_ITEMS[id].name ?? POT_DISHES[id]?.name ?? own.items[`pyundlekit:${id}`].name
const nameOf = (id) => (isOwn(id) ? ownName(id.slice(11)) : itemName(id))
const mobNameOf = (id) => OWN_MOBS[id]?.name ?? mobName(id)
const itemUrl = (page) => `${base}dex/items/${page}.html`
const mobUrl = (id) => `${base}dex/mobs/${id}.html`
const guideUrl = (path) => base + path.slice(1).replace(/(#|$)/, '.html$1')
const urlOf = (id) => itemUrl(isOwn(id) ? id.slice(11) : pageOf[id])
const icon = (id, size) => {
  const at = spots[id]
  if (!at) problems.push(`no icon: ${id}`)
  return `<i class="it"${size ? ` data-s="${size}"` : ''} style="--x:${at?.[0] ?? 0};--y:${at?.[1] ?? 0}"></i>`
}
const mobIcon = (id) => `<i class="mb" style="--x:${mobSpots[id][0]};--y:${mobSpots[id][1]}"></i>`
const link = (id, text) => `<a${isOwn(id) ? ' class="own"' : ''} href="${urlOf(id)}">${esc(text ?? nameOf(id))}</a>`
const mobLink = (id, text) => (MOBS[id] || OWN_MOBS[id] ? `<a${OWN_MOBS[id] ? ' class="own"' : ''} href="${mobUrl(id)}">${esc(text ?? mobNameOf(id))}</a>` : esc(text ?? mobName(id)))
const cell = (id, text) => `<span class="cell">${icon(id)}${link(id, text)}</span>`
const pageCell = (page) => cell(pages[page].icon, pages[page].name)
const chip = (id, text) => `<a class="chip${isOwn(id) ? ' own' : ''}" href="${urlOf(id)}">${icon(id)}${esc(text ?? (isOwn(id) ? nameOf(id) : pages[pageOf[id]].name))}</a>`
const van = (a, b) => `<span class="van" tabindex="0">${a}<span class="t">바닐라 마인크래프트 설정입니다.</span></span> <b>${b}</b>`
const table = (head, rows) => (rows.length ? `<table><thead><tr>${head.map((h) => `<th${h.startsWith('#') ? ' class="n"' : ''}>${h.replace('#', '')}</th>`).join('')}</tr></thead><tbody>${rows.map((r) => `<tr>${r.map((c, i) => `<td${head[i].startsWith('#') ? ' class="n"' : ''}>${c}</td>`).join('')}</tr>`).join('')}</tbody></table>` : '')
const span = (a, b) => (a === b ? `${a}` : `${a}~${b}`)
const num = (v) => String(Math.round(v * 100) / 100)
const pct = (p) => {
  const v = p * 100
  return `${v >= 10 ? Math.round(v * 10) / 10 : v >= 0.1 ? Math.round(v * 100) / 100 : Math.round(v * 1000) / 1000}%`
}
const uniq = (l) => [...new Set(l)]
/** 받침이 있으면 앞의 조사, 없으면 뒤의 조사. */
const josa = (word, a, b) => {
  const c = word.replace(/\s*\(.*\)$/, '').charCodeAt(word.replace(/\s*\(.*\)$/, '').length - 1) - 0xac00
  return word + (c >= 0 && c < 11172 && c % 28 ? a : b)
}

const PARTICLES = [['을', '를'], ['이나', '나'], ['이면', '면'], ['이', '가'], ['은', '는'], ['과', '와'], ['으로', '로']]
/** The particle written after a link, in the form that fits the last syllable of the linked name. */
function particle(word, p) {
  const code = word.replace(/\s*\(.*\)$/, '').at(-1).charCodeAt(0) - 0xac00
  const pair = PARTICLES.find((x) => x.includes(p))
  if (!pair || code < 0 || code >= 11172) return p
  return pair[code % 28 === 0 || (pair[0] === '으로' && code % 28 === 8) ? 1 : 0]
}

/** Our own texts: [[id]] or [[id|text]] links to an item (ours too), [[mob:id]] to a mob, [[/path|text]] to a page, {{a|b}} is a vanilla value and ours. */
function text(s) {
  return s
    .replace(/\{\{([^|}]+)\|([^}]+)\}\}/g, (_, a, b) => van(a, b))
    .replace(/\[\[([^\]|]+)(?:\|([^\]]+))?\]\](?:(으로|이나|이면|을|를|이|가|은|는|과|와|로|나|면)(?=[ .,)]|$))?/g, (_, id, t, p) => {
      const html = textLink(id, t)
      return html + (p ? particle(html.replace(/<[^>]*>/g, ''), p) : '')
    })
}
function textLink(id, t) {
  if (id.startsWith('/')) return `<a href="${guideUrl(id)}">${t}</a>`
  if (id.startsWith('mob:')) {
    if (!MOBS[id.slice(4)] && !OWN_MOBS[id.slice(4)]) problems.push(`text links to unknown mob ${id}`)
    return mobLink(id.slice(4), t)
  }
  if (OWN_ITEMS[id]) return link(`pyundlekit:${id}`, t)
  if (pages[id]) return `<a href="${itemUrl(id)}">${esc(t ?? pages[id].name.replace(/ \(.*\)$/, ''))}</a>`
  if (!pageOf[id]) {
    problems.push(`text links to unknown item ${id}`)
    return t ?? id
  }
  return link(id, t)
}
const bullets = (l) => (l.length ? `<ul>${l.map((x) => `<li>${text(x)}</li>`).join('')}</ul>` : '')

// ---- recipes ----

const CRAFT = ['crafting_shaped', 'crafting_shapeless', 'crafting_transmute', 'crafting_dye', 'crafting_decorated_pot', 'crafting_imbue', 'crafting_special_firework_rocket', 'crafting_special_firework_star', 'crafting_special_firework_star_fade', 'crafting_special_shielddecoration', 'crafting_special_bookcloning']
const COOK = { smelting: '화로', blasting: '용광로', smoking: '훈연기', campfire_cooking: '모닥불' }

// recipes give the time in a furnace; these two work twice as fast (context_float_provider/cooking)
const FAST = new Set(['blasting', 'smoking'])

/** One recipe as { kind, cells: [ids per slot], out, count, time }, for vanilla files and for our own recipes alike. */
function readRecipe(name, r) {
  const t = type(r) === 'campfire' ? 'campfire_cooking' : type(r)
  const res = r.result ?? {}
  const base = { name, kind: 'craft', t, out: bare(typeof res === 'string' ? res : (res.id ?? res.item ?? '')), count: res.count ?? 1 }
  const own = (v) => list(v).flatMap((x) => (typeof x === 'string' && isOwn(x) ? [x] : ids(x)))
  const cells = Array(9).fill(null)
  if (t === 'crafting_shaped') {
    const h = r.pattern.length
    const w = Math.max(...r.pattern.map((p) => p.length))
    r.pattern.forEach((row, y) => [...row].forEach((c, x) => {
      if (c !== ' ' && r.key[c]) cells[(Math.floor((3 - h) / 2) + y) * 3 + Math.floor((3 - w) / 2) + x] = own(r.key[c])
    }))
  } else if (t === 'crafting_shapeless') r.ingredients.forEach((v, i) => (cells[i] = own(v)))
  else if (t === 'crafting_transmute') [r.input, r.material].forEach((v, i) => (cells[i] = own(v)))
  else if (t === 'crafting_dye') [r.target, r.dye].forEach((v, i) => (cells[i] = own(v)))
  else if (t === 'crafting_decorated_pot') [[1, r.back], [3, r.left], [5, r.right], [7, r.front]].forEach(([i, v]) => (cells[i] = own(v)))
  else if (t === 'crafting_imbue') cells.forEach((_, i) => (cells[i] = own(i === 4 ? r.source : r.material)))
  else if (t === 'crafting_special_firework_rocket') [r.shell, r.fuel].forEach((v, i) => (cells[i] = own(v)))
  else if (t === 'crafting_special_firework_star') [r.fuel, r.dye].forEach((v, i) => (cells[i] = own(v)))
  else if (t === 'crafting_special_firework_star_fade') [r.target, r.dye].forEach((v, i) => (cells[i] = own(v)))
  else if (t === 'crafting_special_shielddecoration') [r.target, r.banner].forEach((v, i) => (cells[i] = own(v)))
  else if (t === 'crafting_special_bookcloning') [r.source, r.material].forEach((v, i) => (cells[i] = own(v)))
  else if (COOK[t]) return { ...base, kind: 'cook', cells: [own(r.ingredient ?? r.input)], time: (r.cookingtime ?? r.cookTime ?? (t.startsWith('campfire') ? 600 : 200)) / (FAST.has(t) ? 2 : 1) }
  else if (t === 'stonecutting') return { ...base, kind: 'cut', cells: [own(r.ingredient)] }
  else if (t === 'smithing_transform' || t === 'smithing') return { ...base, kind: 'smith', cells: [own(r.template), own(r.base), own(r.addition)] }
  else return null
  return { ...base, cells }
}

const recipes = files('recipe').map((n) => readRecipe(n, json(n))).filter(Boolean)
const known = new Set([...CRAFT, ...Object.keys(COOK), 'stonecutting', 'smithing_transform', 'smithing_trim', 'brewing', 'crafting_special_bannerduplicate', 'crafting_special_mapextending', 'crafting_special_repairitem'])
for (const n of files('recipe')) if (!known.has(type(json(n)))) problems.push(`recipe type ${type(json(n))} (${n})`)
// the ember_ ones repeat a recipe for a station that is not told yet
const ownRecipes = Object.entries(own.recipes).filter(([k]) => !k.startsWith('ember_')).map(([k, r]) => readRecipe(k, r))
const pageSet = (options) => uniq(options.map((o) => (isOwn(o) ? o : pageOf[o]))).join('|')

/** Recipes that differ only in colour or wood become one that cycles through all of them, slot by slot in step. */
function merge(l) {
  const by = new Map()
  for (const r of l) {
    const key = JSON.stringify([r.kind, r.kind === 'cook' ? '' : r.t, r.count, pageOf[r.out] ?? r.out, r.cells.map((c) => c && pageSet(c)), r.kind === 'cook' ? r.time + r.t : 0])
    by.set(key, [...(by.get(key) ?? []), r])
  }
  return [...by.values()].map((group) => {
    if (group.length === 1) return { ...group[0], outs: [group[0].out] }
    const some = group.length > 24 ? group.filter((_, i) => i % Math.ceil(group.length / 24) === 0) : group
    const cells = some[0].cells.map((c, i) => {
      if (!c) return null
      const all = some.map((r) => r.cells[i])
      return all.every((o) => o.join() === all[0].join()) ? all[0] : all.map((o) => o[0])
    })
    return { ...some[0], cells, outs: some.map((r) => r.out) }
  })
}

function slot(options, cls = '', count = 1) {
  if (!options?.length) return `<span class="slot${cls}"></span>`
  const number = count > 1 ? `<img class="count" src="${base}mc/count/${count}.png" alt="${count}개" style="width:${String(count).length * 12}px">` : ''
  counts.add(count)
  if (uniq(options).length === 1) return `<span class="slot${cls}"><a href="${urlOf(options[0])}" aria-label="${esc(nameOf(options[0]))}">${icon(options[0])}</a>${number}<span class="t">${esc(nameOf(options[0]))}</span></span>`
  const data = options.slice(0, 40).map((o) => [...(spots[o] ?? [0, 0]), nameOf(o), urlOf(o)])
  return `<DexSlot cls="${cls.trim()}" :o='${JSON.stringify(data).replace(/'/g, '&#39;')}'>${number}</DexSlot>`
}
const counts = new Set()

function panel(r, caption) {
  const arrow = '<span class="arrow" aria-hidden="true"></span>'
  const label = `${caption ?? ''}${caption ? ' · ' : ''}${pages[pageOf[r.out]] && r.outs.length > 1 ? pages[pageOf[r.out]].name : nameOf(r.out)}${r.count > 1 ? ` ×${r.count}` : ''}`
  const body = r.kind === 'craft' ? `<div class="grid">${r.cells.map((c) => slot(c)).join('')}</div>${arrow}${slot(r.outs, ' res', r.count)}`
    : r.kind === 'smith' ? `<div class="smith">${r.cells.map((c) => slot(c)).join('')}</div>${arrow}${slot(r.outs, '', r.count)}`
      : `<div class="cook">${slot(r.cells[0])}<img class="flame" src="${base}mc/gui/flame.png" alt="">${slot(['coal'], ' fuel')}</div>${arrow}${slot(r.outs, ' res', r.count)}`
  return `<div class="rc"><div class="panel">${body}</div><span class="nm">${esc(label)}</span></div>`
}

/** A storage block taken apart again, and an ore baked that gives the same thing when mined: not ways to make something. */
const unpack = (r) => r.kind === 'craft' && r.count > 1 && r.cells.filter(Boolean).length === 1 && r.cells.some((c) => c?.every((o) => facts.blocks[o] && recipes.some((x) => x.out === o && x.kind === 'craft' && x.cells.some((y) => y?.includes(r.out)))))
const oreBaked = (r) => r.kind === 'cook' && r.cells[0].every((o) => /_ore$/.test(o) && game.drops(`blocks/${o}`).some((d) => !d.flags.silk && d.items.includes(r.out)))

function makeHtml(page) {
  const mine = recipes.filter((r) => page.members.includes(r.out) && !unpack(r) && !oreBaked(r) && !(r.t === 'crafting_dye' || r.t === 'crafting_special_shielddecoration'))
  const parts = panels(mine)
  const cut = merge(mine.filter((r) => r.kind === 'cut'))
  if (cut.length && !page.table) parts.push(`<div class="use">석재 절단기</div><div class="chips">${cut.map((r) => `<a class="chip" href="${itemUrl(pageOf[r.cells[0][0]])}">${icon(r.cells[0][0])}${esc(r.outs.length > 1 ? pages[pageOf[r.cells[0][0]]].name : nameOf(r.cells[0][0]))} 1개 → ${r.count}개</a>`).join('')}</div>`)
  return parts.join('\n\n')
}
/** Recipes at the crafting table, the smithing table and the furnaces. */
function panels(mine) {
  const by = (k) => merge(mine.filter((r) => r.kind === k))
  const parts = []
  const craft = by('craft')
  if (craft.length > 12) parts.push(`${craft.slice(0, 6).map((r) => panel(r)).join('')}<details class="box"><summary>나머지 조합법 ${craft.length - 6}개 보기</summary>${craft.slice(6).map((r) => panel(r)).join('')}</details>`)
  else if (craft.length) parts.push(craft.map((r) => panel(r)).join(''))
  if (by('smith').length) parts.push(by('smith').map((r) => panel(r, '대장장이 작업대')).join(''))
  // the furnace kinds of one ingredient share a panel
  const cook = new Map()
  for (const r of by('cook')) cook.set(pageSet(r.cells[0]), [...(cook.get(pageSet(r.cells[0])) ?? []), r])
  if (cook.size) parts.push([...cook.values()].map((l) => panel(l[0], l.sort((a, b) => Object.keys(COOK).indexOf(a.t) - Object.keys(COOK).indexOf(b.t)).map((r) => `${COOK[r.t]} ${r.time / 20}초`).join(', '))).join(''))
  return parts
}

// ---- where everything comes from ----

const sources = {} // page -> { container, mob, block, fish, barter, trade, gift, other }
const src = (id, kind, row) => {
  const page = pageOf[id]
  if (!page) return problems.push(`source of unknown item ${id}`)
  ;((sources[page] ??= {})[kind] ??= []).push({ id, ...row })
}

for (const ref of files('loot_table').map((n) => n.slice(11)).filter((r) => /^(chests|archaeology|pots|barrels|spawners|dispensers)\//.test(r))) {
  if (SKIPPED.includes(ref)) continue
  if (!CONTAINERS[ref]) {
    problems.push(`unnamed container ${ref}`)
    continue
  }
  for (const [id, r] of game.container(ref)) src(id, 'container', { place: CONTAINERS[ref], ...r })
}
for (const [id, r] of game.container('gameplay/fishing')) src(id, 'fish', r)
for (const [id, r] of game.container('gameplay/piglin_bartering')) src(id, 'barter', r)
for (const n of files('loot_table/gameplay/hero_of_the_village')) {
  const job = n.split('/').pop().replace('_gift', '')
  for (const [id] of game.container(n.slice(11))) src(id, 'gift', { job })
}

const seconds = (t) => (t >= 1200 ? `${Math.floor(t / 1200)}분${t % 1200 ? ` ${Math.round((t % 1200) / 20)}초` : ''}` : `${num(t / 20)}초`)
const steps = (a) => (a.length > 1 ? `${pct(a[0])} 확률 (${a.length > 3 ? '행운' : '약탈'} III이면 ${pct(a[Math.min(3, a.length - 1)])})` : `${pct(a[0])} 확률`)
const SKELETONS = '스켈레톤이 쏜 화살에 맞아 죽었을 때'

/** What has to happen for a mob to drop this. */
function mobNotes(r) {
  const f = r.flags
  const notes = []
  if (f.unknown) problems.push(`drop condition ${f.unknown}`)
  if (f.captain) notes.push('습격대장만')
  if (f.riding) notes.push(f.baby ? `${josa(mobName(f.riding), '을', '를')} 탄 아기만` : `${josa(mobName(f.riding), '을', '를')} 탄 것만`)
  if (f.size) notes.push(f.size === 1 ? '가장 작은 것만' : '가장 작은 것은 빼고')
  if (f.attacker) notes.push(SKELETONS)
  if (f.by) notes.push(f.by[0] === 'frog' ? `개구리${{ warm: '(하얀색)', cold: '(초록색)', temperate: '(주황색)' }[f.by[1]] ?? ''}가 잡아먹었을 때` : '쏜 화염구를 되받아쳐서 잡았을 때')
  if (f.source) notes.push('번개에 맞아 죽었을 때')
  if (f.player) notes.push('플레이어가 잡았을 때')
  if (f.chance) notes.push(steps(f.chance))
  if (r.pick > 1) notes.push(`${r.pick}가지 중 하나`)
  if (r.looting) notes.push('약탈 한 단계마다 최대 1개 더')
  if (r.cooked) notes.push('불에 타 죽으면 익힌 것으로 나옴')
  return notes.join(', ')
}
/** Rows of a mob's drops; what is chosen from one pool under the same conditions shares a row. */
function mobDrops(id) {
  const rows = []
  const code = MOBS[id].drops ?? []
  for (const [item, count, note] of code) rows.push({ items: [item], count: [].concat(count, count).slice(0, 2), flags: {}, note })
  const wool = new Set()
  for (const r of json(`loot_table/entities/${id}`) ? game.drops(`entities/${id}`) : []) {
    if (r.flags.color) {
      if (!wool.size) rows.push({ ...r, page: 'wool', note: '그 양의 색깔. 털이 깎이지 않았을 때' })
      wool.add(1)
      continue
    }
    const last = rows.at(-1)
    if (r.pool > 1 && last?.pool === r.pool && last.items[0] !== r.items[0] && JSON.stringify([last.flags, last.count]) === JSON.stringify([r.flags, r.count])) {
      last.items.push(...r.items)
      last.pick = last.items.length
      delete last.cooked
    } else rows.push({ ...r, pick: r.items.length })
  }
  return rows
}
const dropsOf = Object.fromEntries(mobIds.map((id) => [id, mobDrops(id)]))
for (const [mob, rows] of Object.entries(dropsOf)) {
  for (const r of rows) {
    for (const i of r.page ? pages[r.page].members : r.items) src(i, 'mob', { mob, row: r })
    if (r.cooked) src(r.cooked, 'mob', { mob, row: { ...r, cooked: null, fire: true } })
  }
}

const STATE = { age: '다 자랐을 때', half: null, waterlogged: null, facing: null, part: null, layers: null, berries: '열매가 달렸을 때' }
for (const n of files('loot_table/blocks')) {
  const block = n.split('/').pop()
  const f = facts.blocks[block]
  const page = pageOf[block] ?? pageOf[f?.[6]]
  for (const r of game.drops(n.slice(11))) for (const id of r.items) src(id, 'block', { block, page, row: r })
}
/** The note and count of a block that gives another item. */
function blockRow(r) {
  const f = r.flags
  const notes = []
  let [lo, hi] = r.count
  if (f.silk) notes.push('섬세한 손길')
  if (f.shear) notes.push('가위')
  if (f.shearSilk) notes.push('가위나 섬세한 손길')
  const age = (s) => s?.some((x) => !x.not && 'age' in x.state)
  if (age(f.states)) notes.push('다 자랐을 때')
  for (const m of r.more ?? []) {
    if (m.flags.states && !age(m.flags.states)) continue
    if (m.flags.states && age(m.flags.states)) notes.push(`다 자라면 ${span(...m.count)}개`)
  }
  if (f.chance) notes.push(steps(f.chance))
  if (f.table) notes.push(steps(f.table))
  if (r.share < 1) notes.push(`${pct(r.share)} 확률`)
  const b = r.bonus
  let best = 0
  if (b?.formula === 'ore_drops') best = hi * 4
  if (b?.formula === 'uniform_bonus_count') best = hi + 3 * b.bonusMultiplier
  if (b?.formula === 'binomial_with_bonus_count') [hi, best] = [hi + b.extra, hi + b.extra + 3]
  if (r.limit) [hi, best] = [Math.min(hi, r.limit), best && Math.min(best, r.limit)]
  if (best > hi) notes.push(`행운 III이면 최대 ${best}개`)
  if (r.rolls) [lo, hi] = [lo * r.rolls[0], hi * r.rolls[1]]
  return [span(lo, hi), notes.join(', ')]
}

// what villagers and the wandering trader sell and buy
const trades = [] // { job, level, give, giveCount, want: [[id, count]], note, extra }
const readTrades = (job, level, refs) => {
  for (const ref of refs) {
    const t = json(`villager_trade/${ref}`)
    const mods = list(t.given_item_modifier)
    const village = t.merchant_predicate?.predicate?.['minecraft:predicates']?.['minecraft:villager/variant']
    const villages = village && list(village).flatMap((v) => (v.startsWith('#') ? game.tag('villager_variant', v.slice(1)) : [bare(v)]))
    const levels = mods.find((m) => type(m) === 'enchant_with_levels' && m.include_additional_cost_component)
    const potion = (s) => bare(s.components?.['minecraft:potion_contents']?.potion ?? s.predicates?.['minecraft:potion_contents']?.potions ?? '')
    const thing = (s) => (bare(s.id) === 'potion' && potion(s) === 'water' ? 'water_bottle' : bare(s.id))
    const wants = [t.wants, ...list(t.additional_wants)].map((w) => [thing(w), w.count ?? 1])
    const price = levels ? game.range(levels.levels).map((v) => v + wants[0][1]) : null
    trades.push({
      job, level, give: thing(t.gives) === 'book' && mods.some((m) => type(m).startsWith('enchant')) ? 'enchanted_book' : thing(t.gives), giveCount: t.gives.count ?? 1, wants,
      price: mods.some((m) => type(m) === 'enchant_randomly' && m.include_additional_cost_component) ? [5, 64] : price,
      note: [mods.some((m) => type(m).startsWith('enchant')) && thing(t.gives) !== 'enchanted_book' ? '무작위 마법' : '', villages?.length ? `${villages.map((v) => VILLAGES[v] ?? v).join('·')} 주민만` : ''].filter(Boolean).join(', '),
    })
  }
}
const readTag = (ref) => json(`tags/villager_trade/${ref}`).values.flatMap((v) => (v.startsWith('#') ? readTag(bare(v.slice(1))) : [bare(v)]))
for (const job of Object.keys(JOBS)) for (let level = 1; level <= 5; level++) readTrades(job, level, readTag(`${job}/level_${level}`))
for (const k of ['buying', 'common', 'uncommon']) readTrades('wandering', k, readTag(`wandering_trader/${k}`))
const jobCell = (t) => (t.job === 'wandering' ? [mobLink('wandering_trader'), ''] : [JOBS[t.job], LEVELS[t.level]])
const amount = (id, n, all) => `<span class="cell">${icon(id)}${pageOf[id] === 'emerald' ? '' : `${all ? link(id, pages[pageOf[id]].name) : link(id)} `}${n}개</span>`
const tradeText = (t) => `<span class="tr">${t.wants.map(([id, n], i) => amount(id, i === 0 && t.price ? span(...t.price) : n, t.all)).join(' + ')} → ${amount(t.give, t.giveCount, t.all)}</span>`
/** Trades that differ only in colour or wood become one row. */
function sameTrades(l) {
  const by = new Map()
  for (const t of l) {
    const key = JSON.stringify([t.job, t.level, pageOf[t.give], t.giveCount, t.wants.map(([id, n]) => [pageOf[id], n]), t.price, t.note])
    by.set(key, [...(by.get(key) ?? []), t])
  }
  return [...by.values()].map((g) => (new Set(g.map((t) => JSON.stringify([t.give, t.wants]))).size > 1 ? { ...g[0], all: true } : g[0]))
}
for (const t of trades) src(t.give, 'trade', { trade: t })

// the rest: shearing, brushing, laying eggs and what only the game code gives
for (const [kind, ref, label, mob] of [
  ['shear', 'shearing/sheep', '가위로 양털을 깎으면', 'sheep'], ['shear', 'shearing/mooshroom', '가위로 버섯을 자르면', 'mooshroom'], ['shear', 'shearing/snow_golem', '가위로 호박을 벗기면', 'snow_golem'],
  ['shear', 'shearing/bogged', '가위로 버섯을 자르면', 'bogged'], ['lay', 'gameplay/chicken_lay', '가끔 낳는 알', 'chicken'], ['lay', 'gameplay/armadillo_shed', '가끔 떨어뜨리는 것', 'armadillo'],
  ['brush', 'brush/armadillo', '솔로 털면', 'armadillo'], ['lay', 'gameplay/sniffer_digging', '땅에서 파내는 것', 'sniffer'], ['lay', 'gameplay/panda_sneeze', '아기 판다가 가끔 재채기하면', 'panda'],
  ['lay', 'gameplay/turtle_grow', '아기 거북이 다 자라면', 'turtle'], ['lay', 'gameplay/cat_morning_gift', '길들인 고양이가 아침에 주는 선물', 'cat'],
]) {
  if (!json(`loot_table/${ref}`)) {
    problems.push(`no table ${ref}`)
    continue
  }
  const seen = new Set()
  for (const r of game.drops(ref)) for (const id of r.items) {
    if (seen.has(pageOf[id])) continue
    seen.add(pageOf[id])
    src(id, 'other', { text: `[[mob:${mob}]]: ${label} 나옵니다.`.replace('낳는 알 나옵니다', '알을 낳습니다').replace('떨어뜨리는 것 나옵니다', '하나씩 떨어뜨립니다').replace('파내는 것 나옵니다', '가끔 파냅니다').replace('주는 선물 나옵니다', '가끔 가져다줍니다'), kind })
  }
}

for (const [ref, text] of [
  ['harvest/beehive', '꿀이 가득 찬 [[bee_nest]]이나 [[beehive]]을 [[shears]]로 우클릭하면 N개 나옵니다.'],
  ['harvest/cave_vine', '열매가 달린 동굴 덩굴을 우클릭하면 N개 나옵니다.'],
  ['harvest/sweet_berry_bush', '열매가 달린 달콤한 열매 덤불을 우클릭하면 N개 나옵니다. 다 자랐으면 1개 더 나옵니다.'],
  ['carve/pumpkin', '[[pumpkin]]을 [[shears]]로 우클릭하면 N개 나옵니다. 호박은 [[carved_pumpkin]]이 됩니다.'],
  ['till/rooted_dirt', '[[rooted_dirt]]을 괭이로 우클릭하면 N개 나옵니다.'],
]) {
  const row = game.drops(ref).find((r) => !r.flags.states)
  src(row.items[0], 'other', { text: text.replace('N', span(...row.count)) })
}
for (const r of game.drops('charged_creeper/root')) src(r.items[0], 'other', { text: `번개 맞은 [[mob:creeper]]의 폭발로 [[mob:${r.flags.victim}]]${josa(mobName(r.flags.victim), '이', '가').slice(mobName(r.flags.victim).length)} 죽으면 1개 나옵니다.` })
for (const [page, t] of Object.entries(ITEMS)) for (const text of t.other ?? []) src(pages[page].icon, 'other', { text })

// ---- what everything is used for ----

const foods = {} // item page -> mobs that eat it
for (const n of files('tags/item').filter((f) => /_food$/.test(f))) {
  const mob = n.split('/').pop().replace('_food', '')
  if (!MOBS[mob] || mob === 'piglin') continue
  for (const id of game.tag('item', n.slice(10))) ((foods[pageOf[id]] ??= new Set()).add(mob))
}
const brews = files('recipe').map(json).filter((r) => type(r) === 'brewing').map((r) => ({
  from: bare(list(r.input.item)[0]), potion: bare(list(r.input.potion_contents?.potions ?? '')[0] ?? ''), by: ids(r.reagent.item)[0], to: bare(r.output.id), result: bare(r.output.components?.['minecraft:potion_contents']?.potion ?? ''),
}))
const potionLabel = (item, p) => `${/^long_/.test(p) ? '긴 ' : ''}${potionName(item, p)}${/^strong_/.test(p) ? ' II' : ''}`
const enchantments = files('enchantment').map((n) => {
  const e = json(n)
  const id = n.split('/').pop()
  return { id, name: lang[`enchantment.minecraft.${id}`] ?? id, max: e.max_level, items: ids(e.supported_items), curse: game.tag('enchantment', 'curse').includes(id) }
})
const roman = (n) => ['', 'I', 'II', 'III', 'IV', 'V'][n] ?? n
const repairs = {} // material page -> gear pages
for (const [id, f] of Object.entries(facts.items)) if (f.repair && pageOf[id]) for (const m of ids(f.repair)) ((repairs[pageOf[m]] ??= new Set()).add(pageOf[id]))
const burn = (ref) => {
  const v = json(`context_int_provider/${ref}`)
  return typeof v === 'number' ? v : v.left
}
const compost = (ref) => {
  const v = json(`context_int_provider/${ref}`)
  if (typeof v === 'number') return 1
  const l = v.default.distribution
  return l.filter((x) => x.data > 0).reduce((n, x) => n + x.weight, 0) / l.reduce((n, x) => n + x.weight, 0)
}

function usesHtml(page) {
  const mine = (r) => r.cells.some((c) => c?.some((o) => page.members.includes(o)))
  const chips = new Map() // category -> page or own item -> chip
  const put = (cat, key, html) => {
    if (!chips.has(cat)) chips.set(cat, new Map())
    chips.get(cat).set(key, html)
  }
  for (const r of recipes.filter(mine)) {
    const to = pageOf[r.out]
    if (!to || to === page.id) continue
    if (r.kind === 'cut' && page.members.length === 1 && ['stairs', 'slab', 'wall'].includes(to)) {
      put(cats[to], to, chip(r.out, pages[to].name))
      continue
    }
    put(cats[to], to, chip(pages[to].icon))
  }
  for (const r of ownRecipes.filter(mine)) put('편들 아이템', r.out, chip(r.out))
  for (const [dish, { needs }] of Object.entries(POT_DISHES)) if (needs.some((i) => page.members.includes(i))) put('조리 냄비 요리', dish, chip(`pyundlekit:${dish}`))
  if (page.id === 'water_bottle') for (const [id, k] of [['potion', '음식·물약']]) put(k, id, chip(id))
  const groups = [...chips].sort((a, b) => order(a[0]) - order(b[0]))
  const total = groups.reduce((n, [, m]) => n + m.size, 0)
  if (!total) return ''
  const line = (m) => `<div class="chips">${[...m.values()].join('')}</div>`
  if (total <= 8) return line(new Map(groups.flatMap(([, m]) => [...m])))
  return groups.map(([c, m]) => `<div class="use">${c}</div>${line(m)}`).join('')
}
const order = (c) => (CATEGORIES.includes(c) ? CATEGORIES.indexOf(c) : 99)

// ---- an item page ----

const cats = Object.fromEntries(Object.values(pages).map((p) => [p.id, category(p, facts)]))
const TOOL = { pickaxe: '곡괭이', axe: '도끼', shovel: '삽', hoe: '괭이' }
const mineable = Object.fromEntries(Object.keys(TOOL).map((t) => [t, new Set(game.tag('block', `mineable/${t}`))]))
const tier = [['diamond', '다이아몬드'], ['iron', '철'], ['stone', '돌']].map(([t, n]) => [new Set(game.tag('block', `needs_${t}_tool`)), n])
function toolOf(block) {
  const f = facts.blocks[block]
  if (!f || f[0] < 0) return f ? '캘 수 없음' : null
  const tool = Object.keys(TOOL).find((t) => mineable[t].has(block))
  if (!tool) return f[5] ? '알맞은 도구' : '맨손'
  const need = tier.find(([s]) => s.has(block))?.[1]
  return f[5] ? (need ? `${need} ${TOOL[tool]} 이상` : TOOL[tool]) : `맨손 (${TOOL[tool]}가 빠름)`.replace('삽가', '삽이')
}
const spread = (page, get) => {
  const v = uniq(page.members.map(get).filter((x) => x !== undefined && x !== null))
  if (!v.length) return null
  if (v.length === 1) return v[0]
  return v.every((x) => typeof x === 'number') ? `${num(Math.min(...v))}~${num(Math.max(...v))}` : v.length < 4 ? v.join(', ') : null
}

function infoRows(page) {
  const own = ITEMS[page.id]?.info
  const f = (k) => spread(page, (id) => facts.items[id]?.[k])
  const b = (i) => spread(page, (id) => facts.blocks[id]?.[i])
  const rows = [['분류', cats[page.id]]]
  const stack = page.id === 'water_bottle' ? 1 : spread(page, (id) => facts.items[id]?.stack ?? 64)
  rows.push(['한 칸에', page.id === 'water_bottle' ? van('1개', `${thirst.stack}개`) : `${stack}개`])
  if (own) return [...rows, ...own.map(([k, v]) => [k, text(v)])]
  if (f('damage')) rows.push(['공격력', f('damage')], ['공격 속도', f('speed')])
  if (f('armor')) rows.push(['방어', f('armor')])
  if (f('toughness')) rows.push(['방어 강도', f('toughness')])
  if (f('durability')) rows.push(['내구도', f('durability')])
  const food = facts.items[page.icon]?.food
  if (food) rows.push(['배고픔', `+${food[0]}`], ['포만감', `+${num(food[1])}`])
  const water = thirst.of(page.icon)
  if (water) rows.push(['갈증', van('변화 없음', water > 0 ? `+${water}` : `${water}`)])
  const repair = facts.items[page.icon]?.repair
  if (repair) {
    const l = uniq(ids(repair).map((i) => pageOf[i]))
    rows.push(['수리 재료', l.length > 2 ? `${link(pages[l[0]].icon, pages[l[0]].name.replace(/ \(.*/, ''))} 등` : l.map((i) => link(pages[i].icon, pages[i].name.replace(/ \(.*/, ''))).join(', ')])
  }
  if (b(0) !== null) {
    rows.push(['캐는 도구', spread(page, toolOf) ?? '재질마다 다름'])
    if (rows.length < 8 && facts.blocks[page.icon][0] >= 0) rows.push(['굳기', b(0)], ['폭발 저항', b(1)])
    const glow = page.members.length === 1 ? facts.blocks[page.icon].slice(2, 5) : null
    if (glow?.[2]) rows.push(['빛', glow[0] ? `밝기 ${glow[0]}` : `켜지면 ${glow[2]}`])
  }
  return rows
}
const infoBox = (pic, rows) => `<div class="inf"><div class="pic">${pic}</div><dl>${rows.map(([k, v]) => `<div><dt>${k}</dt><dd>${v}</dd></div>`).join('')}</dl></div>`

/** Who, level, trade and condition; a column in which no row says anything is left out. */
function tradeTable(l) {
  const rows = l.map((t) => [...jobCell(t), tradeText(t), t.note])
  const keep = [0, 1, 2, 3].filter((i) => rows.some((r) => r[i]))
  return collapse(keep.map((i) => ['누구', '등급', '거래', '조건'][i]), rows.map((r) => keep.map((i) => r[i] || '-')), '개')
}
const collapse = (head, rows, what) => (rows.length > 9 ? `${table(head, rows.slice(0, 6))}<details class="box"><summary>나머지 ${rows.length - 6}${what} 보기</summary>${table(head, rows.slice(6))}</details>` : table(head, rows))
const wide = (page) => page.members.length > 1

function sourceHtml(page) {
  const s = sources[page.id] ?? {}
  const parts = []
  const note = [...(ITEMS[page.id]?.get ?? [])]
  const which = (id) => (wide(page) ? `${esc(nameOf(id))} ` : '')

  // mining: other blocks that give this, and whether the block gives itself
  const other = new Map()
  for (const b of s.block ?? []) {
    if (b.page === page.id && page.members.includes(b.block)) continue
    if (b.row.flags.states?.some((x) => !x.not && 'half' in x.state && x.state.half === 'upper')) continue
    const [count, notes] = blockRow(b.row)
    if (count === '0') continue
    const key = `${b.page ?? b.block}|${count}|${notes}`
    if (!other.has(key)) other.set(key, { ...b, count, notes, blocks: new Set() })
    other.get(key).blocks.add(b.block)
  }
  const blockName = (id) => lang[`block.minecraft.${id}`] ?? id
  const rows = [...other.values()].map((b) => {
    const p = b.page && pages[b.page]
    const one = b.blocks.size === 1 && p && p.members.length > 1
    return [p ? cell(one && pageOf[[...b.blocks][0]] ? [...b.blocks][0] : p.icon, one ? blockName([...b.blocks][0]) : p.name) : esc(blockName(b.block)), b.count, b.notes || '-']
  })
  if (recipes.some((r) => page.members.includes(r.out) && oreBaked(r))) note.push('섬세한 손길로 캔 광석 블록을 화로에 구워도 나옵니다.')
  const mining = [bullets(note), rows.length ? collapse(['블록', '#개수', '조건'], rows, '개') : ''].filter(Boolean).join('\n\n')
  const self = selfDrop(page)
  const natural = inWorld(page)
  const selfLine = facts.blocks[page.icon] && natural && self === 'plain' && !note.length && !rows.length ? '<p>부수면 그대로 나옵니다.</p>' : self === 'silk' && natural ? '<p>섬세한 손길 마법이 붙은 도구로 캐면 그대로 나옵니다.</p>' : self === 'shears' ? '<p>가위나 섬세한 손길 마법이 붙은 도구로 캐면 그대로 나옵니다.</p>' : self === 'onlyShears' ? '<p>가위로 자르면 그대로 나옵니다.</p>' : ''
  if (mining || selfLine) parts.push(['캐기', [selfLine, mining].filter(Boolean).join('\n\n'), rows.length || selfLine])

  const mobs = uniq((s.mob ?? []).map((m) => m.row)).map((row) => (s.mob ?? []).find((m) => m.row === row))
  if (mobs.length) {
    const l = mobs.map(({ mob, row, id }) => [`<span class="cell">${mobIcon(mob)}${mobLink(mob)}</span>`, `${wide(page) && !row.page && row.items.length === 1 ? which(id) : ''}${span(...row.count)}`, [row.fire ? '불에 타 죽었을 때' : '', row.note ?? mobNotes({ ...row, pick: row.pick > 1 && pageOf[row.items[0]] !== page.id ? row.pick : 0 })].filter(Boolean).join(', ') || '-'])
    parts.push(['몹', collapse(['몹', '#개수', '조건'], uniq(l.map((x) => JSON.stringify(x))).map((x) => JSON.parse(x)), '마리')])
  }
  const boxes = (s.container ?? []).sort((a, b) => b.p - a.p)
  if (boxes.length) {
    const head = [wide(page) ? '종류' : '', '곳', '#나올 확률', '#한 번에'].filter(Boolean)
    parts.push(['상자·유적', collapse(head, boxes.map((c) => [...(wide(page) ? [`<span class="cell">${icon(c.id)}${esc(nameOf(c.id))}</span>`] : []), c.place + (c.biome ? ` (${list(c.biome).map((x) => lang[`biome.minecraft.${bare(x)}`] ?? x).join(', ')}에서만)` : ''), pct(c.p), span(c.min, c.max)]), '곳')])
  }
  const back = merge(recipes.filter((r) => page.members.includes(r.out) && unpack(r)))
  const sold = sameTrades((s.trade ?? []).map((x) => x.trade))
  if (sold.length) parts.push(['거래로 사기', tradeTable(sold)])
  const rest = [
    ...uniq((s.other ?? []).map((o) => o.text)).map(text),
    ...(s.fish ?? []).map((f) => `낚시: ${which(f.id)}${pct(f.p)} 확률${f.biome ? ' (정글에서만)' : ''}${['name_tag', 'saddle', 'bow', 'enchanted_book', 'nautilus_shell'].includes(f.id) ? '. 넓게 트인 물에서만 낚입니다' : ''}`),
    ...(s.barter ?? []).map((f) => `${mobLink('piglin', '피글린')}에게 금 주괴를 주면 ${pct(f.p)} 확률로 ${which(f.id)}${span(f.min, f.max)}개를 줍니다.`),
    ...(uniq((s.gift ?? []).map((g) => g.job)).length ? [`습격을 막아 낸 뒤 마을 영웅 효과가 있으면 ${uniq(s.gift.map((g) => (g.job === 'baby' ? '아기 주민' : g.job === 'unemployed' ? '직업 없는 주민' : JOBS[g.job] ?? g.job))).join(', ')}이 선물로 던져 주기도 합니다.`.replace(/(업자|작자|직자|어부|농부|사서|양치기|장이)이 선물로/, '$1가 선물로')] : []),
  ]
  if (back.length) parts.push(['블록에서 되돌리기', back.map((r) => panel(r)).join('')])
  if (rest.length) parts.push([parts.length ? '그 밖에' : '', `<ul>${rest.map((x) => `<li>${x}</li>`).join('')}</ul>`])
  return parts.length === 1 && (parts[0][0] === '캐기' || !parts[0][0]) ? parts[0][1] : parts.map(([h, html]) => `### ${h}\n\n${html}`).join('\n\n')
}

const hasRecipe = (page) => recipes.some((r) => page.members.includes(r.out) && r.kind !== 'cut' && !unpack(r) && !oreBaked(r) && !r.cells.some((c) => c?.some((o) => pageOf[o] === page.id)))
/** Whether its block stands in the world by itself: not the storage blocks that only people make. */
const inWorld = (page) => !hasRecipe(page) || cats[page.id] === '자연·식물' || ['raw_iron_block', 'raw_copper_block', 'amethyst_block'].includes(page.id)

/** What a block of this page gives when broken: itself always, only with silk touch, only with shears, or never. */
function selfDrop(page) {
  const block = facts.blocks[page.icon] ? page.icon : null
  if (!block || !json(`loot_table/blocks/${block}`)) return null
  const rows = game.drops(`blocks/${block}`).filter((r) => r.items.some((i) => page.members.includes(i)))
  if (!rows.length) return 'never'
  if (rows.some((r) => !r.flags.silk && !r.flags.shearSilk && !r.flags.shear)) return 'plain'
  return rows.some((r) => r.flags.shearSilk) ? 'shears' : rows.some((r) => r.flags.shear) ? 'onlyShears' : 'silk'
}

const LABELS = [['craft', '제작'], ['cook', '굽기·제련'], ['smith', '대장장이 작업대'], ['cut', '석재 절단기']]
function waysOf(page) {
  const s = sources[page.id] ?? {}
  const ways = []
  const mined = (s.block ?? []).some((b) => b.page !== page.id) || (['plain', 'silk', 'shears', 'onlyShears'].includes(selfDrop(page)) && inWorld(page))
  if (mined && cats[page.id] !== '그 밖') ways.push('캐기')
  for (const [k, n] of LABELS) if (recipes.some((r) => r.kind === k && page.members.includes(r.out))) ways.push(n)
  if (brews.some((b) => page.members.includes(b.to))) ways.push('양조')
  if (s.mob) ways.push('몹')
  if (s.container) ways.push('상자')
  if (s.trade?.some((t) => t.trade.job !== 'wandering')) ways.push('주민 거래')
  if (s.trade?.some((t) => t.trade.job === 'wandering')) ways.push('떠돌이 상인')
  if (s.fish) ways.push('낚시')
  if (s.barter) ways.push('피글린 물물교환')
  ways.push(...(ITEMS[page.id]?.ways ?? []))
  if (s.other && !ways.length) ways.push('그 밖의 방법')
  return uniq(ways)
}

function membersHtml(page) {
  if (!wide(page) || page.id === 'enchanted_book') return ''
  if (page.table) {
    const key = (id) => recipes.find((r) => r.out === id && r.kind === 'craft') ?? recipes.find((r) => r.out === id)
    const rows = page.members.map((id) => {
      const from = uniq((key(id)?.cells ?? []).filter(Boolean).map((c) => c[0]))
      return [`<span class="cell">${icon(id)}${esc(nameOf(id))}</span>`, from.length ? from.map((i) => cell(i)).join(' ') : '만들 수 없음']
    })
    return collapse(['종류', '재료'], rows, '종')
  }
  return `<div class="kinds">${page.members.map((id) => `<span class="cell">${icon(id)}${esc(nameOf(id))}</span>`).join('')}</div>`
}

function potionHtml(page) {
  const l = brews.filter((b) => b.to === page.id && b.result && b.from === page.id)
  if (!l.length) return ''
  const rows = l.map((b) => [`<span class="nw">${esc(potionLabel(page.id, b.result))}</span>`, esc(b.potion === 'water' ? '물병' : potionLabel(page.id, b.potion)), cell(b.by), (facts.potions[b.result] ?? []).map(([e, a, t]) => `${lang[`effect.minecraft.${e}`] ?? e}${a ? ` ${roman(a + 1)}` : ''}${t > 1 ? ` ${seconds(page.id === 'lingering_potion' ? t / 4 : t)}` : ''}`).join(', ') || '효과 없음'])
  return table(['물약', '넣는 병', '재료', '효과'], uniq(rows.map((r) => JSON.stringify(r))).map((r) => JSON.parse(r)))
}

// pages the Korean Minecraft Wiki keeps under a general title (checked 2026-12-22)
const WIKI_TITLE = [[/ 갑옷 장식$|^네더라이트 강화$/, '대장장이 형판'], [/ 말 갑옷$/, '말 갑옷'], [/^가죽 모자$/, '투구'], [/^가죽 조끼$/, '흉갑'], [/^가죽 바지$/, '레깅스'], [/^가죽 장화$/, '부츠'], [/^(?:나무|구리|돌|금|철|다이아몬드|네더라이트|가죽|사슬) (검|삽|괭이|도끼|곡괭이|창|투구|흉갑|레깅스|부츠)$/, '$1'], [/^벽돌 현수막 무늬$/, '현수막 무늬'], [/^분광 화살$/, '화살'], [/^구리 골렘 석상$/, '구리 골렘 동상']]
const wikiTitle = (name) => WIKI_TITLE.reduce((n, [from, to]) => (from.test(name) ? name.replace(from, to).replace(/^.* (?=대장장이 형판|말 갑옷)/, '') : n), name)
const wikiLink = (name, title) => `<p class="src">바닐라 마인크래프트 ${VERSION} 게임 데이터 기준입니다. 더 자세한 내용: <a href="https://ko.minecraft.wiki/w/${encodeURIComponent(title.replace(/ /g, '_'))}" target="_blank" rel="noopener">마인크래프트 위키의 &#39;${esc(name)}&#39; 문서</a></p>`

function front(title, kind, cat, words) {
  return `---\ntitle: ${JSON.stringify(title)}\ndex: ${kind}\ncategory: ${JSON.stringify(cat)}\nwords: ${JSON.stringify(words)}\npageClass: dex dex-${kind}\nprev: false\nnext: false\n---\n\n`
}
const crumb = (to, a, b) => `<div class="crumb"><a href="${base}dex/${to}.html">${a}</a> › ${b}</div>`

function itemPage(page) {
  const t = ITEMS[page.id] ?? {}
  const parts = []
  const add = (title, body) => body && parts.push(`## ${title}\n\n${body}`)
  page.table = ['stairs', 'slab', 'wall', 'door', 'trapdoor', 'button', 'pressure_plate', 'fence'].includes(page.id)
  add('종류', membersHtml(page))
  add('만들기', [makeHtml(page), t.make ? bullets(t.make) : ''].filter(Boolean).join('\n\n'))
  add('양조하기', potionHtml(page))
  const found = sourceHtml(page)
  add('얻는 곳', found)
  const made = makeHtml(page) || potionHtml(page) || brews.some((b) => page.members.includes(b.to))
  if (!found && !made) {
    if (cats[page.id] === '그 밖' || t.none) add('얻는 곳', '<p>생존 모드에서는 얻을 수 없습니다.</p>')
    else problems.push(`no source: ${page.id} (${page.name})`)
  }

  const uses = []
  const use = (title, body) => body && uses.push([title, body])
  const chips = usesHtml(page)
  use('이걸로 만드는 것', chips && `${page.id === 'diamond' ? '<p>누르면 그 아이템 페이지로 갑니다. 조합법은 거기에 있습니다.</p>\n\n' : ''}${chips}`)
  const reagent = brews.filter((b) => page.members.includes(b.by) && b.from === 'potion' && b.to === 'potion')
  use('물약 재료', reagent.length ? table(['넣는 병', '나오는 물약'], reagent.map((b) => [esc(b.potion === 'water' ? '물병' : potionLabel('potion', b.potion)), esc(potionLabel('potion', b.result))])) : '')
  const sells = sameTrades(trades.filter((x) => x.wants.some(([id]) => page.members.includes(id)) && page.id !== 'emerald'))
  use('주민에게 팔기', sells.length ? tradeTable(sells) : '')
  const more = []
  const f = facts.items[page.icon] ?? {}
  if (page.members.some((id) => game.tag('item', 'beacon_payment_items').includes(id))) more.push(`${text('[[beacon]]')}에 넣어 효과를 켤 수 있습니다.`)
  if (f.trim) more.push('갑옷 장식의 색으로 쓸 수 있습니다.')
  if (repairs[page.id]) {
    const l = [...repairs[page.id]]
    more.push(`모루에서 ${l.length > 6 ? `${l.slice(0, 5).map((p) => link(pages[p].icon, pages[p].name)).join(', ')} 등 장비 ${l.length}가지를` : josa(l.map((p) => link(pages[p].icon, pages[p].name)).join(', '), '', '') + '의 내구도를'} 고칠 수 있습니다.`)
  }
  if (foods[page.id]) more.push(`먹일 수 있는 몹: ${[...foods[page.id]].map((m) => mobLink(m)).join(', ')}`)
  const fuel = uniq(page.members.map((id) => facts.items[id]?.fuel).filter(Boolean).map(burn))
  if (fuel.length) more.push(`화로 연료로 쓰면 ${fuel.length === 1 ? `아이템 ${num(fuel[0] / 200)}개를 구울 수 있습니다 (${seconds(fuel[0])})` : `아이템 ${num(Math.min(...fuel) / 200)}~${num(Math.max(...fuel) / 200)}개를 구울 수 있습니다`}.`)
  const layers = uniq(page.members.map((id) => facts.items[id]?.compost).filter(Boolean).map(compost))
  if (layers.length) more.push(`${text('[[composter]]')}에 넣으면 ${layers.map(pct).join(' 또는 ')} 확률로 한 층이 찹니다.`)
  for (const x of t.use ?? []) more.push(text(x))
  use(uses.length ? '그 밖에' : '', more.length ? `<ul>${more.map((x) => `<li>${x}</li>`).join('')}</ul>` : '')
  add('쓰는 곳', uses.length === 1 && uses[0][0] !== '이걸로 만드는 것' && uses[0][0] !== '주민에게 팔기' && uses[0][0] !== '물약 재료' ? uses[0][1] : uses.map(([h, b]) => `### ${h || '그 밖에'}\n\n${b}`).join('\n\n'))

  const magic = enchantments.filter((e) => e.items.some((i) => page.members.includes(i)))
  if (page.id !== 'enchanted_book' && magic.length && page.id !== 'book') add('붙일 수 있는 마법', `<div class="magic">${[...magic.filter((e) => !e.curse), ...magic.filter((e) => e.curse)].map((e) => `<span${e.curse ? ' class="curse"' : ''}>${esc(e.name)}${e.max > 1 ? ` ${roman(e.max)}` : ''}</span>`).join('')}</div>`)
  if (page.id === 'enchanted_book') add('마법 목록', table(['마법', '최고 단계', '붙는 곳'], enchantments.sort((a, b) => a.name.localeCompare(b.name, 'ko')).map((e) => [esc(e.name), roman(e.max), esc(enchantOn(e))])))

  const tips = [...(t.tips ?? [])]
  const self = selfDrop(page)
  if (!inWorld(page)) {
    if (self === 'silk') tips.push('섬세한 손길 마법이 없는 도구로 부수면 그대로 나오지 않습니다.')
    if (self === 'never') tips.push('설치한 뒤 부수면 다시 나오지 않습니다.')
  }
  if (f.fireproof) tips.push('불이나 용암에 떨어져도 타지 않습니다.')
  add('알아 둘 것', bullets(tips))

  const intro = t.intro ? `<p>${text(t.intro)}</p>\n\n` : ''
  const icons = wide(page) ? `<span class="pics">${page.members.length > 3 ? [0, 1, 2, 3].map((k) => icon(page.members[Math.floor((k * page.members.length) / 4)], 48)).join('') : page.members.map((m) => icon(m, 48)).join('')}</span>` : icon(page.icon, 96)
  const wiki = t.wiki ?? wikiTitle(page.name.replace(/ \(.*\)$/, ''))
  const words = uniq([...(wide(page) ? page.members.map(nameOf) : []), ...(t.words ?? [])]).filter((w) => w !== page.name)
  return `${front(page.name, 'item', `아이템 › ${cats[page.id]}`, words)}${crumb('items', '아이템 도감', cats[page.id])}\n\n# ${icon(page.icon)}${page.name}\n\n${infoBox(icons, infoRows(page))}\n\n${intro}${parts.join('\n\n')}\n\n${wikiLink(wiki, wiki)}\n`
}
const ENCHANT_ON = [['투구', 'helmet'], ['흉갑', 'chestplate'], ['레깅스', 'leggings'], ['부츠', 'boots'], ['검', 'sword'], ['창', 'spear'], ['도끼', '_axe'], ['곡괭이', 'pickaxe'], ['삽', 'shovel'], ['괭이', 'hoe'], ['활', /^bow$/], ['쇠뇌', 'crossbow'], ['삼지창', 'trident'], ['철퇴', 'mace'], ['낚싯대', 'fishing_rod'], ['가위', 'shears'], ['방패', 'shield'], ['겉날개', 'elytra']]
function enchantOn(e) {
  const l = ENCHANT_ON.filter(([, k]) => e.items.some((i) => (k instanceof RegExp ? k.test(i) : i.includes(k)))).map(([n]) => n)
  return l.length >= 15 ? '내구도가 있는 모든 장비' : ['투구', '흉갑', '레깅스', '부츠'].every((x) => l.includes(x)) ? ['갑옷 전부', ...l.filter((x) => !['투구', '흉갑', '레깅스', '부츠'].includes(x))].join(', ') : l.join(', ')
}

// ---- a mob page ----

const heart = (v) => `<span class="hp"><img src="${base}dex/heart.png" alt="체력">${v}</span>`
function mobPage(id) {
  const m = MOBS[id]
  const f = facts.mobs[id]
  const name = mobName(id)
  const health = heart(m.health ?? num(f.health))
  const rows = [['분류', m.group], ['체력', m.stronger ? van(health, m.stronger) : health]]
  if (m.attack) rows.push(['공격력', text(m.attack)])
  if (m.armor) rows.push(['방어', van(num(f.armor ?? 0), m.armor)])
  else if (f.armor) rows.push(['방어', num(f.armor)])
  rows.push(['크기', m.size ?? `너비 ${num(f.size[0])}, 높이 ${num(f.size[1])}`])
  if (f.knockback >= 1) rows.push(['밀치기', '밀리지 않음'])
  rows.push(['나오는 곳', text(m.where)])
  const parts = []
  const drops = [...dropsOf[id], ...(m.ownDrops ?? []).map(([item, count, note]) => ({ items: [`pyundlekit:${item}`], count: [count, count], note }))]
  if (drops.length) {
    const cells = (r) => (r.page ? pageCell(r.page) : r.items.length > 4 ? pageCell(pageOf[r.items[0]]) : `<span class="cell">${r.items.map((i) => icon(i) + link(i)).join('')}</span>`)
    const l = drops.map((r) => [cells(r), span(...r.count), r.note ?? (mobNotes(r) || '-')])
    parts.push(`## 떨어뜨리는 것\n\n${l.every((r) => r[2] === '-') ? table(['아이템', '#개수'], l.map((r) => r.slice(0, 2))) : table(['아이템', '#개수', '조건'], l)}${m.dropNote ? `\n\n<p>${text(m.dropNote)}</p>` : ''}`)
  }
  if (m.extra) parts.push(...m.extra.map(([h, html]) => `## ${h}\n\n${html.replace(/\[ICON:([a-z_]+)\]/g, (_, i) => icon(i, 64)).split('\n\n').map((x) => (x.startsWith('<') ? x : `<p>${text(x)}</p>`)).join('\n\n')}`))
  const eats = Object.entries(foods).filter(([, s]) => s.has(id)).map(([p]) => link(pages[p].icon, pages[p].name))
  const tips = [...(m.tips ?? []).map(text), ...(eats.length && !m.noFood ? [`먹는 것: ${eats.length > 10 ? `${eats.slice(0, 8).join(', ')} 등` : eats.join(', ')}`] : [])]
  parts.push(`## 알아 둘 것\n\n<ul>${tips.map((x) => `<li>${x}</li>`).join('')}</ul>`)
  const wiki = m.wiki ?? name
  return `${front(name, 'mob', `몹 › ${m.group}`, m.words ?? [])}${crumb('mobs', '몹 도감', m.group)}\n\n# ${name}\n\n${infoBox(`<img src="${base}dex/mobs/${id}.png" alt="${esc(name)}">`, rows)}\n\n<p>${text(m.intro)}</p>\n\n${parts.join('\n\n')}\n\n${wikiLink(wiki, wiki)}\n`
}

// ---- pages of what only our server has ----

const ownPlace = Object.fromEntries(Object.entries(AFTER).flatMap(([page, l]) => l.map((id) => [id, cats[page]])))
const ownSrc = (what, [path, name]) => `<p class="src">${what} 더 자세한 안내: <a href="${guideUrl(path)}">${esc(name)}</a></p>`
const ownMade = (id) => ownRecipes.filter((r) => r.out === `pyundlekit:${id}`)
const KIND = { craft: '제작', cook: '굽기·제련', smith: '대장장이 작업대' }
const ownWays = (id) => OWN_ITEMS[id].ways ?? uniq(ownMade(id).map((r) => KIND[r.kind])).join(', ')
const VESSEL = { bowl: 'bowl', bottle: 'glass_bottle', boiled_water: 'pyundlekit:boiled_water' }

function potHtml(id) {
  const d = POT_DISHES[id]
  const part = ([l, n]) => `<span class="cell">${l.map((i) => icon(i) + link(i)).join('또는')}${n > 1 ? ` ${n}개` : ''}</span>`
  return `<p>${text('[[cooking_pot]]에 아래 재료를 넣습니다. 순서는 상관없습니다.')}</p>\n\n${table(['재료', '물', '그릇', ...(d.count > 1 ? ['나오는 수'] : [])], [[`<span class="drops">${d.parts.map(part).join('')}</span>`, d.water ? '필요' : '-', VESSEL[d.container] ? cell(VESSEL[d.container]) : '-', ...(d.count > 1 ? [`${d.count}개`] : [])]])}`
}

function ownItemPage(id) {
  const t = OWN_ITEMS[id]
  const full = `pyundlekit:${id}`
  const parts = []
  const add = (title, body) => body && parts.push(`## ${title}\n\n${body}`)
  add('만들기', [t.pot ? potHtml(id) : panels(ownMade(id)).join('\n\n'), bullets(t.make ?? [])].filter(Boolean).join('\n\n'))
  add('얻는 곳', bullets(t.get ?? []))
  const to = uniq([
    ...ownRecipes.filter((r) => r.out !== full && r.cells.some((c) => c?.includes(full))).map((r) => r.out),
    ...Object.entries(POT_DISHES).filter(([, d]) => VESSEL[d.container] === full).map(([dish]) => `pyundlekit:${dish}`),
  ])
  const chips = to.length ? `<div class="chips">${to.map((i) => chip(i)).join('')}</div>` : ''
  const uses = bullets(t.use ?? [])
  add('쓰는 곳', chips && uses ? `### 이걸로 만드는 것\n\n${chips}\n\n### 그 밖에\n\n${uses}` : chips ? `### 이걸로 만드는 것\n\n${chips}` : uses)
  add('알아 둘 것', bullets(t.tips ?? []))
  if (!t.pot && !ownMade(id).length && !t.get) problems.push(`no source: ${full}`)
  const name = ownName(id)
  const rows = [['분류', ownPlace[id]], ['한 칸에', `${t.stack ?? 64}개`], ...(t.info ?? []).map(([k, v]) => [k, text(String(v))]), ['얻는 방법', ownWays(id)]]
  return `${front(name, 'item', `아이템 › ${ownPlace[id]}`, ['편들 아이템', ...(t.words ?? [])])}${crumb('items', '아이템 도감', ownPlace[id])}\n\n# ${icon(full)}<span class="own">${name}</span>\n\n${infoBox(icon(full, 96), rows)}\n\n<p>${text(t.intro)}</p>\n\n${parts.join('\n\n')}\n\n${ownSrc('편들 서버에만 있는 아이템입니다.', t.guide)}\n`
}

function ownMobPage(id) {
  const m = OWN_MOBS[id]
  const later = `<span class="later">${LATER}</span>`
  const rows = [['분류', m.group], ['체력', m.health ? heart(m.health) : later], ['공격력', later], ...(m.after ? [['원래 몹', mobLink(m.after)]] : []), ['나오는 곳', text(m.where)]]
  const parts = []
  if (m.seal) parts.push(`## 도전하기\n\n<p>${text(`[[${m.seal}]]을 들고 우클릭하면 보스 아레나로 들어갑니다. 인장은 작업대에서 만듭니다.`)}</p>\n\n${panels(ownMade(m.seal)).join('')}`)
  parts.push(`## 떨어뜨리는 것\n\n<p>${later}</p>`, `## 알아 둘 것\n\n${bullets(m.tips)}`)
  return `${front(m.name, 'mob', `몹 › ${m.group}`, m.words)}${crumb('mobs', '몹 도감', m.group)}\n\n# <span class="own">${m.name}</span>\n\n${infoBox(`<img src="${base}dex/mobs/${id}.png" alt="${esc(m.name)}">`, rows)}\n\n<p>${text(m.intro)}</p>\n\n${parts.join('\n\n')}\n\n${ownSrc('편들 서버에만 있는 몹입니다.', m.guide)}\n`
}

// ---- write everything ----

for (const page of Object.values(pages)) writeFileSync(join(out, 'items', `${page.id}.md`), itemPage(page))
for (const id of mobIds) writeFileSync(join(out, 'mobs', `${id}.md`), mobPage(id))
for (const id of ownIds) {
  if (pages[id]) problems.push(`our ${id} has the name of a vanilla page`)
  writeFileSync(join(out, 'items', `${id}.md`), ownItemPage(id))
}
for (const id of ownMobIds) writeFileSync(join(out, 'mobs', `${id}.md`), ownMobPage(id))
for (const page of [...Object.keys(AFTER), ...Object.keys(SECRET)]) if (!pages[page]) problems.push(`no vanilla page ${page} to stand after`)
for (const id of Object.keys(ITEMS)) if (!pages[id]) problems.push(`text for unknown page ${id}`)
for (const id of Object.keys(facts.mobs)) if (!MOBS[id] && !['armor_stand', 'mannequin', 'giant', 'illusioner'].includes(id)) problems.push(`no text for mob ${id}`)

// rows of the lists: o marks ours; x stands for one that is not told yet, without its name
const ownRow = (id) => ({ u: `items/${id}`, n: ownName(id), i: spots[`pyundlekit:${id}`], s: `${OWN_ITEMS[id].stack ?? 64}개`, w: ownWays(id), k: (OWN_ITEMS[id].words ?? []).join(' '), o: 1 })
const secretRow = () => ({ u: guideUrl('/play/bosses#보상').slice(base.length), n: '???', s: LATER, w: '보스 보상', o: 1, x: 1 })
const itemList = CATEGORIES.map((c) => [c, Object.values(pages).filter((p) => cats[p.id] === c).flatMap((p) => {
  const stack = p.id === 'water_bottle' ? 1 : spread(p, (id) => facts.items[id]?.stack ?? 64)
  const row = { u: `items/${p.id}`, n: p.name, i: spots[p.icon], s: `${stack}개`, ...(p.id === 'water_bottle' ? { v: `${thirst.stack}개` } : {}), w: waysOf(p).join(', ') || '생존에서 얻을 수 없음', k: wide(p) ? p.members.map(nameOf).join(' ') : '' }
  return [row, ...(AFTER[p.id] ?? []).map(ownRow), ...Array.from({ length: SECRET[p.id] ?? 0 }, secretRow)]
})])
const ownMobRow = (id) => ({ u: `mobs/${id}`, n: OWN_MOBS[id].name, i: mobSpots[id], ...(OWN_MOBS[id].health ? { h: OWN_MOBS[id].health } : {}), o: 1 })
const mobRow = (id) => {
  const drops = uniq(dropsOf[id].flatMap((r) => (r.page ? [r.page] : r.items.map((i) => pageOf[i]))))
  return {
    u: `mobs/${id}`, n: mobName(id), i: mobSpots[id], h: MOBS[id].health ?? num(facts.mobs[id].health), ...(MOBS[id].stronger ? { v: MOBS[id].stronger } : {}),
    d: [...drops.map((p) => [...(spots[pages[p].icon] ?? [0, 0]), pages[p].name.replace(/ \(.*\)$/, '')]), ...(MOBS[id].ownDrops ?? []).map(([i]) => [...spots[`pyundlekit:${i}`], ownName(i), 1])],
  }
}
const mobList = MOB_GROUPS.map((g) => [g, [
  ...mobIds.filter((id) => MOBS[id].group === g).sort((a, b) => mobName(a).localeCompare(mobName(b), 'ko')).flatMap((id) => [mobRow(id), ...ownMobIds.filter((o) => OWN_MOBS[o].after === id).map(ownMobRow)]),
  ...ownMobIds.filter((o) => OWN_MOBS[o].group === g && !OWN_MOBS[o].after).map(ownMobRow),
]])
for (const id of ownMobIds) if (OWN_MOBS[id].after && MOBS[OWN_MOBS[id].after]?.group !== OWN_MOBS[id].group) problems.push(`${id} is not in the group of ${OWN_MOBS[id].after}`)
writeFileSync(join(dataDir, 'dex-items.json'), JSON.stringify(itemList))
writeFileSync(join(dataDir, 'dex-mobs.json'), JSON.stringify(mobList))
writeFileSync(join(dataDir, 'dex-icons.json'), JSON.stringify(Object.fromEntries([...itemList.flatMap(([g, l]) => l.filter((x) => !x.x).map((x) => [`${base}dex/${x.u}.html`, ['it', ...x.i, `아이템 › ${g}`]])), ...mobList.flatMap(([g, l]) => l.map((x) => [`${base}dex/${x.u}.html`, ['mb', ...x.i, `몹 › ${g}`]]))])))
const OURS = '이름이 <span class="own">주황색</span>인 것은 편들 서버에만 있습니다.'
const listPage = (name, kind, component, intro) => `---\ntitle: ${name}\npageClass: dex dex-${kind}\naside: false\nprev: false\nnext: false\ndex: list\ncategory: 도감\nwords: []\n---\n\n<script setup>\nimport DexList from '../.vitepress/theme/${component}.vue'\nimport data from '../.vitepress/data/dex-${kind}s.json'\n</script>\n\n# ${name}\n\n${intro}\n\n<DexList kind="${kind}" :data="data" />\n`
writeFileSync(join(out, 'mobs.md'), listPage('몹 도감', 'mob', 'DexList', `몹을 성격별로 모았습니다. 체력 2가 하트 한 칸입니다. ${OURS}`))
writeFileSync(join(out, 'items.md'), listPage('아이템 도감', 'item', 'DexList', `아이템과 블록을 종류별로 모았습니다. 색이나 나무 종류만 다른 것은 한 페이지에 있습니다. ${OURS}`))

// stack counts the recipe panels of the other pages have not made yet
{
  const { drawCount } = await import('./dex/count.mjs')
  const font = decodePng(game.read('assets/minecraft/textures/font/ascii.png'))
  mkdirSync(join(docs, 'public/mc/count'), { recursive: true })
  for (const n of counts) if (n > 1) writeFileSync(join(docs, `public/mc/count/${n}.png`), encodePng(drawCount(font, n)))
}

const missing = uniq(problems)
if (missing.length) console.warn(`[dex] ${missing.length} problems:\n  ${missing.slice(0, 400).join('\n  ')}`)
console.log(`[dex] ${Object.keys(pages).length} + ${ownIds.length} item pages, ${mobIds.length} + ${ownMobIds.length} mob pages, ${readdirSync(join(publicDir, 'mobs')).length} mob pictures`)
if (missing.length && process.env.DEX_STRICT) process.exit(1)

// Makes what the <Recipe> component needs (#58):
//   docs/.vitepress/data/recipes.json  - the server's recipes (committed; our own data). Refreshed from the
//                                        plugin's export (plugins/PyundleKit/recipes.json) when one is found.
//   docs/.vitepress/data/mc-names.json - item names (Korean names of vanilla items come from the game files)
//   docs/public/mc/<ns>/<id>.png       - item icons; block items drawn as a three-face cube
// The two generated ones are not committed (the repo is public): vanilla art and names are read from the
// official client jar and launcher assets at build time, like copy-icons.mjs does.
import { copyFileSync, existsSync, mkdirSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { VERSION, decodePng, downloadJar, encodePng, findJar, koLang, potion, readZip } from './mc-jar.mjs'

const here = dirname(fileURLToPath(import.meta.url))
const dataDir = resolve(here, '../docs/.vitepress/data')
const recipesFile = join(dataDir, 'recipes.json')
const namesFile = join(dataDir, 'mc-names.json')
const iconDir = resolve(here, '../docs/public/mc')
const ownAssets = resolve(here, '../../client-mod/src/main/resources/assets/pyundlekit')
const serverExport = process.env.WIKI_RECIPES || resolve(here, '../../.local/testserver/plugins/PyundleKit/recipes.json')

// The fuel slot of furnace grids shows coal; the grids show these too.
const EXTRA = ['minecraft:coal']
const POTION_TINT = { 'minecraft:water_bottle': 0x385dc6, 'minecraft:potion': 0xf82423, 'pyundlekit:boiled_water': 0x9fe4ff }

function refreshRecipes() {
  mkdirSync(dataDir, { recursive: true })
  if (existsSync(serverExport) && (!existsSync(recipesFile) || statSync(serverExport).mtimeMs > statSync(recipesFile).mtimeMs)) {
    copyFileSync(serverExport, recipesFile)
    console.log(`[recipes] updated from ${serverExport}`)
  }
  return JSON.parse(readFileSync(recipesFile, 'utf8'))
}

function refsOf(data) {
  const refs = new Set(EXTRA)
  const walk = (v) => {
    if (typeof v === 'string' && /^[a-z_]+:[a-z0-9_/.]+$/.test(v)) refs.add(v)
    else if (Array.isArray(v)) v.forEach(walk)
    else if (v && typeof v === 'object') Object.values(v).forEach(walk)
  }
  for (const r of Object.values(data.recipes)) {
    walk(r.key)
    walk(r.ingredients)
    walk(r.input)
    walk(r.template)
    walk(r.base)
    walk(r.addition)
    walk(r.result?.item)
  }
  return refs
}

// ---- models ----

function split(ref, fallbackNs = 'minecraft') {
  const i = ref.indexOf(':')
  return i < 0 ? [fallbackNs, ref] : [ref.slice(0, i), ref.slice(i + 1)]
}

function assets(jarRead) {
  return (ns, path) => {
    if (ns === 'pyundlekit') {
      const file = join(ownAssets, path)
      return existsSync(file) ? readFileSync(file) : null
    }
    return jarRead ? jarRead(`assets/${ns}/${path}`) : null
  }
}

// The model an item definition shows by default (no special context).
function pickModel(node) {
  if (!node) return null
  const type = (node.type || '').replace('minecraft:', '')
  if (type === 'model') return node.model
  if (type === 'condition') return pickModel(node.on_false)
  if (type === 'select') return pickModel(node.fallback ?? node.cases?.[0]?.model)
  if (type === 'range_dispatch') return pickModel(node.fallback ?? node.entries?.[0]?.model)
  if (type === 'composite') return pickModel(node.models?.[0])
  if (type === 'special') return node.base
  return null
}

function loadModel(read, ref) {
  const textures = {}
  let generated = false
  let chain = []
  let current = ref
  for (let depth = 0; current && depth < 12; depth++) {
    const [ns, path] = split(current)
    chain.push(`${ns}:${path}`)
    if (path === 'builtin/generated' || path === 'item/generated') generated = true
    const raw = read(ns, `models/${path}.json`)
    if (!raw) break
    const model = JSON.parse(raw.toString())
    for (const [k, v] of Object.entries(model.textures ?? {})) if (!(k in textures)) textures[k] = v
    current = model.parent
  }
  const resolveTex = (key) => {
    let v = textures[key]
    for (let i = 0; i < 8 && typeof v === 'string' && v.startsWith('#'); i++) v = textures[v.slice(1)]
    return typeof v === 'string' ? v : null
  }
  return { generated, chain, tex: resolveTex, keys: Object.keys(textures) }
}

function texture(read, ref) {
  if (!ref) return null
  const [ns, path] = split(ref)
  const raw = read(ns, `textures/${path}.png`)
  if (!raw) return null
  const img = decodePng(raw)
  // animated textures: the first frame
  if (img.height > img.width) {
    return { width: img.width, height: img.width, pixels: img.pixels.subarray(0, img.width * img.width * 4) }
  }
  return img
}

function over(base, top) {
  const out = Buffer.from(base.pixels)
  for (let i = 0; i < out.length; i += 4) {
    const a = top.pixels[i + 3] / 255
    const b = out[i + 3] / 255
    const o = a + b * (1 - a)
    for (let k = 0; k < 3; k++) out[i + k] = o ? Math.round((top.pixels[i + k] * a + out[i + k] * b * (1 - a)) / o) : 0
    out[i + 3] = Math.round(o * 255)
  }
  return { width: base.width, height: base.height, pixels: out }
}

// A block item as in the inventory: top, left (south) and right (east) faces of a cube, 32x32.
function cube(top, left, right) {
  const S = 32
  const pixels = Buffer.alloc(S * S * 4)
  const sample = (img, u, v, shade, o) => {
    const x = Math.min(img.width - 1, Math.max(0, Math.floor(u * img.width)))
    const y = Math.min(img.height - 1, Math.max(0, Math.floor(v * img.height)))
    const i = (y * img.width + x) * 4
    if (img.pixels[i + 3] === 0) return false
    pixels[o] = Math.round(img.pixels[i] * shade)
    pixels[o + 1] = Math.round(img.pixels[i + 1] * shade)
    pixels[o + 2] = Math.round(img.pixels[i + 2] * shade)
    pixels[o + 3] = img.pixels[i + 3]
    return true
  }
  for (let py = 0; py < S; py++) {
    for (let px = 0; px < S; px++) {
      const sx = (px + 0.5 - S / 2) / (S / 2) // -1..1
      const sy = (py + 0.5) / (S / 4) // 0..4
      const o = (py * S + px) * 4
      // top face (y = 1): x - z = sx, x + z = sy
      let x = (sx + sy) / 2
      let z = (sy - sx) / 2
      if (x >= 0 && x <= 1 && z >= 0 && z <= 1 && sample(top, x, z, 1, o)) continue
      if (sx < 0) {
        // left face (z = 1)
        x = sx + 1
        const y = 1 - (sy - (x + 1)) / 2
        if (y >= 0 && y <= 1) sample(left, x, 1 - y, 0.8, o)
      } else {
        // right face (x = 1)
        z = 1 - sx
        const y = 1 - (sy - (1 + z)) / 2
        if (y >= 0 && y <= 1) sample(right, 1 - z, 1 - y, 0.62, o)
      }
    }
  }
  return { width: S, height: S, pixels }
}

function icon(read, ref) {
  if (POTION_TINT[ref] !== undefined) {
    const overlay = texture(read, 'minecraft:item/potion_overlay')
    const bottle = texture(read, 'minecraft:item/potion')
    return overlay && bottle ? potion(overlay, bottle, POTION_TINT[ref]) : null
  }
  const [ns, id] = split(ref)
  const defRaw = read(ns, `items/${id}.json`)
  const modelRef = defRaw ? pickModel(JSON.parse(defRaw.toString()).model) : `${ns}:item/${id}`
  if (!modelRef) return null
  const m = loadModel(read, modelRef)
  if (m.generated || m.tex('layer0')) {
    let img = null
    for (let i = 0; i < 5; i++) {
      const layer = texture(read, m.tex(`layer${i}`))
      if (!layer) break
      img = img ? over(img, layer) : layer
    }
    return img
  }
  const pick = (...keys) => {
    for (const k of keys) {
      const t = texture(read, m.tex(k))
      if (t) return t
    }
    return null
  }
  const top = pick('top', 'end', 'up', 'all', 'texture', 'particle')
  const side = pick('side', 'north', 'south', 'all', 'texture', 'particle')
  const front = pick('front', 'side', 'east', 'all', 'texture', 'particle')
  if (top && side && front) return cube(top, side, front)
  return pick('particle')
}

// ---- names ----

function nameOf(ref, data, lang) {
  if (data.items?.[ref]?.name) return data.items[ref].name
  if (ref === 'minecraft:water_bottle') return lang['item.minecraft.potion.effect.water'] ?? '물병'
  const [, id] = split(ref)
  return lang[`item.minecraft.${id}`] ?? lang[`block.minecraft.${id}`] ?? id
}

async function main() {
  const data = refreshRecipes()
  const refs = refsOf(data)
  let jar = findJar()
  if (!jar) {
    try {
      jar = await downloadJar()
    } catch (error) {
      console.warn(`[recipes] no ${VERSION} client jar (${error.message}); vanilla icons and names are left out.`)
    }
  }
  const read = assets(jar ? readZip(readFileSync(jar)) : null)
  const lang = jar ? koLang() : {}

  const names = {}
  for (const ref of refs) names[ref] = nameOf(ref, data, lang)
  writeFileSync(namesFile, JSON.stringify(names, null, 2) + '\n')

  rmSync(iconDir, { recursive: true, force: true })
  let count = 0
  const missing = []
  for (const ref of refs) {
    // ours with a vanilla look (boss materials) use that vanilla item's icon
    const look = data.items?.[ref]?.model
    const from = look && POTION_TINT[ref] === undefined ? look : ref
    let img = null
    try {
      img = icon(read, from)
    } catch (error) {
      console.warn(`[recipes] ${ref}: ${error.message}`)
    }
    if (!img) {
      missing.push(ref)
      continue
    }
    const [ns, id] = split(ref)
    mkdirSync(join(iconDir, ns), { recursive: true })
    writeFileSync(join(iconDir, ns, `${id}.png`), encodePng(img))
    count++
  }
  if (missing.length) console.warn(`[recipes] no icon for: ${missing.join(', ')}`)
  console.log(`[recipes] ${Object.keys(data.recipes).length} recipes, ${count} icons, ${Object.keys(names).length} names`)
}

await main()

// Makes what the <Recipe> component needs (#58):
//   docs/.vitepress/data/recipes.json  - the server's recipes (committed; our own data). Refreshed from the
//                                        plugin's export (plugins/PyundleKit/recipes.json) when one is found.
//   docs/.vitepress/data/mc-names.json - item names (Korean names of vanilla items come from the game files)
//   docs/public/mc/<ns>/<id>.png       - item icons; block items drawn from their model like in the inventory
//   docs/public/mc/count/<n>.png       - stack counts in the game's font
//   docs/public/mc/gui/flame.png       - the burning flame of the furnace screens
// The generated ones are not committed (the repo is public): vanilla art and names are read from the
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

// The model an item definition shows in the inventory.
function pickModel(node) {
  if (!node) return null
  const type = (node.type || '').replace('minecraft:', '')
  if (type === 'model') return node.model
  if (type === 'condition') return pickModel(node.on_false)
  if (type === 'select') {
    // spears have their own flat picture for the inventory
    const gui = (node.property || '').endsWith('display_context') && node.cases?.find((k) => [k.when].flat().includes('gui'))
    return pickModel(gui ? gui.model : (node.fallback ?? node.cases?.[0]?.model))
  }
  if (type === 'range_dispatch') return pickModel(node.fallback ?? node.entries?.[0]?.model)
  if (type === 'composite') return pickModel(node.models?.[0])
  if (type === 'special') return node.base
  return null
}

function loadModel(read, ref) {
  const textures = {}
  let generated = false
  let elements = null
  let gui = null
  let current = ref
  for (let depth = 0; current && depth < 12; depth++) {
    const [ns, path] = split(current)
    if (path === 'builtin/generated' || path === 'item/generated') generated = true
    const raw = read(ns, `models/${path}.json`)
    if (!raw) break
    const model = JSON.parse(raw.toString())
    for (const [k, v] of Object.entries(model.textures ?? {})) if (!(k in textures)) textures[k] = v
    elements ??= model.elements ?? null
    gui ??= model.display?.gui ?? null
    current = model.parent
  }
  const resolveTex = (key) => {
    let v = textures[key]
    for (let i = 0; i < 8 && typeof v === 'string' && v.startsWith('#'); i++) v = textures[v.slice(1)]
    return typeof v === 'string' ? v : null
  }
  return { generated, elements, gui, tex: resolveTex }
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

// A block item as in the inventory at GUI scale 2 (32x32): the model's faces under its "gui" display transform.
// With the usual 30/225 degree view only the up, east (left) and north (right) faces can be seen.
const FACES = {
  // corner at uv (0,0), the ends of the u and v edges, default uv, brightness (measured in game screenshots)
  up: { at: ([x, y, z], [X, Y, Z]) => [[x, Y, z], [X, Y, z], [x, Y, Z]], uv: ([x, , z], [X, , Z]) => [x, z, X, Z], shade: 1 },
  east: { at: ([x, y, z], [X, Y, Z]) => [[X, Y, Z], [X, Y, z], [X, y, Z]], uv: ([, y, z], [, Y, Z]) => [16 - Z, 16 - Y, 16 - z, 16 - y], shade: 0.648 },
  north: { at: ([x, y, z], [X, Y, Z]) => [[X, Y, z], [x, Y, z], [X, y, z]], uv: ([x, y], [X, Y]) => [16 - X, 16 - Y, 16 - x, 16 - y], shade: 0.4 },
}

function drawModel(read, model) {
  const S = 32
  const pixels = Buffer.alloc(S * S * 4)
  const depth = new Float64Array(S * S).fill(-Infinity)
  const { rotation = [0, 0, 0], translation = [0, 0, 0], scale = [1, 1, 1] } = model.gui ?? {}
  const [rx, ry, rz] = rotation.map((d) => (d * Math.PI) / 180)
  const project = (point) => {
    let [x, y, z] = point.map((v, k) => (v / 16 - 0.5) * scale[k])
    ;[x, y] = [x * Math.cos(rz) - y * Math.sin(rz), x * Math.sin(rz) + y * Math.cos(rz)]
    ;[x, z] = [x * Math.cos(ry) + z * Math.sin(ry), z * Math.cos(ry) - x * Math.sin(ry)]
    ;[y, z] = [y * Math.cos(rx) - z * Math.sin(rx), y * Math.sin(rx) + z * Math.cos(rx)]
    return [(x + translation[0] / 16 + 0.5) * S, (0.5 - y - translation[1] / 16) * S, z]
  }
  for (const element of model.elements) {
    for (const [side, { at, uv, shade }] of Object.entries(FACES)) {
      const face = element.faces?.[side]
      const image = face && texture(read, model.tex(face.texture.slice(1)))
      if (!image) continue
      if (element.rotation) console.warn(`[recipes] a turned model part is drawn straight (${face.texture})`)
      // the texture turned clockwise on its face
      const turn = { 90: (s, t) => [t, 1 - s], 180: (s, t) => [1 - s, 1 - t], 270: (s, t) => [1 - t, s] }[face.rotation] ?? ((s, t) => [s, t])
      const [o, u, v] = at(element.from, element.to).map(project)
      const [ux, uy, vx, vy] = [u[0] - o[0], u[1] - o[1], v[0] - o[0], v[1] - o[1]]
      const area = ux * vy - uy * vx
      if (Math.abs(area) < 1e-9) continue
      const [u0, v0, u1, v1] = face.uv ?? uv(element.from, element.to)
      for (let py = 0; py < S; py++) {
        for (let px = 0; px < S; px++) {
          const dx = px + 0.5 - o[0]
          const dy = py + 0.5 - o[1]
          const s = (dx * vy - dy * vx) / area
          const t = (dy * ux - dx * uy) / area
          if (s < 0 || s >= 1 || t < 0 || t >= 1) continue
          const z = o[2] + s * (u[2] - o[2]) + t * (v[2] - o[2])
          if (z <= depth[py * S + px]) continue
          const [a, b] = turn(s, t)
          const tx = Math.min(image.width - 1, Math.max(0, Math.floor(((u0 + a * (u1 - u0)) / 16) * image.width)))
          const ty = Math.min(image.height - 1, Math.max(0, Math.floor(((v0 + b * (v1 - v0)) / 16) * image.height)))
          const from = (ty * image.width + tx) * 4
          if (image.pixels[from + 3] === 0) continue
          depth[py * S + px] = z
          const to = (py * S + px) * 4
          for (let k = 0; k < 3; k++) pixels[to + k] = Math.round(image.pixels[from + k] * shade)
          pixels[to + 3] = image.pixels[from + 3]
        }
      }
    }
  }
  return { width: S, height: S, pixels }
}

// A stack count as the game draws it: white digits of the default font (6 pixels apart) with a dark shadow.
function count(font, n) {
  const text = String(n)
  const width = text.length * 6
  const height = 8
  const pixels = Buffer.alloc(width * height * 4)
  for (const [offset, color] of [[1, 0x3f], [0, 0xff]]) {
    ;[...text].forEach((digit, i) => {
      for (let y = 0; y < 7; y++) {
        for (let x = 0; x < 5; x++) {
          if (!font.pixels[((24 + y) * font.width + Number(digit) * 8 + x) * 4 + 3]) continue
          pixels.fill(color, ((y + offset) * width + i * 6 + x + offset) * 4, ((y + offset) * width + i * 6 + x + offset) * 4 + 3)
          pixels[((y + offset) * width + i * 6 + x + offset) * 4 + 3] = 255
        }
      }
    })
  }
  return { width, height, pixels }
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
  return m.elements ? drawModel(read, m) : texture(read, m.tex('particle'))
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
  let icons = 0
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
    icons++
  }
  const font = texture(read, 'minecraft:font/ascii')
  if (font) {
    mkdirSync(join(iconDir, 'count'), { recursive: true })
    for (const n of new Set(Object.values(data.recipes).map((r) => r.result.count))) {
      if (n > 1) writeFileSync(join(iconDir, 'count', `${n}.png`), encodePng(count(font, n)))
    }
  }
  const flame = texture(read, 'minecraft:gui/sprites/container/furnace/lit_progress')
  if (flame) {
    mkdirSync(join(iconDir, 'gui'), { recursive: true })
    writeFileSync(join(iconDir, 'gui', 'flame.png'), encodePng(flame))
  }
  if (missing.length) console.warn(`[recipes] no icon for: ${missing.join(', ')}`)
  console.log(`[recipes] ${Object.keys(data.recipes).length} recipes, ${icons} icons, ${Object.keys(names).length} names`)
}

await main()

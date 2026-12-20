// Copies the Minecraft item textures the wiki uses as icons into docs/public/icons.
// The textures are not committed (the repo is public); they are read from the official
// 26.3 client jar at build time, like deploy/admin/mc-extract-icons does for the admin page.
//
// Jar lookup order:
//   1. WIKI_MC_JAR
//   2. the official launcher's versions/26.3/26.3.jar (%APPDATA%\.minecraft, ~/.minecraft, macOS)
//   3. the Fabric Loom cache of the client mod (~/.gradle/caches/fabric-loom/...)
//   4. download from Mojang (sha1 checked) into the repo's .local/mc-jars
// Without a jar the wiki builds without icons, like copy-shots.mjs does without screenshots.
import { createHash } from 'node:crypto'
import { existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { homedir } from 'node:os'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { deflateSync, inflateRawSync, inflateSync } from 'node:zlib'

const VERSION = '26.3'
const here = dirname(fileURLToPath(import.meta.url))
const target = resolve(here, '../docs/public/icons')
const cacheDir = resolve(here, '../../.local/mc-jars')

// Icon name -> texture inside assets/minecraft/textures/.
const COPY = {
  amethyst_shard: 'item/amethyst_shard.png',
  apple: 'item/apple.png',
  barrier: 'item/barrier.png',
  bell: 'item/bell.png',
  book: 'item/book.png',
  bread: 'item/bread.png',
  bundle: 'item/bundle.png',
  clock: 'item/clock_00.png',
  comparator: 'item/comparator.png',
  compass: 'item/compass_00.png',
  cooked_beef: 'item/cooked_beef.png',
  emerald: 'item/emerald.png',
  experience_bottle: 'item/experience_bottle.png',
  filled_map: 'item/filled_map.png',
  glistering_melon_slice: 'item/glistering_melon_slice.png',
  glowstone_dust: 'item/glowstone_dust.png',
  gold_ingot: 'item/gold_ingot.png',
  iron_sword: 'item/iron_sword.png',
  knowledge_book: 'item/knowledge_book.png',
  lever: 'block/lever.png',
  map: 'item/map.png',
  melon_slice: 'item/melon_slice.png',
  milk_bucket: 'item/milk_bucket.png',
  mushroom_stew: 'item/mushroom_stew.png',
  name_tag: 'item/name_tag.png',
  nether_star: 'item/nether_star.png',
  note_block: 'block/note_block.png',
  oak_door: 'item/oak_door.png',
  rotten_flesh: 'item/rotten_flesh.png',
  spyglass: 'item/spyglass.png',
  sweet_berries: 'item/sweet_berries.png',
  writable_book: 'item/writable_book.png',
}

// Icon name -> our own texture in the client mod (committed, so copied even without a jar).
const OWN = {
  adamantite_ingot: 'item/adamantite_ingot.png',
}
const ownDir = resolve(here, '../../client-mod/src/main/resources/assets/pyundlekit/textures')

// Potions are drawn in game as a tinted liquid layer under the bottle.
const POTIONS = {
  water_bottle: 0x385dc6, // water bottle and potions without effects
  boiled_water: 0x9fe4ff, // the server's boiled water (ThirstService.boiledWater)
  potion: 0xf82423, // a drinkable potion with an effect (healing color)
}

function findJar() {
  const candidates = [
    process.env.WIKI_MC_JAR,
    process.env.APPDATA && join(process.env.APPDATA, '.minecraft', 'versions', VERSION, `${VERSION}.jar`),
    join(homedir(), '.minecraft', 'versions', VERSION, `${VERSION}.jar`),
    join(homedir(), 'Library', 'Application Support', 'minecraft', 'versions', VERSION, `${VERSION}.jar`),
    join(homedir(), '.gradle', 'caches', 'fabric-loom', VERSION, 'minecraft-client.jar'),
    join(cacheDir, `client-${VERSION}.jar`),
  ]
  return candidates.find((path) => path && existsSync(path))
}

async function fetchChecked(url, sha1) {
  const response = await fetch(url, { headers: { 'User-Agent': 'pyundle-wiki' } })
  if (!response.ok) throw new Error(`${url}: HTTP ${response.status}`)
  const data = Buffer.from(await response.arrayBuffer())
  if (sha1 && createHash('sha1').update(data).digest('hex') !== sha1) throw new Error(`${url}: sha1 mismatch`)
  return data
}

async function downloadJar() {
  const manifest = JSON.parse(await fetchChecked('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json'))
  const entry = manifest.versions.find((v) => v.id === VERSION)
  if (!entry) throw new Error(`version ${VERSION} not in the Mojang manifest`)
  const meta = JSON.parse(await fetchChecked(entry.url, entry.sha1))
  const client = meta.downloads.client
  const data = await fetchChecked(client.url, client.sha1)
  mkdirSync(cacheDir, { recursive: true })
  const path = join(cacheDir, `client-${VERSION}.jar`)
  writeFileSync(path, data)
  return path
}

// Minimal zip reader: central directory, stored or deflated entries.
function readZip(buffer) {
  let end = buffer.length - 22
  while (end >= 0 && buffer.readUInt32LE(end) !== 0x06054b50) end--
  if (end < 0) throw new Error('not a zip file')
  const count = buffer.readUInt16LE(end + 10)
  let at = buffer.readUInt32LE(end + 16)
  const entries = new Map()
  for (let i = 0; i < count; i++) {
    const method = buffer.readUInt16LE(at + 10)
    const size = buffer.readUInt32LE(at + 20)
    const nameLength = buffer.readUInt16LE(at + 28)
    const extraLength = buffer.readUInt16LE(at + 30)
    const commentLength = buffer.readUInt16LE(at + 32)
    const local = buffer.readUInt32LE(at + 42)
    const name = buffer.toString('utf8', at + 46, at + 46 + nameLength)
    entries.set(name, { method, size, local })
    at += 46 + nameLength + extraLength + commentLength
  }
  return (name) => {
    const entry = entries.get(name)
    if (!entry) return null
    const start = entry.local + 30 + buffer.readUInt16LE(entry.local + 26) + buffer.readUInt16LE(entry.local + 28)
    const raw = buffer.subarray(start, start + entry.size)
    return entry.method === 0 ? Buffer.from(raw) : inflateRawSync(raw)
  }
}

// Minimal PNG decoder (8-bit gray/RGB/RGBA/gray-alpha, palette at 1-8 bits) to RGBA.
function decodePng(data) {
  let at = 8
  let width, height, depth, type
  let palette = null
  let alpha = null
  const idat = []
  while (at < data.length) {
    const length = data.readUInt32BE(at)
    const kind = data.toString('ascii', at + 4, at + 8)
    const body = data.subarray(at + 8, at + 8 + length)
    if (kind === 'IHDR') {
      width = body.readUInt32BE(0)
      height = body.readUInt32BE(4)
      depth = body[8]
      type = body[9]
    } else if (kind === 'PLTE') palette = body
    else if (kind === 'tRNS') alpha = body
    else if (kind === 'IDAT') idat.push(body)
    at += 12 + length
  }
  const channels = { 0: 1, 2: 3, 3: 1, 4: 2, 6: 4 }[type]
  const bitsPerPixel = channels * depth
  const stride = Math.ceil((width * bitsPerPixel) / 8)
  const step = Math.max(1, bitsPerPixel / 8)
  const raw = inflateSync(Buffer.concat(idat))
  const rows = Buffer.alloc(stride * height)
  for (let y = 0; y < height; y++) {
    const filter = raw[y * (stride + 1)]
    for (let x = 0; x < stride; x++) {
      const value = raw[y * (stride + 1) + 1 + x]
      const a = x >= step ? rows[y * stride + x - step] : 0
      const b = y > 0 ? rows[(y - 1) * stride + x] : 0
      const c = x >= step && y > 0 ? rows[(y - 1) * stride + x - step] : 0
      let out = value
      if (filter === 1) out += a
      else if (filter === 2) out += b
      else if (filter === 3) out += (a + b) >> 1
      else if (filter === 4) {
        const p = a + b - c
        const pa = Math.abs(p - a)
        const pb = Math.abs(p - b)
        const pc = Math.abs(p - c)
        out += pa <= pb && pa <= pc ? a : pb <= pc ? b : c
      }
      rows[y * stride + x] = out & 0xff
    }
  }
  const pixels = Buffer.alloc(width * height * 4)
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const o = (y * width + x) * 4
      const r = y * stride
      if (type === 3) {
        const bit = x * depth
        const index = (rows[r + (bit >> 3)] >> (8 - depth - (bit & 7))) & ((1 << depth) - 1)
        pixels[o] = palette[index * 3]
        pixels[o + 1] = palette[index * 3 + 1]
        pixels[o + 2] = palette[index * 3 + 2]
        pixels[o + 3] = alpha && index < alpha.length ? alpha[index] : 255
      } else {
        const s = r + x * channels
        const gray = type === 0 || type === 4
        pixels[o] = rows[s]
        pixels[o + 1] = gray ? rows[s] : rows[s + 1]
        pixels[o + 2] = gray ? rows[s] : rows[s + 2]
        pixels[o + 3] = type === 6 ? rows[s + 3] : type === 4 ? rows[s + 1] : 255
      }
    }
  }
  return { width, height, pixels }
}

const crcTable = Array.from({ length: 256 }, (_, n) => {
  let c = n
  for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1
  return c >>> 0
})

function crc32(buffer) {
  let c = 0xffffffff
  for (const byte of buffer) c = crcTable[(c ^ byte) & 0xff] ^ (c >>> 8)
  return (c ^ 0xffffffff) >>> 0
}

function chunk(kind, body) {
  const head = Buffer.alloc(8)
  head.writeUInt32BE(body.length, 0)
  head.write(kind, 4, 'ascii')
  const crc = Buffer.alloc(4)
  crc.writeUInt32BE(crc32(Buffer.concat([head.subarray(4), body])), 0)
  return Buffer.concat([head, body, crc])
}

function encodePng({ width, height, pixels }) {
  const header = Buffer.alloc(13)
  header.writeUInt32BE(width, 0)
  header.writeUInt32BE(height, 4)
  header[8] = 8
  header[9] = 6
  const raw = Buffer.alloc((width * 4 + 1) * height)
  for (let y = 0; y < height; y++) {
    pixels.copy(raw, y * (width * 4 + 1) + 1, y * width * 4, (y + 1) * width * 4)
  }
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', header),
    chunk('IDAT', deflateSync(raw)),
    chunk('IEND', Buffer.alloc(0)),
  ])
}

// Draws the tinted liquid, then the bottle on top.
function potion(overlay, bottle, color) {
  const out = Buffer.alloc(bottle.pixels.length)
  const tint = [(color >> 16) & 0xff, (color >> 8) & 0xff, color & 0xff]
  for (let i = 0; i < out.length; i += 4) {
    const top = bottle.pixels[i + 3] / 255
    const under = overlay.pixels[i + 3] / 255
    const a = top + under * (1 - top)
    for (let k = 0; k < 3; k++) {
      const liquid = (overlay.pixels[i + k] * tint[k]) / 255
      out[i + k] = a ? Math.round((bottle.pixels[i + k] * top + liquid * under * (1 - top)) / a) : 0
    }
    out[i + 3] = Math.round(a * 255)
  }
  return { width: bottle.width, height: bottle.height, pixels: out }
}

// Player face: the 8x8 face plus the hat layer, doubled to 16x16.
function face(skin) {
  const pixels = Buffer.alloc(16 * 16 * 4)
  for (let y = 0; y < 16; y++) {
    for (let x = 0; x < 16; x++) {
      const read = (sx, sy) => ((sy + (y >> 1)) * skin.width + sx + (x >> 1)) * 4
      const base = read(8, 8)
      const hat = read(40, 8)
      const o = (y * 16 + x) * 4
      const ha = skin.pixels[hat + 3] / 255
      for (let k = 0; k < 3; k++) pixels[o + k] = Math.round(skin.pixels[hat + k] * ha + skin.pixels[base + k] * (1 - ha))
      pixels[o + 3] = 255
    }
  }
  return { width: 16, height: 16, pixels }
}

async function main() {
  rmSync(target, { recursive: true, force: true })
  mkdirSync(target, { recursive: true })
  for (const [name, path] of Object.entries(OWN)) {
    writeFileSync(join(target, `${name}.png`), readFileSync(join(ownDir, path)))
  }

  let jar = findJar()
  if (!jar) {
    try {
      jar = await downloadJar()
    } catch (error) {
      console.warn(`[icons] no ${VERSION} client jar found and download failed (${error.message}); building without icons.`)
      return
    }
  }
  const read = readZip(readFileSync(jar))
  const texture = (path) => read(`assets/minecraft/textures/${path}`)

  let count = 0
  const missing = []
  for (const [name, path] of Object.entries(COPY)) {
    const data = texture(path)
    if (!data) {
      missing.push(path)
      continue
    }
    writeFileSync(join(target, `${name}.png`), data)
    count++
  }

  const overlay = texture('item/potion_overlay.png')
  const bottle = texture('item/potion.png')
  if (overlay && bottle) {
    for (const [name, color] of Object.entries(POTIONS)) {
      writeFileSync(join(target, `${name}.png`), encodePng(potion(decodePng(overlay), decodePng(bottle), color)))
      count++
    }
  } else missing.push('item/potion.png')

  const skin = texture('entity/player/wide/steve.png')
  if (skin) {
    writeFileSync(join(target, 'player_head.png'), encodePng(face(decodePng(skin))))
    count++
  } else missing.push('entity/player/wide/steve.png')

  if (missing.length) console.warn(`[icons] missing in the jar: ${missing.join(', ')}`)
  console.log(`[icons] wrote ${count} icons from ${jar}`)
}

await main()

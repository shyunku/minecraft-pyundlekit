// Shared helpers for the wiki scripts that read the official Minecraft client jar (icons, recipe grids).
// Nothing read from the jar is committed: the repo is public, the files are made at build time.
import { createHash } from 'node:crypto'
import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { homedir } from 'node:os'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { deflateSync, inflateRawSync, inflateSync } from 'node:zlib'

export const VERSION = '26.3'
const here = dirname(fileURLToPath(import.meta.url))
const cacheDir = resolve(here, '../../.local/mc-jars')
export function findJar() {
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

export async function fetchChecked(url, sha1) {
  const response = await fetch(url, { headers: { 'User-Agent': 'pyundle-wiki' } })
  if (!response.ok) throw new Error(`${url}: HTTP ${response.status}`)
  const data = Buffer.from(await response.arrayBuffer())
  if (sha1 && createHash('sha1').update(data).digest('hex') !== sha1) throw new Error(`${url}: sha1 mismatch`)
  return data
}

export async function downloadJar() {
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
export function readZip(buffer) {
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
  const read = (name) => {
    const entry = entries.get(name)
    if (!entry) return null
    const start = entry.local + 30 + buffer.readUInt16LE(entry.local + 26) + buffer.readUInt16LE(entry.local + 28)
    const raw = buffer.subarray(start, start + entry.size)
    return entry.method === 0 ? Buffer.from(raw) : inflateRawSync(raw)
  }
  read.names = [...entries.keys()]
  return read
}

// Minimal PNG decoder (8-bit RGB/RGBA/gray-alpha, gray and palette at 1-8 bits) to RGBA. tRNS holds the palette's
// alpha, or for gray and RGB the one colour that is transparent (iron ingot and gunpowder are gray pictures).
export function decodePng(data) {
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
      } else if (type === 0) {
        const bit = x * depth
        const max = (1 << depth) - 1
        const value = (rows[r + (bit >> 3)] >> (8 - depth - (bit & 7))) & max
        pixels[o] = pixels[o + 1] = pixels[o + 2] = Math.round((value * 255) / max)
        pixels[o + 3] = alpha && alpha.readUInt16BE(0) === value ? 0 : 255
      } else {
        const s = r + x * channels
        const gray = type === 4
        pixels[o] = rows[s]
        pixels[o + 1] = gray ? rows[s] : rows[s + 1]
        pixels[o + 2] = gray ? rows[s] : rows[s + 2]
        const clear =
          type === 2 && alpha && [0, 1, 2].every((k) => alpha.readUInt16BE(k * 2) === rows[s + k])
        pixels[o + 3] = type === 6 ? rows[s + 3] : gray ? rows[s + 1] : clear ? 0 : 255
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

export function encodePng({ width, height, pixels }) {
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
export function potion(overlay, bottle, color) {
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

// The Korean names (minecraft/lang/ko_kr.json) live in the launcher's asset objects, not in the jar.
export function koLang() {
  const launchers = [
    process.env.APPDATA && join(process.env.APPDATA, '.minecraft'),
    join(homedir(), '.minecraft'),
    join(homedir(), 'Library', 'Application Support', 'minecraft'),
  ].filter(Boolean)
  const indexes = []
  for (const root of launchers) {
    const version = join(root, 'versions', VERSION, `${VERSION}.json`)
    if (!existsSync(version)) continue
    const id = JSON.parse(readFileSync(version, 'utf8')).assetIndex?.id
    if (id) indexes.push([join(root, 'assets'), join(root, 'assets', 'indexes', `${id}.json`)])
  }
  const loom = join(homedir(), '.gradle', 'caches', 'fabric-loom', 'assets')
  if (existsSync(join(loom, 'indexes'))) {
    for (const name of readdirSync(join(loom, 'indexes'))) {
      if (name.startsWith(`${VERSION}-`)) indexes.push([loom, join(loom, 'indexes', name)])
    }
  }
  for (const [root, index] of indexes) {
    if (!existsSync(index)) continue
    const hash = JSON.parse(readFileSync(index, 'utf8')).objects['minecraft/lang/ko_kr.json']?.hash
    const file = hash && join(root, 'objects', hash.slice(0, 2), hash)
    if (file && existsSync(file)) return JSON.parse(readFileSync(file, 'utf8'))
  }
  return {}
}

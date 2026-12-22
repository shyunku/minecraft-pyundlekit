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
import { mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { VERSION, decodePng, downloadJar, encodePng, findJar, potion, readZip } from './mc-jar.mjs'

const here = dirname(fileURLToPath(import.meta.url))
const target = resolve(here, '../docs/public/icons')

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
  diamond: 'item/diamond.png',
  emerald: 'item/emerald.png',
  experience_bottle: 'item/experience_bottle.png',
  filled_map: 'item/filled_map.png',
  glistering_melon_slice: 'item/glistering_melon_slice.png',
  glowstone_dust: 'item/glowstone_dust.png',
  gold_ingot: 'item/gold_ingot.png',
  iron_golem_spawn_egg: 'item/iron_golem_spawn_egg.png',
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
  totem_of_undying: 'item/totem_of_undying.png',
  writable_book: 'item/writable_book.png',
}

// Icon name -> our own texture in the client mod (committed, so copied even without a jar).
const OWN = {
  adamantite_ingot: 'item/adamantite_ingot.png',
  beef_stew: 'item/beef_stew.png',
  cactus_juice: 'item/cactus_juice.png',
  chicken_soup: 'item/chicken_soup.png',
  dragon_scale: 'item/dragon_scale.png',
  field_ration: 'item/field_ration.png',
  fish_soup: 'item/fish_soup.png',
  fruit_juice: 'item/fruit_juice.png',
  gravekeeper_seal: 'item/gravekeeper_seal.png',
  honey_glazed_pork: 'item/honey_glazed_pork.png',
  hot_chocolate: 'item/hot_chocolate.png',
  iced_water: 'item/iced_water.png',
  jerky: 'item/jerky.png',
  meteor_core: 'block/meteor_core.png',
  mushroom_cream_soup: 'item/mushroom_cream_soup.png',
  nether_mushroom_hotpot: 'item/nether_mushroom_hotpot.png',
  omelette: 'item/omelette.png',
  pistol: 'item/pistol.png',
  pumpkin_soup: 'item/pumpkin_soup.png',
  sandwich: 'item/sandwich.png',
  vegetable_stew: 'item/vegetable_stew.png',
}
const ownDir = resolve(here, '../../client-mod/src/main/resources/assets/pyundlekit/textures')

// Potions are drawn in game as a tinted liquid layer under the bottle.
const POTIONS = {
  water_bottle: 0x385dc6, // water bottle and potions without effects
  boiled_water: 0x9fe4ff, // the server's boiled water (ThirstService.boiledWater)
  potion: 0xf82423, // a drinkable potion with an effect (healing color)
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

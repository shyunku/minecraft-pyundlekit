// Which items share a page (colours, woods, materials, copper stages) and where every page stands in the item list.

const COLORS = ['white', 'light_gray', 'gray', 'black', 'brown', 'red', 'orange', 'yellow', 'lime', 'green', 'cyan', 'light_blue', 'blue', 'purple', 'magenta', 'pink']
const WOODS = ['oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak', 'mangrove', 'cherry', 'pale_oak', 'poplar', 'bamboo', 'crimson', 'warped']
const STAGES = ['', 'exposed_', 'weathered_', 'oxidized_', 'waxed_', 'waxed_exposed_', 'waxed_weathered_', 'waxed_oxidized_']

const colored = (id, more = []) => [...more, ...COLORS.map((c) => `${c}_${id}`)]
const wooden = (id, more = []) => [...WOODS.map((w) => `${w}_${id}`), ...more]
const copper = (id, first = id) => STAGES.map((s, i) => (i === 0 ? first : i === 4 ? `waxed_${first}` : s + id))
const ore = (id) => [`${id}_ore`, `deepslate_${id}_ore`]
const CORALS = ['tube', 'brain', 'bubble', 'fire', 'horn']

// page id -> [name, members] (members that do not exist in the game are dropped; a function picks them by id)
export const GROUPS = {
  wool: ['양털 (16색)', colored('wool')],
  carpet: ['양탄자 (16색)', colored('carpet')],
  bed: ['침대 (16색)', colored('bed')],
  cushion: ['방석 (16색)', colored('cushion')],
  banner: ['현수막 (16색)', colored('banner')],
  concrete: ['콘크리트 (16색)', colored('concrete')],
  concrete_powder: ['콘크리트 가루 (16색)', colored('concrete_powder')],
  terracotta: ['테라코타 (17종)', colored('terracotta', ['terracotta'])],
  glazed_terracotta: ['유광 테라코타 (16색)', colored('glazed_terracotta')],
  stained_glass: ['색유리 (16색)', colored('stained_glass')],
  stained_glass_pane: ['색유리 판 (16색)', colored('stained_glass_pane')],
  candle: ['양초 (17종)', colored('candle', ['candle'])],
  shulker_box: ['셜커 상자 (17종)', colored('shulker_box', ['shulker_box'])],
  bundle: ['꾸러미 (17종)', colored('bundle', ['bundle'])],
  dye: ['염료 (16색)', colored('dye')],
  harness: ['하네스 (16색)', colored('harness')],

  planks: ['판자 (나무 종류별)', wooden('planks')],
  log: ['원목 (나무 종류별)', (id) => /_(log|stem)$/.test(id) && !/mushroom/.test(id)],
  wood: ['나무 (나무 종류별)', (id) => /_(wood|hyphae)$/.test(id)],
  bamboo_block: ['대나무 블록', ['bamboo_block', 'stripped_bamboo_block']],
  leaves: ['잎 (나무 종류별)', (id) => /_leaves$/.test(id)],
  sapling: ['묘목 (나무 종류별)', wooden('sapling', ['mangrove_propagule'])],
  shelf: ['선반 (나무 종류별)', wooden('shelf')],
  sign: ['표지판 (나무 종류별)', wooden('sign')],
  hanging_sign: ['매다는 표지판 (나무 종류별)', wooden('hanging_sign')],
  boat: ['보트 (나무 종류별)', wooden('boat', ['bamboo_raft'])],
  chest_boat: ['상자가 실린 보트 (나무 종류별)', wooden('chest_boat', ['bamboo_chest_raft'])],
  fence: ['울타리 (재질별)', wooden('fence', ['nether_brick_fence'])],
  fence_gate: ['울타리 문 (나무 종류별)', wooden('fence_gate')],
  door: ['문 (재질별)', (id) => /_door$/.test(id)],
  trapdoor: ['다락문 (재질별)', (id) => /_trapdoor$/.test(id)],
  button: ['버튼 (재질별)', (id) => /_button$/.test(id)],
  pressure_plate: ['압력판 (재질별)', (id) => /_pressure_plate$/.test(id) && !/weighted/.test(id)],
  stairs: ['계단 (재질별)', (id) => /_stairs$/.test(id)],
  slab: ['반 블록 (재질별)', (id) => /_slab$/.test(id)],
  wall: ['담장 (재질별)', (id) => /_wall$/.test(id)],

  copper_block: ['구리 블록', copper('copper', 'copper_block')],
  cut_copper: ['깎인 구리', copper('cut_copper')],
  chiseled_copper: ['조각된 구리', copper('chiseled_copper')],
  copper_grate: ['구리 격자', copper('copper_grate')],
  copper_bulb: ['구리 전구', copper('copper_bulb')],
  copper_bars: ['구리 창살', copper('copper_bars')],
  copper_chain: ['구리 사슬', copper('copper_chain')],
  copper_lantern: ['구리 랜턴', copper('copper_lantern')],
  copper_chest: ['구리 상자', copper('copper_chest')],
  copper_golem_statue: ['구리 골렘 석상', copper('copper_golem_statue')],
  lightning_rod: ['피뢰침', copper('lightning_rod')],

  ...Object.fromEntries(['coal', 'iron', 'copper', 'gold', 'redstone', 'emerald', 'lapis', 'diamond'].map((k) => [`${k}_ore`, [null, ore(k)]])),
  egg: ['달걀 (3종)', ['egg', 'brown_egg', 'blue_egg']],
  tulip: ['튤립 (4색)', ['red_tulip', 'orange_tulip', 'white_tulip', 'pink_tulip']],
  eyeblossom: ['눈망울꽃', ['open_eyeblossom', 'closed_eyeblossom']],
  anvil: ['모루', ['anvil', 'chipped_anvil', 'damaged_anvil']],
  froglight: ['개구리불 (3종)', ['ochre_froglight', 'verdant_froglight', 'pearlescent_froglight']],
  amethyst_bud: ['자수정 봉오리', ['small_amethyst_bud', 'medium_amethyst_bud', 'large_amethyst_bud']],
  coral: ['산호 (5종)', [...CORALS.map((c) => `${c}_coral`), ...CORALS.map((c) => `dead_${c}_coral`)]],
  coral_fan: ['부채형 산호 (5종)', [...CORALS.map((c) => `${c}_coral_fan`), ...CORALS.map((c) => `dead_${c}_coral_fan`)]],
  coral_block: ['산호 블록 (5종)', [...CORALS.map((c) => `${c}_coral_block`), ...CORALS.map((c) => `dead_${c}_coral_block`)]],
  infested_block: ['벌레 먹은 블록', (id) => /^infested_/.test(id)],
  music_disc: ['음반', (id) => /^music_disc_/.test(id)],
  pottery_sherd: ['도자기 조각', (id) => /_pottery_sherd$/.test(id)],
  explorer_map: ['탐험 지도', (id) => /_map$/.test(id) && id !== 'filled_map'],
  spawn_egg: ['생성 알', (id) => /_spawn_egg$/.test(id)],
  command_block: ['명령 블록', ['command_block', 'chain_command_block', 'repeating_command_block']],
}

/** Page id -> { name, members }, and item id -> page id. */
export function pages(order, itemName) {
  const pageOf = {}
  const out = {}
  const known = new Set(order)
  for (const [id, [name, pick]] of Object.entries(GROUPS)) {
    const members = (Array.isArray(pick) ? pick.filter((m) => known.has(m)) : order.filter(pick)).filter((m) => !pageOf[m])
    if (!members.length) throw new Error(`empty group ${id}`)
    for (const m of members) pageOf[m] = id
    out[id] = { id, name: name ?? itemName(members[0]), members, icon: members.find((m) => /^(oak|cobblestone)_/.test(m)) ?? members[0] }
  }
  for (const id of [...order, 'water_bottle']) {
    if (pageOf[id]) continue
    if (out[id]) throw new Error(`${id} is both an item page and a group`)
    pageOf[id] = id
    out[id] = { id, name: itemName(id), members: [id], icon: id }
  }
  return { pages: out, pageOf }
}

export const CATEGORIES = ['광물·재료', '도구·무기·갑옷', '음식·물약', '기능 블록', '레드스톤·탈것', '자연·식물', '건축 블록', '장식', '색깔·재질 묶음', '그 밖']

const words = (s) => s.trim().split(/\s+/)
const LISTS = {
  '색깔·재질 묶음': words(`wool carpet bed cushion banner concrete concrete_powder terracotta glazed_terracotta stained_glass stained_glass_pane candle shulker_box
    bundle dye harness planks log wood bamboo_block leaves sapling shelf sign hanging_sign boat chest_boat fence fence_gate door trapdoor button pressure_plate
    stairs slab wall copper_block cut_copper chiseled_copper copper_grate copper_bulb copper_bars copper_chain copper_lantern copper_chest copper_golem_statue lightning_rod`),
  '그 밖': words(`spawn_egg command_block command_block_minecart barrier light structure_void structure_block jigsaw test_block test_instance_block debug_stick knowledge_book
    bedrock end_portal_frame spawner trial_spawner vault reinforced_deepslate petrified_oak_slab farmland dirt_path infested_block budding_amethyst player_head frogspawn`),
  '음식·물약': words(`apple golden_apple enchanted_golden_apple bread cookie cake pumpkin_pie carrot golden_carrot potato baked_potato poisonous_potato beetroot beetroot_soup
    mushroom_stew rabbit_stew suspicious_stew beef cooked_beef porkchop cooked_porkchop mutton cooked_mutton chicken cooked_chicken rabbit cooked_rabbit cod cooked_cod
    salmon cooked_salmon tropical_fish pufferfish melon_slice sweet_berries glow_berries dried_kelp chorus_fruit rotten_flesh spider_eye honey_bottle milk_bucket
    potion splash_potion lingering_potion water_bottle ominous_bottle`),
  '도구·무기·갑옷': words(`bow crossbow arrow spectral_arrow tipped_arrow trident mace shield elytra totem_of_undying fishing_rod shears flint_and_steel brush spyglass compass
    recovery_compass clock lead name_tag saddle carrot_on_a_stick warped_fungus_on_a_stick wolf_armor turtle_helmet goat_horn ender_pearl ender_eye wind_charge fire_charge
    snowball egg firework_rocket bone_meal map filled_map explorer_map bucket water_bucket lava_bucket powder_snow_bucket pufferfish_bucket salmon_bucket cod_bucket
    tropical_fish_bucket axolotl_bucket tadpole_bucket sulfur_cube_bucket experience_bottle writable_book written_book enchanted_book trial_key ominous_trial_key end_crystal`),
  '기능 블록': words(`crafting_table furnace blast_furnace smoker campfire soul_campfire chest barrel ender_chest enchanting_table anvil brewing_stand cauldron beacon conduit
    smithing_table grindstone stonecutter loom cartography_table fletching_table lodestone respawn_anchor composter lectern jukebox bell beehive bee_nest scaffolding ladder
    torch soul_torch copper_torch lantern soul_lantern bookshelf chiseled_bookshelf straw_bed crafter sponge wet_sponge`),
  '레드스톤·탈것': words(`redstone redstone_torch redstone_block repeater comparator piston sticky_piston slime_block honey_block observer hopper dispenser dropper target lever
    daylight_detector sculk_sensor calibrated_sculk_sensor sculk_shrieker tripwire_hook trapped_chest tnt redstone_lamp note_block light_weighted_pressure_plate
    heavy_weighted_pressure_plate rail powered_rail detector_rail activator_rail minecart chest_minecart furnace_minecart tnt_minecart hopper_minecart`),
  '광물·재료': words(`wheat ink_sac glow_ink_sac`),
  장식: words(`painting item_frame glow_item_frame flower_pot decorated_pot armor_stand skeleton_skull wither_skeleton_skull zombie_head creeper_head dragon_head piglin_head
    end_rod music_disc pottery_sherd dragon_egg heavy_core sea_lantern froglight iron_chain iron_bars creaking_heart dried_ghast`),
  '자연·식물': words(`grass_block dirt coarse_dirt podzol rooted_dirt mud mycelium crimson_nylium warped_nylium sand red_sand gravel suspicious_sand suspicious_gravel clay ice
    packed_ice blue_ice snow snow_block moss_block moss_carpet pale_moss_block pale_moss_carpet pale_hanging_moss stone granite diorite andesite deepslate tuff calcite
    dripstone_block pointed_dripstone sulfur potent_sulfur cinnabar sulfur_spike magma_block obsidian crying_obsidian netherrack soul_sand soul_soil basalt blackstone
    gilded_blackstone end_stone cobweb sculk sculk_vein sculk_catalyst crimson_roots warped_roots mangrove_roots muddy_mangrove_roots hanging_roots azalea flowering_azalea
    short_grass tall_grass fern large_fern bush firefly_bush dead_bush short_dry_grass tall_dry_grass leaf_litter red_shrub seagrass sea_pickle kelp vine glow_lichen lily_pad
    dandelion golden_dandelion eyeblossom poppy blue_orchid allium azure_bluet tulip oxeye_daisy cornflower lily_of_the_valley wither_rose torchflower pitcher_plant
    spore_blossom sunflower lilac rose_bush peony pink_petals wildflowers cactus_flower brown_mushroom red_mushroom shelf_mushroom crimson_fungus warped_fungus
    nether_sprouts weeping_vines twisting_vines sugar_cane bamboo cactus big_dripleaf small_dripleaf chorus_plant chorus_flower brown_mushroom_block red_mushroom_block
    mushroom_stem pumpkin carved_pumpkin melon nether_wart cocoa_beans wheat_seeds pumpkin_seeds melon_seeds beetroot_seeds torchflower_seeds pitcher_pod sweet_berries
    turtle_egg sniffer_egg coral coral_fan coral_block shroomlight nether_wart_block warped_wart_block resin_clump amethyst_bud amethyst_cluster amethyst_block`),
}
const PLACE = Object.fromEntries(Object.entries(LISTS).flatMap(([c, l]) => l.map((id) => [id, c])))
const GEAR = /_(sword|shovel|pickaxe|axe|hoe|spear|helmet|chestplate|leggings|boots|horse_armor|nautilus_armor)$/

export function category(page, facts) {
  if (PLACE[page.id]) return PLACE[page.id]
  const id = page.icon
  if (GEAR.test(id)) return '도구·무기·갑옷'
  if (/_ore$|^raw_.*_block$|^ancient_debris$|_smithing_template$|_banner_pattern$/.test(id)) return '광물·재료'
  if (/^(coal|iron|gold|diamond|emerald|lapis|netherite)_block$/.test(id)) return '광물·재료'
  return facts.blocks[id] ? '건축 블록' : '광물·재료'
}

// Loot containers by what a player sees. Tables that are only parts of another one are left out.
export const CONTAINERS = {
  'chests/abandoned_camp_common_chest': '버려진 야영지 상자',
  'chests/abandoned_camp_secret_chest': '버려진 야영지의 숨은 상자',
  'barrels/abandoned_camp_barrel': '버려진 야영지 통',
  'chests/abandoned_mineshaft': '폐광',
  'chests/ancient_city': '고대 도시',
  'chests/ancient_city_ice_box': '고대 도시 얼음 상자',
  'chests/bastion_bridge': '보루 잔해 다리',
  'chests/bastion_hoglin_stable': '보루 잔해 호글린 우리',
  'chests/bastion_other': '보루 잔해 일반 상자',
  'chests/bastion_treasure': '보루 잔해 보물방',
  'chests/buried_treasure': '땅에 묻힌 보물',
  'chests/desert_pyramid': '사막 피라미드',
  'chests/end_city_treasure': '엔드 도시',
  'chests/igloo_chest': '이글루 지하',
  'chests/jungle_temple': '정글 사원',
  'chests/jungle_temple_dispenser': '정글 사원 함정 발사기',
  'chests/nether_bridge': '네더 요새',
  'chests/pillager_outpost': '약탈자 전초기지',
  'chests/ruined_portal': '무너진 차원문',
  'chests/shipwreck_map': '난파선 지도 상자',
  'chests/shipwreck_supply': '난파선 보급 상자',
  'chests/shipwreck_treasure': '난파선 보물 상자',
  'chests/simple_dungeon': '던전',
  'chests/stronghold_corridor': '요새 복도',
  'chests/stronghold_crossing': '요새 교차로',
  'chests/stronghold_library': '요새 도서관',
  'chests/trial_chambers/corridor': '시련의 회당 복도 상자',
  'chests/trial_chambers/entrance': '시련의 회당 입구 상자',
  'chests/trial_chambers/intersection': '시련의 회당 교차로 상자',
  'chests/trial_chambers/intersection_barrel': '시련의 회당 교차로 통',
  'chests/trial_chambers/reward': '시련의 회당 금고',
  'chests/trial_chambers/reward_ominous': '시련의 회당 불길한 금고',
  'chests/trial_chambers/supply': '시련의 회당 보급 상자',
  'chests/underwater_ruin_big': '큰 해저 유적',
  'chests/underwater_ruin_small': '작은 해저 유적',
  'chests/village/village_armorer': '마을 갑옷 대장간',
  'chests/village/village_butcher': '마을 도살장',
  'chests/village/village_cartographer': '마을 지도 제작소',
  'chests/village/village_desert_house': '사막 마을 집',
  'chests/village/village_fisher': '마을 어부의 집',
  'chests/village/village_fletcher': '마을 화살 제조소',
  'chests/village/village_mason': '마을 석공소',
  'chests/village/village_plains_house': '평원 마을 집',
  'chests/village/village_savanna_house': '사바나 마을 집',
  'chests/village/village_shepherd': '마을 양치기의 집',
  'chests/village/village_snowy_house': '설원 마을 집',
  'chests/village/village_taiga_house': '타이가 마을 집',
  'chests/village/village_tannery': '마을 무두질소',
  'chests/village/village_temple': '마을 사원',
  'chests/village/village_toolsmith': '마을 도구 대장간',
  'chests/village/village_weaponsmith': '마을 무기 대장간',
  'chests/woodland_mansion': '삼림 대저택',
  'dispensers/trial_chambers/chamber': '시련의 회당 방 발사기',
  'dispensers/trial_chambers/corridor': '시련의 회당 복도 발사기',
  'dispensers/trial_chambers/water': '시련의 회당 물 발사기',
  'pots/trial_chambers/corridor': '시련의 회당 장식된 도자기',
  'archaeology/desert_pyramid': '사막 피라미드의 수상한 모래',
  'archaeology/desert_well': '사막 우물의 수상한 모래',
  'archaeology/ocean_ruin_cold': '차가운 해저 유적의 수상한 자갈',
  'archaeology/ocean_ruin_warm': '따뜻한 해저 유적의 수상한 모래',
  'archaeology/trail_ruins_common': '잃어버린 유적의 수상한 자갈',
  'archaeology/trail_ruins_rare': '잃어버린 유적의 수상한 자갈 (드문 것)',
  'spawners/trial_chamber/key': '시련의 회당 시련 생성기 보상',
  'spawners/ominous/trial_chamber/key': '시련의 회당 불길한 시련 생성기 보상',
  'spawners/trial_chamber/consumables': '시련의 회당 시련 생성기 보상',
  'spawners/ominous/trial_chamber/consumables': '시련의 회당 불길한 시련 생성기 보상',
}
// equipment the trial spawner mobs wear, the bonus chest (off here) and parts of the vault tables
export const SKIPPED = ['chests/spawn_bonus_chest', 'spawners/trial_chamber/items_to_drop_when_ominous', ...['rare', 'common', 'unique', 'ominous_rare', 'ominous_common', 'ominous_unique'].map((k) => `chests/trial_chambers/reward_${k}`)]

export const JOBS = { armorer: '갑옷 제조인', butcher: '도살업자', cartographer: '지도 제작자', cleric: '성직자', farmer: '농부', fisherman: '어부', fletcher: '화살 제조인', leatherworker: '가죽 세공인', librarian: '사서', mason: '석공', shepherd: '양치기', toolsmith: '도구 대장장이', weaponsmith: '무기 대장장이' }
export const LEVELS = ['', '초심자', '수습생', '기능공', '전문가', '달인']
export const VILLAGES = { desert: '사막', jungle: '정글', plains: '평원', savanna: '사바나', snow: '설원', swamp: '늪', taiga: '타이가' }

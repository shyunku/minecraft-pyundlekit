// Our own items and mobs in the 도감 (#80): where they stand in the two lists and what their pages say. Recipes come
// from recipes.json and the dishes of the pot from the plugin's config.yml (server.mjs). Texts are written like
// items.mjs; [[id]] links ours as well. Numbers are only those that the guide pages (docs/play) already show.
//
// Not told yet (owner, 2026-12-23): drops of our mobs, health of our bosses, and what only bosses give. SECRET holds just the
// places of those rows in the list, so that no name or picture of them gets into the site.
import { POT_DISHES } from './server.mjs'

export const LATER = '추후 공개'

const both = (...parts) => ['astrite', 'adamantite'].flatMap((m) => parts.map((p) => `${m}_${p}`))
/** Vanilla item page -> ours that stand after it, in the same places as in the market (MarketItems.java). */
export const AFTER = {
  netherite_block: both('block'),
  ancient_debris: ['adamantite_ore', 'meteor_block'],
  netherite_hoe: both('shovel', 'pickaxe', 'axe', 'hoe'),
  netherite_sword: both('sword'),
  netherite_spear: both('spear'),
  netherite_boots: both('helmet', 'chestplate', 'leggings', 'boots'),
  netherite_scrap: both('fragment'),
  netherite_ingot: ['astrite_ingot', 'adamantite_ingot', 'pistol_part', 'pistol_cylinder'],
  netherite_upgrade_smithing_template: ['astrite_upgrade_smithing_template'],
  cauldron: ['cooking_pot'],
  crossbow: ['pistol'],
  arrow: ['bullet'],
  cooked_beef: ['jerky'],
  cooked_porkchop: ['honey_glazed_pork'],
  bread: ['sandwich', 'field_ration'],
  pumpkin_pie: ['omelette'],
  suspicious_stew: ['beef_stew', 'chicken_soup', 'fish_soup', 'vegetable_stew', 'pumpkin_soup', 'mushroom_cream_soup', 'nether_mushroom_hotpot'],
  honey_bottle: ['hot_chocolate', 'fruit_juice', 'cactus_juice', 'iced_water', 'boiled_water'],
  rotten_flesh: ['rotten_heart'],
  gunpowder: ['unstable_gunpowder'],
  feather: ['marksman_feather'],
  string: ['tough_web'],
  prismarine_shard: ['deep_scale'],
  blaze_rod: ['glowing_rod'],
  phantom_membrane: ['dragon_scale'],
  nether_star: ['gravekeeper_seal', 'ember_lord_seal', 'void_hunter_seal'],
}
/** Vanilla item page -> how many hidden rows stand after it. */
export const SECRET = { soul_lantern: 1, furnace: 1, ender_pearl: 1, dragon_head: 3 }

const ORES = { astrite: ['/play/ores#아스트라이트', '아스트라이트'], adamantite: ['/play/ores#아다만타이트', '아다만타이트'] }
const GUN = ['/play/gun', '권총']
const DISH = ['/play/food#냄비-요리', '냄비 요리']
const FOOD = ['/play/food#작업대·훈연기-요리', '작업대·훈연기 요리']
const DRINK = ['/play/food#음료', '음료']
const ELITE = ['/play/bosses#강화-몹', '강화 몹']
const SEAL = ['/play/bosses#소환-인장-만들기', '소환 인장 만들기']

const FIREPROOF = '용암이나 불에 떨어져도 타지 않습니다.'
const NO_MENDING = '수선 마법은 붙일 수 없습니다. 모루에서 [[astrite_ingot]]로 고칩니다.'

/** id -> { name, stack, ways, guide, intro, info, get, make, use, tips, words }; a dish of the pot has pot: true. */
export const OWN_ITEMS = {
  adamantite_ore: {
    name: '아다만타이트 광석', ways: '가져올 수 없음', guide: ORES.adamantite,
    info: [['나오는 높이', 'Y 4~32 (24에서 가장 많음)'], ['캐는 도구', '네더라이트 곡괭이 이상']],
    intro: '네더의 용암 바다 바닥에 묻힌 광석입니다. 캐면 광석 대신 [[adamantite_fragment]]이 나옵니다.',
    get: ['네더 용암 바다 바닥에서만 나옵니다. 광석 바로 위가 늘 용암이라 위에서는 보이지 않습니다.', '2~6개가 같은 층에 옆으로 붙어 있습니다.', '캐면 [[adamantite_fragment]] 2~5개가 나옵니다. 행운은 적용되지 않습니다.'],
    tips: ['캐는 순간 그 자리로 용암이 흘러듭니다. 화염 저항 물약을 마시거나 막을 블록을 들고 가세요.', '폭발에 맞으면 아무것도 떨어뜨리지 않고 깨집니다.'],
  },
  adamantite_fragment: { ways: '캐기', guide: ORES.adamantite, intro: '[[adamantite_ore]]을 캐면 나오는 조각입니다. 9개를 모아 주괴 하나를 만듭니다.', get: ['네더라이트 곡괭이 이상으로 [[adamantite_ore]]을 캐면 2~5개가 나옵니다.'], tips: [FIREPROOF] },
  adamantite_ingot: { guide: ORES.adamantite, intro: '방어용 종결 장비를 만드는 재료입니다.', use: ['모루에서 아다만타이트 장비를 고칩니다.'], tips: [FIREPROOF] },
  adamantite_block: { guide: ORES.adamantite, intro: '아다만타이트 주괴 9개를 뭉친 블록입니다. 언제든 주괴로 되돌릴 수 있습니다.', tips: ['다이아몬드 곡괭이 이상으로 캐야 다시 나옵니다.', FIREPROOF] },
  meteor_block: { ways: '캐기', guide: ['/play/events#운석', '운석'], info: [['캐는 도구', '네더라이트 곡괭이 이상']], intro: '하늘에서 떨어진 운석을 이루는 블록입니다. 용광로에 녹이면 [[astrite_fragment]]이 나옵니다.', get: ['가끔 떨어지는 [[/play/events#운석|운석]]에서만 나옵니다. 막 떨어진 운석은 뜨거워서 2분 동안 캘 수 없습니다.', '네더라이트 곡괭이 이상으로 캐면 그대로 나옵니다. 먼저 캔 사람이 갖습니다.'], tips: [FIREPROOF] },
  astrite_fragment: { guide: ORES.astrite, intro: '운석 블록을 녹여 얻는 조각입니다. 금 주괴와 섞어 주괴를 만듭니다.', tips: ['화로에서는 녹지 않습니다. 용광로에 넣어야 합니다.', FIREPROOF] },
  astrite_ingot: { guide: ORES.astrite, intro: '공격용 종결 장비를 만드는 재료입니다. 장비 하나에 주괴 하나가 듭니다.', use: ['[[smithing_table]]에 [[astrite_upgrade_smithing_template]], 다이아몬드 장비와 함께 넣습니다.', '모루에서 아스트라이트 장비를 고칩니다.'], tips: [FIREPROOF] },
  astrite_block: { guide: ORES.astrite, intro: '아스트라이트 주괴 9개를 뭉친 블록입니다. 언제든 주괴로 되돌릴 수 있습니다.', tips: ['다이아몬드 곡괭이 이상으로 캐야 다시 나옵니다.', FIREPROOF] },
  astrite_upgrade_smithing_template: { ways: '캐기, 제작', guide: ORES.astrite, intro: '다이아몬드 장비를 아스트라이트로 올릴 때 쓰는 형판입니다. 한 번 쓰면 없어지므로 하나를 얻으면 복제해 두세요.', get: ['[[/play/events#운석|운석]] 가운데에서 보라색으로 빛나는 핵을 네더라이트 곡괭이 이상으로 캐면 나옵니다.'], make: ['이미 가진 형판 하나를 둘로 늘리는 조합법입니다. 처음 하나는 운석에서 얻어야 합니다.'], tips: [FIREPROOF] },

  cooking_pot: { guide: ['/play/food#조리-냄비', '조리 냄비'], intro: '여러 재료를 넣고 끓여 새 요리를 만드는 냄비입니다. 연료 대신 아래에 있는 뜨거운 블록으로 끓입니다.', use: ['[[campfire]], [[soul_campfire]], [[magma_block]], 불 바로 위에 놓아야 요리됩니다. 용암 위에서는 안 됩니다.', '재료, 물, 그릇이 맞으면 저절로 요리를 시작합니다.', '날고기, 날생선, [[potato]], [[kelp]]를 넣으면 하나씩 구워 줍니다. 물과 그릇은 필요 없습니다.', '[[hopper]]로 재료를 넣고 요리를 꺼낼 수 있습니다.'] },

  pistol: { stack: 1, guide: GUN, info: [['수리 재료', '[[iron_ingot]]']], intro: '쏘는 즉시 맞는 원거리 무기입니다. 한 발마다 [[bullet]]이 듭니다.', use: ['좌클릭으로 한 발씩 쏘고, 우클릭을 누르고 있으면 조준합니다. <kbd>R</kbd>을 누르면 장전합니다.', '모루에서 책으로 힘, 빠른 장전, 관통, 화염, 밀어내기, 내구성, 수선을 붙일 수 있습니다. 마법 부여대에서는 안 됩니다.'], tips: ['가만히 서서 조준할 때 가장 정확합니다.', '머리를 맞히면 더 아픕니다.', '주민, 길들인 동물, 다른 플레이어도 맞습니다. 쏘기 전에 앞을 확인하세요.'], words: ['총'] },
  pistol_part: { guide: GUN, intro: '권총의 몸통이 되는 부품입니다.' },
  pistol_cylinder: { guide: GUN, intro: '권총에 들어가는 탄창입니다.' },
  bullet: { guide: GUN, intro: '권총에 넣어 쏘는 탄환입니다.', use: ['인벤토리에 넣어 두고 [[pistol]]을 장전하면 채워집니다.'], words: ['총알'] },

  beef_stew: { intro: '스테이크와 채소를 넣고 끓인 든든한 스튜입니다.' },
  chicken_soup: { intro: '닭고기와 버섯을 넣고 끓인 수프입니다. 먹으면 재생 효과가 붙습니다.' },
  fish_soup: { intro: '생선과 말린 켈프를 넣고 끓인 수프입니다. 먹으면 수중 호흡 효과가 붙습니다.' },
  vegetable_stew: { intro: '고기 없이 채소만으로 끓인 스튜입니다. 먹으면 재생 효과가 붙습니다.' },
  pumpkin_soup: { intro: '호박을 넣고 끓인 수프입니다.' },
  mushroom_cream_soup: { intro: '두 가지 버섯을 우유로 끓인 수프입니다. 물은 넣지 않습니다.' },
  nether_mushroom_hotpot: { intro: '네더의 버섯과 돼지고기로 끓인 전골입니다. 먹으면 화염 저항 효과가 붙습니다.' },
  honey_glazed_pork: { intro: '꿀을 발라 구운 돼지고기입니다. 배가 많이 차는 대신 먹는 데 오래 걸립니다.' },
  omelette: { intro: '달걀에 버섯과 당근을 넣어 부친 요리입니다. 물도 그릇도 필요 없습니다.' },
  hot_chocolate: { guide: DRINK, intro: '우유에 코코아를 탄 따뜻한 음료입니다. 한 번에 세 병이 나오고, 마시면 성급함 효과가 붙습니다.' },
  fruit_juice: { guide: DRINK, intro: '사과와 달콤한 열매로 만든 주스입니다. 마시면 신속 효과가 붙습니다.' },
  jerky: { stack: 64, guide: FOOD, intro: '익힌 고기를 한 번 더 구워 말린 것입니다. 아주 빨리 먹을 수 있습니다.', tips: ['훈연기가 가장 빠릅니다. 화로와 모닥불에서도 되지만 더 오래 걸립니다.'] },
  sandwich: { guide: FOOD, intro: '빵에 익힌 고기 하나와 채소 하나를 넣어 만듭니다. 먹으면 재생 효과가 붙습니다.' },
  field_ration: { guide: FOOD, intro: '육포로 만드는 휴대 식량입니다. 먹으면 흡수 효과가 붙습니다.' },
  iced_water: { guide: DRINK, intro: '끓인 물에 얼음을 넣은 음료입니다. 화염 저항이 붙고, 한동안 갈증이 천천히 줄어듭니다.', tips: ['사막이나 네더에 가기 전에 마시기 좋습니다.', '여러 병을 이어 마셔도 시간이 더해지지는 않습니다.', '배가 불러도 마실 수 있습니다.'] },
  cactus_juice: { guide: DRINK, intro: '선인장을 짜서 만든 즙입니다. 사막에서 급할 때 마십니다.', tips: ['가끔 [[/play/thirst#배탈|배탈]]이 납니다.', '배가 불러도 마실 수 있습니다.'] },
  boiled_water: { guide: ['/play/thirst#마실-것', '마실 것'], info: [['갈증', '+10']], intro: '물병을 구워 만든 깨끗한 물입니다. 마셔도 배탈이 나지 않습니다.', tips: ['서버에 처음 들어오면 3개를 받습니다.'] },

  dragon_scale: { ways: '엔더 드래곤', guide: SEAL, intro: '더 강해진 엔더 드래곤이 남기는 비늘입니다. 새 보스를 부르는 인장에 들어갑니다.', get: ['[[mob:ender_dragon]]을 쓰러뜨리면 돌아가는 문 주변에 떨어집니다.'], use: ['모루에서 [[elytra]]를 고칠 수 있습니다.'] },
}
for (const [id, name] of Object.entries({ rotten_heart: '썩은 심장', unstable_gunpowder: '불안정한 화약', marksman_feather: '명사수의 깃', tough_web: '질긴 거미줄', deep_scale: '심해 비늘', glowing_rod: '백열 막대' })) {
  OWN_ITEMS[id] = { name, ways: '강화 몹', guide: ELITE, intro: '강화 몹에게서 나오는 특수 조합 재료입니다.', get: ['[[/play/bosses#강화-몹|강화 몹]]이 가끔 떨어뜨립니다. 플레이어가 피해의 절반 이상을 주고 잡아야 합니다.'] }
}
for (const [boss, name] of [['gravekeeper', '그레이브키퍼'], ['ember_lord', '신더 타이탄'], ['void_hunter', '보이드 리퍼']]) {
  OWN_ITEMS[`${boss}_seal`] = { stack: 16, guide: SEAL, intro: `[[mob:${boss}|${name}]]에게 도전할 때 쓰는 인장입니다.`, use: ['손에 들고 우클릭하면 입장 창이 뜹니다. 파티에서는 파티장이 씁니다.', '파티에 하나만 있으면 됩니다.'], tips: ['전투에서 지면 인장은 돌아오지 않습니다.', '혼자 잡기는 어렵습니다. [[/social/menu#파티|파티]]를 맺고 가세요.'], words: ['소환 인장'] }
}
for (const id of Object.keys(POT_DISHES)) OWN_ITEMS[id] = { stack: 16, ways: '조리 냄비', guide: DISH, pot: true, ...OWN_ITEMS[id] }
for (const id of ['sandwich', 'field_ration', 'iced_water', 'cactus_juice', 'boiled_water']) OWN_ITEMS[id].stack = 16

// gear: attack and speed, or armour, and durability as in the tables of docs/play/ores.md
const GEAR = {
  sword: ['칼', [12, 1.8], [9, 1.6]], spear: ['창'], axe: ['도끼', [14, 1.2], [11, 1]], pickaxe: ['곡괭이', [7.5, 1.4], [7, 1.2]], shovel: ['삽'], hoe: ['괭이'],
  helmet: ['투구', [4, 363], [4, 506]], chestplate: ['흉갑', [9, 528], [9, 736]], leggings: ['레깅스', [7, 495], [7, 690]], boots: ['부츠', [4, 429], [4, 598]],
}
const ARMOUR = ['helmet', 'chestplate', 'leggings', 'boots']
for (const [part, [ko, astrite, adamantite]] of Object.entries(GEAR)) {
  const armour = ARMOUR.includes(part)
  const info = (v, tough, tools) => (armour ? [['방어', v[0]], ['방어 강도', tough], ['내구도', v[1]]] : [...(v ? [['공격력', v[0]], ['공격 속도', v[1]]] : []), ['내구도', tools]])
  const effect = []
  if (['sword', 'spear', 'axe'].includes(part)) effect.push('보스와 강화 몹에게 주는 피해가 20% 늘어납니다.', '밤에는 주는 피해가 20% 더 늘어납니다.', '준 피해의 3%만큼 체력을 회복합니다.')
  if (['axe', 'pickaxe', 'shovel', 'hoe'].includes(part)) effect.push('블록에 닿는 거리가 1칸 늘어납니다.')
  OWN_ITEMS[`astrite_${part}`] = {
    stack: 1, guide: ORES.astrite, info: [...info(astrite, 6, 540), ['수리 재료', '[[astrite_ingot]]']],
    intro: armour ? `아스트라이트로 강화한 ${ko}입니다. 네 부위를 모두 입으면 세트 효과가 생깁니다.` : `다이아몬드 ${{ sword: '검' }[part] ?? ko}에 아스트라이트를 입힌 ${ko}입니다. 공격이 높은 대신 내구도가 낮습니다.`,
    tips: [...(armour ? ['세트 효과: 이동 속도가 10% 빨라지고, 낙하 피해가 20% 줄고, 맞으면 10% 확률로 때린 상대에게 피해 2를 줍니다.'] : effect), NO_MENDING, FIREPROOF],
  }
  OWN_ITEMS[`adamantite_${part}`] = {
    stack: 1, guide: ORES.adamantite, info: [...info(adamantite, 4, 3200), ['수리 재료', '[[adamantite_ingot]]']],
    intro: armour ? `아다만타이트로 만든 ${ko}입니다. 네 부위를 모두 입으면 세트 효과가 생깁니다.` : `아다만타이트로 만든 ${ko}입니다. 네더라이트보다 훨씬 오래갑니다.`,
    tips: [...(armour ? ['세트 효과: 받는 피해가 갑옷 계산 전에 1 줄어듭니다. 0이 되면 막힌 소리와 함께 피해를 받지 않습니다.'] : []), FIREPROOF],
  }
}

const ELITE_WHEN = ['서버에서 누군가 네더에 처음 들어가고 게임 시간으로 3일이 지난 뒤부터 나옵니다. 스포너나 알에서는 나오지 않습니다.', '[[/play/events#블러드문|블러드문]]이 뜬 밤에는 더 자주 나옵니다.', '플레이어가 피해의 절반 이상을 주고 잡으면 경험치와 드롭을 더 줍니다.', '강한 점과 약한 점이 하나씩 있습니다. 직접 부딪혀 알아내 보세요.']
const elite = (base, name, health, intro) => ({ name, health, group: base === 'spider' ? '중립' : '적대적', after: base, where: `[[mob:${base}]]와 같은 곳`, guide: ELITE, intro: `${intro} 이름표가 없으니 생김새로 알아보세요.`, tips: ELITE_WHEN, words: ['강화 몹', '엘리트'] })
const boss = (id, name, intro) => ({ name, group: '보스급', where: '보스 아레나', guide: ['/play/bosses#새-보스', '새 보스'], intro, seal: `${id}_seal`, tips: ['한 사람당 목숨이 3개이고, 모두 쓰러지거나 15분이 지나면 실패합니다. 지면 인장은 돌아오지 않습니다.', '사람이 많을수록 체력이 늘어납니다.', '보상은 함께 싸운 사람마다 따로 받습니다.', '패턴과 약점은 적지 않습니다. 직접 부딪혀 알아내 보세요.'], words: ['보스'] })
/** id -> { name, health (elites only), group, after: the vanilla mob it follows in the list (bosses stand last), where, intro, tips }. */
export const OWN_MOBS = {
  berserker_zombie: elite('zombie', '광전사 좀비', 40, '온몸에 핏자국이 있고 눈이 붉은 좀비입니다. 평범한 좀비 사이에 드물게 섞여 나오는 강화 몹입니다.'),
  blast_creeper: elite('creeper', '대폭발 크리퍼', 40, '몸집이 더 크고, 갈라진 틈이 주황색으로 달아오른 크리퍼입니다. 평범한 크리퍼 사이에 드물게 섞여 나오는 강화 몹입니다.'),
  marksman_skeleton: elite('skeleton', '명사수 해골', 40, '가죽 두건을 쓰고 뼈가 누렇게 그을린 스켈레톤입니다. 평범한 스켈레톤 사이에 드물게 섞여 나오는 강화 몹입니다.'),
  leaping_spider: elite('spider', '도약 거미', 32, '머리에 붉은 무늬가 있는 거미입니다. 평범한 거미 사이에 드물게 섞여 나오는 강화 몹입니다.'),
  deep_drowned: elite('drowned', '심해 드라운드', 40, '산호가 붙은 짙푸른 몸에 삼지창을 든 드라운드입니다. 평범한 드라운드 사이에 드물게 섞여 나오는 강화 몹입니다.'),
  frenzy_blaze: elite('blaze', '폭주 블레이즈', 40, '막대 끝이 하얗게 달아오른 블레이즈입니다. 평범한 블레이즈 사이에 드물게 섞여 나오는 강화 몹입니다.'),
  gravekeeper: boss('gravekeeper', '그레이브키퍼', '소환 인장으로 도전하는 새 보스 셋 가운데 하나입니다. 큰 삽과 푸른 등불을 든, 망토를 두른 거한입니다.'),
  ember_lord: boss('ember_lord', '신더 타이탄', '소환 인장으로 도전하는 새 보스 셋 가운데 하나입니다. 몸 틈으로 불길이 새어 나오는 거대한 블랙스톤 거인입니다.'),
  void_hunter: boss('void_hunter', '보이드 리퍼', '소환 인장으로 도전하는 새 보스 셋 가운데 하나입니다. 뿔 달린 흰 가면을 쓰고 낫을 든 사신입니다.'),
}

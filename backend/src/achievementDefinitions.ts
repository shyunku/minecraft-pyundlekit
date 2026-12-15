import { existsSync, readFileSync } from "node:fs";

export type AchievementDefinition = {
  id: string;
  name: string;
  statKey: string;
  threshold: number;
  points: number;
  order: number;
  description: string;
};

const defsPath = process.env.ACHIEVEMENT_DEFS_PATH ?? "/achievement-source/AchievementDefs.java";

const statLabels: Record<string, string> = {
  block_break: "블럭 파괴",
  coal_mine: "석탄 채굴",
  copper_mine: "구리 채굴",
  redstone_mine: "레드스톤 채굴",
  lapis_mine: "청금석 채굴",
  iron_mine: "철 채굴",
  gold_mine: "금 채굴",
  diamond_mine: "다이아몬드 채굴",
  emerald_mine: "에메랄드 채굴",
  netherite_mine: "고대 잔해 채굴",
  armor_equip: "갑옷 착용",
  full_armor: "풀 갑옷",
  full_iron_armor: "철 갑옷 풀셋",
  full_diamond_armor: "다이아 갑옷 풀셋",
  full_netherite_armor: "네더라이트 갑옷 풀셋",
  pumpkin_head: "호박머리",
  mob_head: "몹 머리 착용",
  armor_durability: "갑옷 낮은 내구도",
  turtle_helmet: "거북 등껍질 투구",
  full_enchant_armor: "풀 인챈트 갑옷",
  enchant_count: "인챈트 횟수",
  enchant_lv30: "30레벨 인챈트",
  silk_touch: "실크터치 획득",
  fortune_3: "행운 III 획득",
  mending: "수선 획득",
  sharpness_5: "날카로움 V 획득",
  protection_4: "보호 IV 획득",
  anvil_use: "모루 사용",
  grindstone_use: "숫돌 사용",
  mob_kill: "일반 몹 처치",
  chicken_kill: "닭 처치",
  cow_kill: "소 처치",
  creeper_kill: "크리퍼 처치",
  enderman_kill: "엔더맨 처치",
  ghast_kill: "가스트 처치",
  elder_guardian_kill: "엘더 가디언 처치",
  dragon_kill: "엔더 드래곤 처치",
  warden_kill: "워든 처치",
  death_count: "사망",
  death_fall: "추락사",
  death_drown: "익사",
  death_fire: "화염 사망",
  death_lava: "용암 사망",
  death_explode: "폭발 사망",
  death_cactus: "선인장 사망",
  death_starve: "아사",
  death_void: "공허 추락",
  death_magic: "마법 피해 사망",
  death_mob: "몹에게 사망",
  death_lightning: "낙뢰 사망",
  travel_distance: "이동 거리",
  nether_visit: "네더 방문",
  end_visit: "엔드 방문",
  boat_distance: "보트 이동 거리",
  horse_distance: "말 이동 거리",
  minecart_distance: "광산 수레 이동 거리",
  portal_use: "포탈 사용",
  nether_distance: "네더 이동 거리",
  end_distance: "엔드 이동 거리",
  sleep_in_nether: "네더 침대 사용 시도",
  respawn_anchor: "리스폰 앵커 사용",
  map_use: "지도 사용",
  compass_use: "나침반 사용",
  lodestone: "자화 나침반 사용",
  book_write: "책 서명",
  rename_item: "아이템 이름 변경",
  playtime: "플레이타임",
  night_owl_count: "야간 접속",
  early_bird_count: "이른 시간 접속",
  wood_chop: "벌목",
  farm_harvest: "농작물 수확",
  cook_count: "요리",
  bed_sleep: "침대 수면",
  no_sleep_count: "밤샘 횟수",
  die_in_bed: "침대 근처 사망",
  milk_drink: "우유 마시기",
  bread_eat: "빵 먹기",
  apple_eat: "사과 먹기",
  golden_apple_eat: "황금 사과 먹기",
  enchanted_apple_eat: "마법 황금 사과 먹기",
  rotten_flesh_eat: "썩은 고기 먹기",
  spider_eye_eat: "거미 눈 먹기",
  breed_count: "동물 교배",
  tame_wolf: "늑대 길들이기",
  tame_cat: "고양이 길들이기",
  animal_hater: "길들인 동물 공격",
  cure_villager: "좀비 주민 치료",
  snowball_throw: "눈덩이 투척",
  trident_throw: "삼지창 투척",
  crossbow_fire: "석궁 발사",
  wither_kill: "위더 처치",
  bow_kill: "활 처치",
  shield_block: "방패 차단",
  totem_use: "불사의 토템 사용",
  crit_kill: "크리티컬 처치",
  pvp_kill: "PVP 처치",
  pvp_pentakill: "펜타킬",
  pvp_revenge: "복수 성공",
  depth_y0: "Y 0 도달",
  "depth_y-50": "Y -50 도달",
  "depth_y-64": "Y -64 도달",
  height_y256: "Y 256 도달",
  height_y320: "Y 320 도달",
  biome_desert: "사막 방문",
  biome_jungle: "정글 방문",
  biome_snow: "설원 방문",
  biome_mushroom: "버섯섬 방문",
  biome_mangrove: "맹그로브 늪 방문",
  biome_cherry: "벚꽃 숲 방문",
  biome_deep_ocean: "심해 방문",
  cruise_24h: "24시간 연속 플레이",
  consecutive_days: "연속 접속",
  weekend_6h: "주말 6시간 플레이",
  noob_death: "뉴비 사망",
  thirst_zero: "갈증 0",
  thirst_death: "갈증으로 사망",
  thirst_oasis: "사막에서 버티기",
  thirst_rain: "빗물로 채운 갈증",
  phoenix_count: "극적 생존",
  coward_count: "도주 판정",
  murder_witness: "살인 목격",
  beggar_death: "거지 상태 사망",
  lv30_death: "30레벨 이상 사망",
  beast_heart: "빈사 상태 처치",
  spawn_death: "스폰 근처 사망",
  full_inv_drop: "가득 찬 인벤토리 드롭",
  night_play: "야간 플레이",
  afk_5min: "5분 AFK",
  buddy_time_max: "전우와 함께한 시간",
  greeter_count: "인사",
  lava_diamond: "용암 근처 다이아 채굴",
  bare_hand_kill: "맨손 처치",
  first_night: "첫날밤 생존",
  lonely_death: "고독사",
  dark_child: "어둠 속 생존",
  superman: "고공 활강",
  full_inv_death: "가득 찬 인벤토리 사망",
  jump_count: "점프",
  sneak_30s: "웅크리기 유지",
  dizzy: "어지럼 판정",
  creeper_explode: "크리퍼 폭발 피격",
  tnt_self_death: "자폭 사망",
  arrow_self_hit: "자해 화살 피격",
  fall_300: "300블록 낙사",
  sculk_sensor: "스컬크 센서 감지",
  warden_encounter: "워든 조우",
  same_spot_death: "같은 자리 반복 사망",
  zero_damage_boss: "보스 무결점 처치",
  killed_by_baby: "아기 몹에게 사망",
  kill_passive_with_tnt: "TNT로 수동 몹 처치",
  shovel_while_rain: "빗속 삽질",
  talk_during_death: "채팅 직후 사망",
  open_inventory_death: "인벤토리 연 채 사망",
  strider_lava_distance: "스트라이더 용암 이동 거리",
  killed_by_falling_anvil: "낙하 모루 사망",
  egg_throw: "달걀 투척",
  log_in_on_fire: "화염 상태 로그인",
  starve_full_inv: "음식 소지 아사",
  log_out_in_lava: "용암 로그아웃",
  unique_food_eat: "서로 다른 음식 섭취",
  sprint_into_wall: "질주 중 벽 충돌",
  throw_away_diamond: "다이아 버리기",
  pet_creeper: "근접 크리퍼 생존",
  logout_in_air: "공중 로그아웃",
  gravel_head: "모래/자갈 질식사",
  dig_straight_down: "직하방 채굴사",
  kill_in_water: "물속 몹 처치",
  hit_while_eating: "식사 중 피격",
  door_spam: "문 열닫기 스팸",
  bed_rejected: "낮에 침대 시도",
  wrong_tool: "맨손 채굴",
  respawn_slow: "느린 리스폰",
  helmet_swap: "투구 갈아끼우기",
  sneak_unsnek: "웅크리기 인사",
  talk_to_self: "혼잣말 채팅",
  same_message: "같은 메시지 반복",
  stare_at_wall: "벽 바라보기",
  kill_own_pet: "자기 반려동물 처치",
  look_up_5min: "위만 보기",
  look_down_5min: "아래만 보기",
  swap_hotbar: "핫바 순환",
  inventory_open: "인벤토리 열기",
  place_break_same: "같은 좌표 놓기/부수기",
  afk_stare_player: "플레이어 응시",
  login_logout_fast: "빠른 재접속",
  attack_passive: "수동 몹 편향",
  stand_rain: "빗속 정지",
  trade_count: "거래 성사",
  score: "누적 점수",
  comeback_3d: "3일 만의 복귀",
  comeback_7d: "7일 만의 복귀",
  comeback_14d: "14일 만의 복귀",
  no_death_week: "7일 무사고"
};

function parseNumericExpression(expression: string) {
  return Number(
    Function(`return (${expression.replaceAll("L", "").replaceAll("_", "").trim()});`)()
  );
}

function formatThreshold(value: number) {
  return new Intl.NumberFormat("ko-KR").format(value);
}

function fmtSec(seconds: number) {
  const hours = seconds / 3600;
  const days = hours / 24;
  if (days >= 1 && Number.isInteger(days)) return `${days}일(${hours}시간)`;
  if (hours >= 1 && Number.isInteger(hours)) return `${hours}시간`;
  return `${seconds}초`;
}

const fmt = formatThreshold;

const achievementTemplates: Record<string, (n: number) => string> = {
  // 블록 파괴
  block_break_1: (n) => `블록을 ${fmt(n)}개 파괴하면 달성.`,
  block_break_2: (n) => `블록을 ${fmt(n)}개 파괴하면 달성.`,
  block_break_3: (n) => `블록을 ${fmt(n)}개 파괴하면 달성.`,
  block_break_4: (n) => `블록을 ${fmt(n)}개 파괴하면 달성.`,
  block_break_5: (n) => `블록을 ${fmt(n)}개 파괴하면 달성.`,
  block_break_6: (n) => `블록을 ${fmt(n)}개 파괴하면 달성.`,
  // 석탄
  coal_1: (n) => `석탄 광석을 ${fmt(n)}개 채굴하면 달성.`,
  coal_2: (n) => `석탄 광석을 ${fmt(n)}개 채굴하면 달성.`,
  coal_3: (n) => `석탄 광석을 ${fmt(n)}개 채굴하면 달성.`,
  coal_4: (n) => `석탄 광석을 ${fmt(n)}개 채굴하면 달성.`,
  // 구리
  copper_1: (n) => `구리 광석을 ${fmt(n)}개 채굴하면 달성.`,
  copper_2: (n) => `구리 광석을 ${fmt(n)}개 채굴하면 달성.`,
  copper_3: (n) => `구리 광석을 ${fmt(n)}개 채굴하면 달성.`,
  copper_4: (n) => `구리 광석을 ${fmt(n)}개 채굴하면 달성.`,
  // 레드스톤
  redstone_1: (n) => `레드스톤 광석을 ${fmt(n)}개 채굴하면 달성.`,
  redstone_2: (n) => `레드스톤 광석을 ${fmt(n)}개 채굴하면 달성.`,
  redstone_3: (n) => `레드스톤 광석을 ${fmt(n)}개 채굴하면 달성.`,
  redstone_4: (n) => `레드스톤 광석을 ${fmt(n)}개 채굴하면 달성.`,
  // 청금석
  lapis_1: (n) => `청금석 광석을 ${fmt(n)}개 채굴하면 달성.`,
  lapis_2: (n) => `청금석 광석을 ${fmt(n)}개 채굴하면 달성.`,
  lapis_3: (n) => `청금석 광석을 ${fmt(n)}개 채굴하면 달성.`,
  lapis_4: (n) => `청금석 광석을 ${fmt(n)}개 채굴하면 달성.`,
  // 철
  iron_1: (n) => `철 광석을 ${fmt(n)}개 채굴하면 달성.`,
  iron_2: (n) => `철 광석을 ${fmt(n)}개 채굴하면 달성.`,
  iron_3: (n) => `철 광석을 ${fmt(n)}개 채굴하면 달성.`,
  iron_4: (n) => `철 광석을 ${fmt(n)}개 채굴하면 달성.`,
  iron_5: (n) => `철 광석을 ${fmt(n)}개 채굴하면 달성.`,
  iron_6: (n) => `철 광석을 ${fmt(n)}개 채굴하면 달성.`,
  iron_7: (n) => `철 광석을 ${fmt(n)}개 채굴하면 달성.`,
  // 금
  gold_1: (n) => `금 광석을 ${fmt(n)}개 채굴하면 달성.`,
  gold_2: (n) => `금 광석을 ${fmt(n)}개 채굴하면 달성.`,
  gold_3: (n) => `금 광석을 ${fmt(n)}개 채굴하면 달성.`,
  gold_4: (n) => `금 광석을 ${fmt(n)}개 채굴하면 달성.`,
  gold_5: (n) => `금 광석을 ${fmt(n)}개 채굴하면 달성.`,
  gold_6: (n) => `금 광석을 ${fmt(n)}개 채굴하면 달성.`,
  gold_7: (n) => `금 광석을 ${fmt(n)}개 채굴하면 달성.`,
  // 다이아몬드
  diamond_1: (n) => `다이아몬드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  diamond_2: (n) => `다이아몬드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  diamond_3: (n) => `다이아몬드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  diamond_4: (n) => `다이아몬드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  diamond_5: (n) => `다이아몬드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  diamond_6: (n) => `다이아몬드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  diamond_7: (n) => `다이아몬드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  diamond_8: (n) => `다이아몬드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  // 에메랄드
  emerald_1: (n) => `에메랄드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  emerald_2: (n) => `에메랄드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  emerald_3: (n) => `에메랄드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  emerald_4: (n) => `에메랄드 광석을 ${fmt(n)}개 채굴하면 달성.`,
  // 고대 잔해
  netherite_1: (n) => `고대 잔해를 ${fmt(n)}개 채굴하면 달성.`,
  netherite_2: (n) => `고대 잔해를 ${fmt(n)}개 채굴하면 달성.`,
  netherite_3: (n) => `고대 잔해를 ${fmt(n)}개 채굴하면 달성.`,
  netherite_4: (n) => `고대 잔해를 ${fmt(n)}개 채굴하면 달성.`,
  armor_first: (_) => "갑옷 슬롯 중 하나에 처음 갑옷을 착용하면 달성.",
  full_armor: (_) => "머리·몸통·다리·발 4칸 모두 갑옷을 착용하면 달성.",
  full_iron_armor: (_) => "철 갑옷 풀셋을 착용하면 달성.",
  full_diamond_armor: (_) => "다이아몬드 갑옷 풀셋을 착용하면 달성.",
  full_netherite_armor: (_) => "네더라이트 갑옷 풀셋을 착용하면 달성.",
  pumpkin_head: (_) => "조각된 호박을 머리에 착용하면 달성.",
  mob_head: (_) => "몹 머리 계열 블록을 머리에 착용하면 달성.",
  armor_durability: (_) => "착용 중인 갑옷 중 하나의 남은 내구도가 10 이하가 되면 달성.",
  turtle_helmet: (_) => "거북 등껍질 투구를 착용하면 달성.",
  full_enchant_armor: (_) => "착용 중인 4개 갑옷 슬롯 모두에 인챈트가 붙어 있으면 달성.",
  first_enchant: (_) => "인챈트를 처음 1회 성공하면 달성.",
  enchant_lv30: (_) => "30레벨 비용 인챈트를 처음 성공하면 달성.",
  enchant_100: (n) => `인챈트를 누적 ${fmt(n)}회 하면 달성.`,
  enchant_500: (n) => `인챈트를 누적 ${fmt(n)}회 하면 달성.`,
  silk_touch: (_) => "실크터치 인챈트가 붙은 아이템을 처음 획득하면 달성.",
  fortune_3: (_) => "행운 III 인챈트가 붙은 아이템을 처음 획득하면 달성.",
  mending: (_) => "수선 인챈트가 붙은 아이템을 처음 획득하면 달성.",
  sharpness_5: (_) => "날카로움 V 인챈트가 붙은 아이템을 처음 획득하면 달성.",
  protection_4: (_) => "보호 IV 인챈트가 붙은 갑옷을 처음 획득하면 달성.",
  anvil_use: (n) => `모루를 누적 ${fmt(n)}회 사용하면 달성.`,
  grindstone_use: (n) => `숫돌로 인챈트를 누적 ${fmt(n)}회 제거하면 달성.`,
  // 몹 처치
  mob_kill_1: (n) => `몹을 ${fmt(n)}마리 처치하면 달성.`,
  mob_kill_2: (n) => `몹을 ${fmt(n)}마리 처치하면 달성.`,
  mob_kill_3: (n) => `몹을 ${fmt(n)}마리 처치하면 달성.`,
  mob_kill_4: (n) => `몹을 ${fmt(n)}마리 처치하면 달성.`,
  mob_kill_5: (n) => `몹을 ${fmt(n)}마리 처치하면 달성.`,
  mob_kill_6: (n) => `몹을 ${fmt(n)}마리 처치하면 달성.`,
  mob_kill_7: (n) => `몹을 ${fmt(n)}마리 처치하면 달성.`,
  kill_chicken: (n) => `닭을 ${fmt(n)}마리 처치하면 달성.`,
  kill_cow: (n) => `소 또는 버섯소를 ${fmt(n)}마리 처치하면 달성.`,
  kill_creeper: (n) => `크리퍼를 ${fmt(n)}마리 처치하면 달성.`,
  kill_enderman: (n) => `엔더맨을 ${fmt(n)}마리 처치하면 달성.`,
  kill_ghast: (n) => `가스트를 ${fmt(n)}마리 처치하면 달성.`,
  kill_elder_guardian: (_) => "엘더 가디언을 처음 처치하면 달성.",
  warden_kill: (_) => "워든을 처음 처치하면 달성.",
  // 엔더 드래곤
  dragon_1: (n) => `엔더 드래곤을 ${fmt(n)}마리 처치하면 달성.`,
  dragon_2: (n) => `엔더 드래곤을 ${fmt(n)}마리 처치하면 달성.`,
  dragon_3: (n) => `엔더 드래곤을 ${fmt(n)}마리 처치하면 달성.`,
  dragon_4: (n) => `엔더 드래곤을 ${fmt(n)}마리 처치하면 달성.`,
  // 사망 횟수
  death_1: (n) => `누적 ${fmt(n)}번 사망하면 달성.`,
  death_2: (n) => `누적 ${fmt(n)}번 사망하면 달성.`,
  death_3: (n) => `누적 ${fmt(n)}번 사망하면 달성.`,
  death_4: (n) => `누적 ${fmt(n)}번 사망하면 달성.`,
  death_5: (n) => `누적 ${fmt(n)}번 사망하면 달성.`,
  death_6: (n) => `누적 ${fmt(n)}번 사망하면 달성.`,
  death_7: (n) => `누적 ${fmt(n)}번 사망하면 달성.`,
  // 특정 사인 사망
  death_fall: (_) => "추락사로 사망하면 달성.",
  death_drown: (_) => "익사로 사망하면 달성.",
  death_fire: (_) => "불에 타서 사망하면 달성.",
  death_lava: (_) => "용암에 빠져 사망하면 달성.",
  death_explode: (_) => "폭발로 사망하면 달성.",
  death_cactus: (_) => "선인장에 닿아 사망하면 달성.",
  death_starve: (_) => "허기가 다 떨어져 아사하면 달성.",
  death_void: (_) => "공허(맵 밖)에 떨어져 사망하면 달성.",
  death_magic: (_) => "독, 중독, 마법 등 마법 피해로 사망하면 달성.",
  death_mob: (_) => "몹의 공격으로 사망하면 달성.",
  death_lightning: (_) => "낙뢰에 맞아 사망하면 달성.",
  // 이동 거리
  travel_1: (n) => `총 이동 거리 ${fmt(n)}블록을 달성.`,
  travel_2: (n) => `총 이동 거리 ${fmt(n)}블록을 달성.`,
  travel_3: (n) => `총 이동 거리 ${fmt(n)}블록을 달성.`,
  travel_4: (n) => `총 이동 거리 ${fmt(n)}블록을 달성.`,
  nether_visit: (_) => "네더 차원에 처음 입장하면 달성.",
  end_visit: (_) => "엔드 차원에 처음 입장하면 달성.",
  boat_ride: (n) => `보트 탑승 상태로 ${fmt(n)}블록 이동하면 달성.`,
  horse_ride: (n) => `말·당나귀·노새 탑승 상태로 ${fmt(n)}블록 이동하면 달성.`,
  minecart_ride: (n) => `광산 수레 탑승 상태로 ${fmt(n)}블록 이동하면 달성.`,
  portal_use_10: (n) => `네더 또는 엔드 포탈을 누적 ${fmt(n)}회 사용하면 달성.`,
  portal_use_100: (n) => `네더 또는 엔드 포탈을 누적 ${fmt(n)}회 사용하면 달성.`,
  nether_walk_10000: (n) => `네더 차원에서 누적 ${fmt(n)}블록 이동하면 달성.`,
  end_walk_10000: (n) => `엔드 차원에서 누적 ${fmt(n)}블록 이동하면 달성.`,
  sleep_in_nether: (_) => "네더에서 침대를 우클릭해 사용을 시도하면 달성.",
  respawn_anchor: (_) => "네더에서 리스폰 앵커를 충전하거나 스폰 지점으로 설정하면 달성.",
  map_use: (_) => "지도를 처음 인벤토리에 넣거나 손에 들면 달성.",
  compass_use: (_) => "나침반을 처음 인벤토리에 넣거나 손에 들면 달성.",
  lodestone: (_) => "자화된 나침반을 처음 인벤토리에 넣거나 손에 들면 달성.",
  book_write: (_) => "책과 깃펜을 작성한 뒤 서명하면 달성.",
  rename_item: (_) => "모루 결과 슬롯에서 이름이 바뀐 아이템을 꺼내면 달성.",
  // 플레이타임
  playtime_1: (n) => `누적 플레이타임 ${fmtSec(n)}을 달성.`,
  playtime_2: (n) => `누적 플레이타임 ${fmtSec(n)}을 달성.`,
  playtime_3: (n) => `누적 플레이타임 ${fmtSec(n)}을 달성.`,
  playtime_4: (n) => `누적 플레이타임 ${fmtSec(n)}을 달성.`,
  night_owl: (n) => `새벽 0~4시 사이에 서버에 있었던 날이 ${fmt(n)}번 이상이면 달성. 같은 날짜에는 1회만 집계.`,
  night_owl_2: (n) => `새벽 0~4시 사이에 서버에 있었던 날이 ${fmt(n)}번 이상이면 달성. 같은 날짜에는 1회만 집계.`,
  early_bird: (n) => `오전 6~8시 사이에 서버에 있었던 날이 ${fmt(n)}번 이상이면 달성. 같은 날짜에는 1회만 집계.`,
  // 벌목
  wood_1: (n) => `통나무를 ${fmt(n)}개 채취하면 달성.`,
  wood_2: (n) => `통나무를 ${fmt(n)}개 채취하면 달성.`,
  wood_3: (n) => `통나무를 ${fmt(n)}개 채취하면 달성.`,
  wood_4: (n) => `통나무를 ${fmt(n)}개 채취하면 달성.`,
  wood_5: (n) => `통나무를 ${fmt(n)}개 채취하면 달성.`,
  wood_6: (n) => `통나무를 ${fmt(n)}개 채취하면 달성.`,
  // 농업
  farm_1: (n) => `농작물을 ${fmt(n)}개 수확하면 달성.`,
  farm_2: (n) => `농작물을 ${fmt(n)}개 수확하면 달성.`,
  farm_3: (n) => `농작물을 ${fmt(n)}개 수확하면 달성.`,
  farm_4: (n) => `농작물을 ${fmt(n)}개 수확하면 달성.`,
  farm_5: (n) => `농작물을 ${fmt(n)}개 수확하면 달성.`,
  // 요리
  cook_1: (n) => `화로에서 음식을 ${fmt(n)}개 조리하면 달성.`,
  cook_2: (n) => `화로에서 음식을 ${fmt(n)}개 조리하면 달성.`,
  cook_3: (n) => `화로에서 음식을 ${fmt(n)}개 조리하면 달성.`,
  bed_first: (_) => "침대 수면을 처음 완료하면 달성.",
  no_sleep: (n) => `침대를 사용하지 않고 밤을 ${fmt(n)}번 넘기면 달성.`,
  die_in_bed: (_) => "침대 2블록 이내에서 사망하면 달성.",
  milk_drink: (n) => `우유를 ${fmt(n)}번 마시면 달성.`,
  bread_eat: (n) => `빵을 ${fmt(n)}번 먹으면 달성.`,
  apples: (n) => `사과를 ${fmt(n)}번 먹으면 달성.`,
  golden_apples: (n) => `황금 사과를 ${fmt(n)}번 먹으면 달성.`,
  enchanted_golden_apple: (_) => "마법 부여된 황금 사과를 처음 먹으면 달성.",
  eat_rotten_flesh: (n) => `썩은 고기를 ${fmt(n)}번 먹으면 달성.`,
  eat_spider_eye: (_) => "거미 눈을 처음 먹으면 달성.",
  breed_animal: (n) => `동물 교배를 누적 ${fmt(n)}회 성공하면 달성.`,
  tame_wolf: (_) => "늑대를 처음 길들이면 달성.",
  tame_cat: (_) => "고양이를 처음 길들이면 달성.",
  animal_hater: (n) => `길들인 늑대나 고양이를 ${fmt(n)}번 공격하면 달성.`,
  cure_villager: (_) => "좀비 주민을 치료하면 달성.",
  snowball_throw: (n) => `눈덩이를 ${fmt(n)}번 던지면 달성.`,
  trident_throw: (n) => `삼지창을 ${fmt(n)}번 던지면 달성.`,
  crossbow_use: (n) => `석궁을 ${fmt(n)}번 발사하면 달성.`,
  // 위더
  wither_1: (n) => `위더를 ${fmt(n)}마리 처치하면 달성.`,
  wither_2: (n) => `위더를 ${fmt(n)}마리 처치하면 달성.`,
  wither_3: (n) => `위더를 ${fmt(n)}마리 처치하면 달성.`,
  wither_4: (n) => `위더를 ${fmt(n)}마리 처치하면 달성.`,
  // 활 처치
  bow_1: (n) => `활(삼지창 제외)로 몹을 ${fmt(n)}마리 처치하면 달성.`,
  bow_2: (n) => `활(삼지창 제외)로 몹을 ${fmt(n)}마리 처치하면 달성.`,
  shield_block: (n) => `방패로 피해를 ${fmt(n)}회 차단하면 달성.`,
  shield_block_500: (n) => `방패로 피해를 ${fmt(n)}회 차단하면 달성.`,
  totem_use: (n) => `불사의 토템이 ${fmt(n)}회 발동되면 달성.`,
  totem_use_5: (n) => `불사의 토템이 ${fmt(n)}회 발동되면 달성.`,
  // 크리티컬
  crit_1: (n) => `크리티컬 히트(공중에서 적 공격) ${fmt(n)}회를 달성.`,
  // PVP
  pvp_1: (n) => `다른 플레이어를 ${fmt(n)}명 처치하면 달성.`,
  pvp_2: (n) => `다른 플레이어를 ${fmt(n)}명 처치하면 달성.`,
  pvp_3: (n) => `다른 플레이어를 ${fmt(n)}명 처치하면 달성.`,
  pvp_4: (n) => `다른 플레이어를 ${fmt(n)}명 처치하면 달성.`,
  pvp_5: (n) => `다른 플레이어를 ${fmt(n)}명 처치하면 달성.`,
  pvp_pentakill: (_) => "10분 이내에 다른 플레이어를 5명 연속 처치하면 달성.",
  pvp_revenge: (_) => "나를 죽인 플레이어에게 복수에 성공하면 달성.",
  // 탐험 (깊이/높이)
  depth_y0: (_) => "Y 좌표 0 이하 지점에 처음 도달하면 달성.",
  "depth_y-50": (_) => "Y 좌표 -50 이하 지점에 처음 도달하면 달성.",
  "depth_y-64": (_) => "Y 좌표 -64(지하 최저층)에 처음 도달하면 달성.",
  height_y256: (_) => "Y 좌표 256 이상 지점에 처음 도달하면 달성.",
  height_y320: (_) => "Y 좌표 320(지상 최고층)에 처음 도달하면 달성.",
  // 바이옴 탐험
  biome_desert: (_) => "사막 바이옴을 처음 방문하면 달성.",
  biome_jungle: (_) => "정글 바이옴을 처음 방문하면 달성.",
  biome_snow: (_) => "설원 바이옴을 처음 방문하면 달성.",
  biome_mushroom: (_) => "버섯섬 바이옴을 처음 방문하면 달성.",
  biome_mangrove: (_) => "맹그로브 늪 바이옴을 처음 방문하면 달성.",
  biome_cherry: (_) => "벚꽃 숲 바이옴을 처음 방문하면 달성.",
  biome_deep_ocean: (_) => "심해 바이옴을 처음 방문하면 달성.",
  // 특수 조건
  cruise_24h: (_) => "로그아웃 없이 24시간 연속 접속하면 달성.",
  consecutive_days_7: (n) => `${fmt(n)}일 연속으로 서버에 접속하면 달성.`,
  consecutive_days_30: (n) => `${fmt(n)}일 연속으로 서버에 접속하면 달성.`,
  weekend_6h: (_) => "같은 주말(토~일) 동안 6시간 이상 플레이하면 달성.",
  noob_death: (_) => "누적 플레이타임 3분 이내에 사망하면 달성.",
  thirst_zero: (_) => "처음으로 갈증이 0이 되면 달성.",
  thirst_death: (_) => "갈증 때문에 사망하면 달성.",
  thirst_oasis: (_) => "사막·악지에서 갈증이 0이 되지 않고 1시간을 보내면 달성.",
  thirst_rain: (n) => `비를 맞으며 하늘을 보고 마신 물로 갈증을 ${fmt(n)} 채우면 달성.`,
  phoenix: (n) => `빈사 상태에서 적을 처치하거나 극적으로 생존한 경험이 ${fmt(n)}번이면 달성.`,
  coward: (n) => `피해를 입은 직후 5초 이내에 로그아웃한 적이 ${fmt(n)}번 이상이면 달성.`,
  murder_witness: (n) => `다른 플레이어가 사망한 장면을 20블록 이내에서 ${fmt(n)}번 목격하면 달성.`,
  beggar_death: (_) => "인벤토리가 완전히 비어 있는 상태로 사망하면 달성.",
  lv30_death: (_) => "경험치 레벨 30 이상인 상태로 사망하면 달성.",
  beast_heart: (_) => "빈사 상태(체력 매우 낮음)에서 몹을 처치하면 달성.",
  spawn_death: (_) => "스폰 지점 10블록 이내에서 사망하면 달성.",
  full_inv_drop: (_) => "인벤토리가 꽉 찬 상태에서 아이템을 버리면 달성.",
  night_worker: (n) => `야간(게임 내 밤 시간) 누적 플레이타임 ${fmtSec(n)}을 달성.`,
  afk_5min: (_) => "5분 이상 아무 행동도 하지 않으면 달성.",
  buddy_30h: (n) => `특정 플레이어와 같이 접속해 있는 시간이 ${fmtSec(n)} 이상이면 달성.`,
  greeter: (n) => `신규 등록 플레이어 입장 시 20블록 이내에 있었던 횟수가 ${fmt(n)}번이면 달성.`,
  lava_diamond: (_) => "용암 3블록 이내에서 다이아몬드 광석을 채굴하면 달성.",
  bare_hand_kill: (n) => `맨손으로 몹을 ${fmt(n)}마리 처치하면 달성.`,
  first_night: (_) => "누적 플레이타임 20분을 사망 없이 달성하면 달성.",
  lonely_death: (_) => "주변 20블록 이내에 다른 플레이어가 없는 상태로 사망하면 달성.",
  dark_child: (_) => "빛이 거의 없는 어두운 곳(밝기 3 이하)에서 5분 연속으로 있으면 달성.",
  superman: (_) => "엘리트라를 착용하고 처음으로 비행을 시작하면 달성.",
  full_inv_death: (_) => "keepInventory가 꺼진 상태에서 인벤토리가 꽉 찬 채로 사망하면 달성.",
  bounce: (n) => `점프를 ${fmt(n)}번 달성.`,
  sneak_30s: (_) => "웅크리기를 30초 이상 유지하면 달성.",
  dizzy: (_) => "같은 방향으로 연속 4바퀴(1,440도) 이상 회전하면 달성.",
  creeper_explode: (n) => `크리퍼 폭발로 피해를 ${fmt(n)}회 입으면 달성.`,
  tnt_self: (_) => "자신이 기폭한 TNT 폭발로 사망하면 달성.",
  arrow_self: (_) => "자신이 쏜 화살에 자신이 맞으면 달성.",
  fall_300: (_) => "300블록 이상 낙하 거리로 추락사하면 달성.",
  sculk_sensor: (n) => `스컬크 센서가 작동할 때 10블록 이내에 ${fmt(n)}회 있으면 달성.`,
  warden_encounter: (_) => "워든이 해당 플레이어를 타겟으로 설정하면 달성.",
  same_spot_death: (_) => "이전 사망 위치로부터 5블록 이내에서 다시 사망하면 달성.",
  zero_damage_boss: (_) => "드래곤 또는 위더를 처치하는 순간 최대 체력을 유지하고 있으면 달성.",
  killed_by_baby: (_) => "아기 몹에게 사망하면 달성.",
  kill_passive_with_tnt: (_) => "TNT 폭발로 수동적인 몹을 처치하면 달성.",
  shovel_while_rain: (n) => `비가 내리는 야외에서 삽으로 블록을 ${fmt(n)}개 파괴하면 달성.`,
  talk_during_death: (_) => "채팅 입력 후 3초 이내에 사망하면 달성.",
  open_inventory_death: (_) => "인벤토리가 열려 있는 상태에서 사망하면 달성.",
  ride_strider: (n) => `스트라이더를 타고 용암 위를 ${fmt(n)}블록 이동하면 달성.`,
  killed_by_falling_anvil: (_) => "떨어지는 모루에 맞아 사망하면 달성.",
  throw_egg_1000: (n) => `달걀을 ${fmt(n)}번 던지면 달성.`,
  log_in_on_fire: (_) => "로그인 직후 불이 붙은 상태이면 달성.",
  starve_full_inv: (_) => "인벤토리에 음식이 있는 채로 아사하면 달성.",
  log_out_in_lava: (_) => "용암 속에서 로그아웃하면 달성.",
  eat_everything: (n) => `서로 다른 음식 종류를 ${fmt(n)}가지 이상 먹으면 달성.`,
  sprint_into_wall: (n) => `스프린트 중 벽에 ${fmt(n)}번 부딪히면 달성.`,
  throw_away_diamond: (_) => "다이아몬드를 바닥에 버리면 달성.",
  pet_creeper: (n) => `크리퍼 폭발 중심 1블록 이내에서 살아남은 횟수가 ${fmt(n)}번이면 달성.`,
  logout_in_air: (n) => `공중에 떠 있는 상태로 로그아웃한 횟수가 ${fmt(n)}번이면 달성.`,
  gravel_head: (_) => "자갈 또는 모래에 머리가 파묻혀 질식사하면 달성.",
  dig_straight_down: (_) => "직하방으로 파다가 용암 또는 공허에 빠져 사망하면 달성.",
  kill_in_water: (n) => `물속에서 몹을 ${fmt(n)}마리 처치하면 달성.`,
  hit_while_eating: (n) => `음식을 먹는 도중 피해를 ${fmt(n)}번 받으면 달성.`,
  door_spam: (_) => "1분 이내에 문을 20번 이상 열고 닫으면 달성.",
  bed_rejected: (n) => `낮 시간에 침대 사용을 ${fmt(n)}번 시도하면 달성.`,
  wrong_tool: (n) => `맨손으로 도구가 필요한 블록을 ${fmt(n)}개 파괴하면 달성.`,
  respawn_slow: (_) => "사망 후 30초 이상 지나서 리스폰하면 달성.",
  helmet_swap_10: (_) => "1분 이내에 투구를 10번 갈아끼우면 달성.",
  sneak_unsnek: (_) => "다른 플레이어 근처에서 3초 안에 웅크렸다 일어서기를 5회 반복하면 달성.",
  talk_to_self: (n) => `혼자 접속한 상태에서 채팅을 ${fmt(n)}번 입력하면 달성.`,
  same_message: (_) => "같은 채팅 메시지를 5회 연속 입력하면 달성.",
  stare_at_wall: (_) => "이동하지 않고 1블록 앞 벽을 5분 연속 바라보면 달성.",
  kill_own_pet: (_) => "자신이 길들인 동물을 직접 처치하면 달성.",
  look_up_5min: (_) => "하늘만 보는 각도로 5분 연속 시선을 유지하면 달성.",
  look_down_5min: (_) => "땅만 보는 각도로 5분 연속 시선을 유지하면 달성.",
  swap_hotbar: (_) => "1초 이내에 핫바 9칸을 모두 거치면 달성.",
  inventory_open_1000: (n) => `플레이어 인벤토리를 ${fmt(n)}번 열면 달성.`,
  place_break_same: (_) => "같은 좌표에 블록을 놓고 부수는 행동을 10회 연속 반복하면 달성.",
  afk_stare_player: (_) => "다른 플레이어를 3분 연속 시야에 유지하면 달성.",
  login_logout_fast: (_) => "1분 이내에 접속을 3번 반복하면 달성.",
  attack_passive: (_) => "수동적인 몹 처치 수가 비수동적 몹보다 크게 많은 상태로 50마리 이상 처치하면 달성.",
  stand_rain_5min: (_) => "비가 내리는 야외에서 5분 연속 같은 자리에 서 있으면 달성.",
  // 주민 거래 횟수
  trade_count_1: (n) => `주민 또는 행상인과 거래를 ${fmt(n)}회 달성.`,
  trade_count_2: (n) => `주민 또는 행상인과 거래를 ${fmt(n)}회 달성.`,
  trade_count_3: (n) => `주민 또는 행상인과 거래를 ${fmt(n)}회 달성.`,
  trade_count_4: (n) => `주민 또는 행상인과 거래를 ${fmt(n)}회 달성.`,
  trade_count_5: (n) => `주민 또는 행상인과 거래를 ${fmt(n)}회 달성.`,
  trade_count_6: (n) => `주민 또는 행상인과 거래를 ${fmt(n)}회 달성.`,
  // 점수
  score_1000: (n) => `누적 점수 ${fmt(n)}점을 달성.`,
  score_10000: (n) => `누적 점수 ${fmt(n)}점을 달성.`,
  score_100000: (n) => `누적 점수 ${fmt(n)}점을 달성.`,
  // 컴백
  comeback_3d: (_) => "마지막 접속으로부터 3일 이상 7일 미만 지난 후 복귀하면 달성.",
  comeback_7d: (_) => "마지막 접속으로부터 7일 이상 14일 미만 지난 후 복귀하면 달성.",
  comeback_14d: (_) => "마지막 접속으로부터 14일 이상 지난 후 복귀하면 달성.",
  // 무사고
  no_death_week: (_) => "사망 없이 누적 플레이타임 7일(인게임 시간)을 달성.",
  // 전역
  all_achievements: (_) => "전체 업적의 75% 이상을 달성."
};

function buildDescription(id: string, statKey: string, threshold: number) {
  const template = achievementTemplates[id];
  if (template) return template(threshold);
  const label = statLabels[statKey] ?? statKey;
  return `${label} ${formatThreshold(threshold)} 달성 업적`;
}

function parseDefinitions(): AchievementDefinition[] {
  if (!existsSync(defsPath)) {
    return [];
  }

  const source = readFileSync(defsPath, "utf8");
  const matches = source.matchAll(
    /add\(defs,\s*"([^"]+)",\s*"((?:[^"\\]|\\.)+)",\s*"([^"]+)",\s*([^,]+),\s*([^)]+)\);/g
  );

  const definitions: AchievementDefinition[] = [];
  let order = 0;

  for (const match of matches) {
    const [, id, rawName, statKey, thresholdExpr, pointsExpr] = match;
    // Java string escapes such as \" in a name.
    const name = rawName.replace(/\\(.)/g, "$1");
    if (id === "all_achievements") {
      continue;
    }

    const threshold = parseNumericExpression(thresholdExpr);
    const points = parseNumericExpression(pointsExpr);

    definitions.push({
      id,
      name,
      statKey,
      threshold,
      points,
      order: order++,
      description: buildDescription(id, statKey, threshold)
    });
  }

  return definitions;
}

const definitions = parseDefinitions();

export function getAchievementDefinitions() {
  return definitions;
}

export function getAchievementDefinitionMap() {
  return new Map(definitions.map((definition) => [definition.id, definition]));
}

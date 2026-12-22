# 업적 목록

> 이 문서는 `AchievementDefs.java`의 업적 ID 기준으로 정리합니다.
> 업적 이름은 코드에서 직접 수정될 수 있으므로 여기에 포함하지 않습니다.
> 채굴·벌목·블록 파괴 업적은 플레이어가 직접 설치한 블록을 세지 않습니다.
> PvP 업적은 같은 상대를 5분 안에 다시 처치하면 세지 않습니다.
> 보이스 업적(`voice_*`)은 서버에 Simple Voice Chat이 있을 때만 집계합니다.

## 범례

| 항목 | 설명 |
|------|------|
| ID | `AchievementDefs.DEFS` 맵의 키 |
| stat | `player_stats` 테이블의 `stat_key` |
| threshold | 달성 기준값 (stat >= threshold 시 달성) |
| points | 달성 시 획득 점수 (최초 달성자는 2배) |

---

## 블럭 파괴

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `block_break_2` | `block_break` | 100 | 50 | 블록을 100개 파괴하면 달성. |
| `block_break_3` | `block_break` | 1,000 | 150 | 블록을 1,000개 파괴하면 달성. |
| `block_break_4` | `block_break` | 3,000 | 500 | 블록을 3,000개 파괴하면 달성. |
| `block_break_5` | `block_break` | 10,000 | 1,500 | 블록을 10,000개 파괴하면 달성. |
| `block_break_6` | `block_break` | 30,000 | 5,000 | 블록을 30,000개 파괴하면 달성. |

## 석탄

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `coal_1` | `coal_mine` | 1 | 10 | 석탄 광석을 1개 채굴하면 달성. |
| `coal_2` | `coal_mine` | 500 | 120 | 석탄 광석을 500개 채굴하면 달성. |
| `coal_3` | `coal_mine` | 3,000 | 600 | 석탄 광석을 3,000개 채굴하면 달성. |
| `coal_4` | `coal_mine` | 20,000 | 2,500 | 석탄 광석을 20,000개 채굴하면 달성. |

## 구리

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `copper_1` | `copper_mine` | 1 | 10 | 구리 광석을 1개 채굴하면 달성. |
| `copper_2` | `copper_mine` | 200 | 120 | 구리 광석을 200개 채굴하면 달성. |
| `copper_3` | `copper_mine` | 1,500 | 600 | 구리 광석을 1,500개 채굴하면 달성. |
| `copper_4` | `copper_mine` | 8,000 | 2,500 | 구리 광석을 8,000개 채굴하면 달성. |

## 레드스톤

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `redstone_1` | `redstone_mine` | 1 | 15 | 레드스톤 광석을 1개 채굴하면 달성. |
| `redstone_2` | `redstone_mine` | 500 | 120 | 레드스톤 광석을 500개 채굴하면 달성. |
| `redstone_3` | `redstone_mine` | 3,000 | 600 | 레드스톤 광석을 3,000개 채굴하면 달성. |
| `redstone_4` | `redstone_mine` | 20,000 | 2,500 | 레드스톤 광석을 20,000개 채굴하면 달성. |

## 청금석

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `lapis_2` | `lapis_mine` | 500 | 120 | 청금석 광석을 500개 채굴하면 달성. |
| `lapis_3` | `lapis_mine` | 3,000 | 600 | 청금석 광석을 3,000개 채굴하면 달성. |
| `lapis_4` | `lapis_mine` | 20,000 | 2,500 | 청금석 광석을 20,000개 채굴하면 달성. |

## 철

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `iron_1` | `iron_mine` | 1 | 20 | 철 광석을 1개 채굴하면 달성. |
| `iron_2` | `iron_mine` | 50 | 80 | 철 광석을 50개 채굴하면 달성. |
| `iron_4` | `iron_mine` | 500 | 500 | 철 광석을 500개 채굴하면 달성. |
| `iron_5` | `iron_mine` | 1,000 | 1,000 | 철 광석을 1,000개 채굴하면 달성. |
| `iron_6` | `iron_mine` | 3,000 | 2,500 | 철 광석을 3,000개 채굴하면 달성. |
| `iron_7` | `iron_mine` | 10,000 | 6,000 | 철 광석을 10,000개 채굴하면 달성. |

## 금

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `gold_1` | `gold_mine` | 1 | 20 | 금 광석을 1개 채굴하면 달성. |
| `gold_2` | `gold_mine` | 50 | 80 | 금 광석을 50개 채굴하면 달성. |
| `gold_4` | `gold_mine` | 500 | 500 | 금 광석을 500개 채굴하면 달성. |
| `gold_5` | `gold_mine` | 1,000 | 1,000 | 금 광석을 1,000개 채굴하면 달성. |
| `gold_6` | `gold_mine` | 3,000 | 2,500 | 금 광석을 3,000개 채굴하면 달성. |
| `gold_7` | `gold_mine` | 10,000 | 6,000 | 금 광석을 10,000개 채굴하면 달성. |

## 다이아몬드

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `diamond_1` | `diamond_mine` | 1 | 50 | 다이아몬드 광석을 1개 채굴하면 달성. |
| `diamond_2` | `diamond_mine` | 10 | 150 | 다이아몬드 광석을 10개 채굴하면 달성. |
| `diamond_3` | `diamond_mine` | 50 | 400 | 다이아몬드 광석을 50개 채굴하면 달성. |
| `diamond_4` | `diamond_mine` | 100 | 800 | 다이아몬드 광석을 100개 채굴하면 달성. |
| `diamond_5` | `diamond_mine` | 500 | 2,500 | 다이아몬드 광석을 500개 채굴하면 달성. |
| `diamond_6` | `diamond_mine` | 1,000 | 5,000 | 다이아몬드 광석을 1,000개 채굴하면 달성. |
| `diamond_7` | `diamond_mine` | 3,000 | 12,000 | 다이아몬드 광석을 3,000개 채굴하면 달성. |

## 에메랄드

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `emerald_1` | `emerald_mine` | 1 | 50 | 에메랄드 광석을 1개 채굴하면 달성. |
| `emerald_2` | `emerald_mine` | 30 | 250 | 에메랄드 광석을 30개 채굴하면 달성. |
| `emerald_3` | `emerald_mine` | 300 | 1,500 | 에메랄드 광석을 300개 채굴하면 달성. |
| `emerald_4` | `emerald_mine` | 2,000 | 5,000 | 에메랄드 광석을 2,000개 채굴하면 달성. |

## 네더라이트

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `netherite_1` | `netherite_mine` | 1 | 300 | 고대 잔해를 1개 채굴하면 달성. |
| `netherite_2` | `netherite_mine` | 10 | 800 | 고대 잔해를 10개 채굴하면 달성. |
| `netherite_3` | `netherite_mine` | 50 | 3,500 | 고대 잔해를 50개 채굴하면 달성. |
| `netherite_4` | `netherite_mine` | 120 | 12,000 | 고대 잔해를 120개 채굴하면 달성. |

## 보호구 착용

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `armor_first` | `armor_equip` | 1 | 10 | 갑옷 슬롯 중 하나에 처음 갑옷을 착용하면 달성. |
| `full_armor` | `full_armor` | 1 | 50 | 머리·몸통·다리·발 4칸 모두 갑옷을 착용하면 달성. |
| `full_iron_armor` | `full_iron_armor` | 1 | 120 | 철 갑옷 풀셋을 착용하면 달성. |
| `full_diamond_armor` | `full_diamond_armor` | 1 | 400 | 다이아몬드 갑옷 풀셋을 착용하면 달성. |
| `full_netherite_armor` | `full_netherite_armor` | 1 | 1,500 | 네더라이트 갑옷 풀셋을 착용하면 달성. |
| `pumpkin_head` | `pumpkin_head` | 1 | 30 | 조각된 호박을 머리에 착용하면 달성. |
| `mob_head` | `mob_head` | 1 | 50 | 몹 머리 계열 블록을 머리에 착용하면 달성. |
| `armor_durability` | `armor_durability` | 1 | 80 | 착용 중인 갑옷 중 하나의 남은 내구도가 10 이하가 되면 달성. |
| `turtle_helmet` | `turtle_helmet` | 1 | 50 | 거북 등껍질 투구를 착용하면 달성. |
| `full_enchant_armor` | `full_enchant_armor` | 1 | 1,000 | 착용 중인 4개 갑옷 슬롯 모두에 인챈트가 붙어 있으면 달성. |

## 인챈트/모루/숫돌

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `first_enchant` | `enchant_count` | 1 | 20 | 인챈트를 처음 1회 성공하면 달성. |
| `enchant_lv30` | `enchant_lv30` | 1 | 120 | 30레벨 비용 인챈트를 처음 성공하면 달성. |
| `enchant_100` | `enchant_count` | 100 | 250 | 인챈트를 누적 100회 하면 달성. |
| `enchant_500` | `enchant_count` | 500 | 1,000 | 인챈트를 누적 500회 하면 달성. |
| `silk_touch` | `silk_touch` | 1 | 150 | 실크터치 인챈트가 붙은 아이템을 처음 획득하면 달성. |
| `fortune_3` | `fortune_3` | 1 | 150 | 행운 III 인챈트가 붙은 아이템을 처음 획득하면 달성. |
| `mending` | `mending` | 1 | 250 | 수선 인챈트가 붙은 아이템을 처음 획득하면 달성. |
| `sharpness_5` | `sharpness_5` | 1 | 150 | 날카로움 V 인챈트가 붙은 아이템을 처음 획득하면 달성. |
| `protection_4` | `protection_4` | 1 | 150 | 보호 IV 인챈트가 붙은 갑옷을 처음 획득하면 달성. |
| `anvil_use` | `anvil_use` | 50 | 150 | 모루를 누적 50회 사용하면 달성. |
| `grindstone_use` | `grindstone_use` | 20 | 120 | 숫돌로 인챈트를 누적 20회 제거하면 달성. |

## 벌목

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `wood_1` | `wood_chop` | 1 | 10 | 통나무를 1개 채취하면 달성. |
| `wood_2` | `wood_chop` | 100 | 80 | 통나무를 100개 채취하면 달성. |
| `wood_3` | `wood_chop` | 500 | 250 | 통나무를 500개 채취하면 달성. |
| `wood_4` | `wood_chop` | 2,000 | 800 | 통나무를 2,000개 채취하면 달성. |
| `wood_5` | `wood_chop` | 5,000 | 2,500 | 통나무를 5,000개 채취하면 달성. |
| `wood_6` | `wood_chop` | 15,000 | 6,000 | 통나무를 15,000개 채취하면 달성. |

## 농업

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `farm_1` | `farm_harvest` | 1 | 10 | 농작물을 1개 수확하면 달성. |
| `farm_2` | `farm_harvest` | 100 | 80 | 농작물을 100개 수확하면 달성. |
| `farm_3` | `farm_harvest` | 1,000 | 300 | 농작물을 1,000개 수확하면 달성. |
| `farm_4` | `farm_harvest` | 4,000 | 1,500 | 농작물을 4,000개 수확하면 달성. |
| `farm_5` | `farm_harvest` | 20,000 | 5,000 | 농작물을 20,000개 수확하면 달성. |

## 요리

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `cook_1` | `cook_count` | 1 | 20 | 화로·훈연기·조리 냄비에서 구운 음식을 1개 꺼내면 달성. |
| `cook_2` | `cook_count` | 60 | 150 | 화로·훈연기·조리 냄비에서 구운 음식을 60개 꺼내면 달성. |
| `cook_3` | `cook_count` | 300 | 800 | 화로·훈연기·조리 냄비에서 구운 음식을 300개 꺼내면 달성. |

## 수면/음식/동물/아이템 사용

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `bed_first` | `bed_sleep` | 1 | 15 | 침대 수면을 처음 완료하면 달성. |
| `no_sleep` | `no_sleep_count` | 20 | 500 | [게임 시간] 침대를 사용하지 않고 밤을 20번 넘기면 달성. |
| `die_in_bed` | `die_in_bed` | 1 | 60 | 침대 2블록 이내에서 사망하면 달성. |
| `milk_drink` | `milk_drink` | 50 | 50 | 우유를 50번 마시면 달성. |
| `bread_eat` | `bread_eat` | 100 | 80 | 빵을 100번 먹으면 달성. |
| `apples` | `apple_eat` | 100 | 80 | 사과를 100번 먹으면 달성. |
| `golden_apples` | `golden_apple_eat` | 10 | 150 | 황금 사과를 10번 먹으면 달성. |
| `enchanted_golden_apple` | `enchanted_apple_eat` | 1 | 300 | 마법 부여된 황금 사과를 처음 먹으면 달성. |
| `eat_rotten_flesh` | `rotten_flesh_eat` | 10 | 50 | 썩은 고기를 10번 먹으면 달성. |
| `eat_spider_eye` | `spider_eye_eat` | 1 | 50 | 거미 눈을 처음 먹으면 달성. |
| `breed_animal` | `breed_count` | 50 | 120 | 동물 교배를 누적 50회 성공하면 달성. |
| `tame_wolf` | `tame_wolf` | 1 | 80 | 늑대를 처음 길들이면 달성. |
| `tame_cat` | `tame_cat` | 1 | 80 | 고양이를 처음 길들이면 달성. |
| `animal_hater` | `animal_hater` | 5 | 60 | 길들인 늑대나 고양이를 5번 공격하면 달성. |
| `cure_villager` | `cure_villager` | 1 | 200 | 좀비 주민을 치료하면 달성. |
| `snowball_throw` | `snowball_throw` | 100 | 80 | 눈덩이를 100번 던지면 달성. |
| `trident_throw` | `trident_throw` | 50 | 150 | 삼지창을 50번 던지면 달성. |
| `crossbow_use` | `crossbow_fire` | 300 | 250 | 석궁을 300번 발사하면 달성. |

## 일반 몹 처치

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `mob_kill_1` | `mob_kill` | 1 | 10 | 몹을 1마리 처치하면 달성. |
| `mob_kill_2` | `mob_kill` | 50 | 80 | 몹을 50마리 처치하면 달성. |
| `mob_kill_3` | `mob_kill` | 200 | 300 | 몹을 200마리 처치하면 달성. |
| `mob_kill_4` | `mob_kill` | 500 | 800 | 몹을 500마리 처치하면 달성. |
| `mob_kill_5` | `mob_kill` | 1,500 | 2,500 | 몹을 1,500마리 처치하면 달성. |
| `mob_kill_6` | `mob_kill` | 4,000 | 6,000 | 몹을 4,000마리 처치하면 달성. |
| `mob_kill_7` | `mob_kill` | 10,000 | 15,000 | 몹을 10,000마리 처치하면 달성. |

## 특정 몹 처치

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `kill_chicken` | `chicken_kill` | 100 | 80 | 닭을 100마리 처치하면 달성. |
| `kill_cow` | `cow_kill` | 100 | 80 | 소 또는 버섯소를 100마리 처치하면 달성. |
| `kill_creeper` | `creeper_kill` | 50 | 150 | 크리퍼를 50마리 처치하면 달성. |
| `kill_enderman` | `enderman_kill` | 50 | 200 | 엔더맨을 50마리 처치하면 달성. |
| `kill_ghast` | `ghast_kill` | 20 | 300 | 가스트를 20마리 처치하면 달성. |
| `kill_elder_guardian` | `elder_guardian_kill` | 1 | 1,000 | 엘더 가디언을 처음 처치하면 달성. |
| `warden_kill` | `warden_kill` | 1 | 2,500 | 워든을 처음 처치하면 달성. |

## 엔더 드래곤

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `dragon_1` | `dragon_kill` | 1 | 1,500 | 엔더 드래곤을 1마리 처치하면 달성. |
| `dragon_2` | `dragon_kill` | 2 | 2,500 | 엔더 드래곤을 2마리 처치하면 달성. |
| `dragon_3` | `dragon_kill` | 5 | 5,000 | 엔더 드래곤을 5마리 처치하면 달성. |
| `dragon_4` | `dragon_kill` | 10 | 12,000 | 엔더 드래곤을 10마리 처치하면 달성. |

## 위더 처치

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `wither_1` | `wither_kill` | 1 | 1,200 | 위더를 1마리 처치하면 달성. |
| `wither_2` | `wither_kill` | 5 | 3,000 | 위더를 5마리 처치하면 달성. |
| `wither_3` | `wither_kill` | 20 | 8,000 | 위더를 20마리 처치하면 달성. |
| `wither_4` | `wither_kill` | 30 | 12,000 | 위더를 30마리 처치하면 달성. |

## 활 처치

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `bow_1` | `bow_kill` | 50 | 300 | 활(삼지창 제외)로 몹을 50마리 처치하면 달성. |
| `bow_2` | `bow_kill` | 500 | 2,500 | 활(삼지창 제외)로 몹을 500마리 처치하면 달성. |

## 방어/생존

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `shield_block` | `shield_block` | 1 | 50 | 방패로 피해를 1회 차단하면 달성. |
| `shield_block_500` | `shield_block` | 500 | 350 | 방패로 피해를 500회 차단하면 달성. |
| `totem_use` | `totem_use` | 1 | 200 | 불사의 토템이 1회 발동되면 달성. |
| `totem_use_5` | `totem_use` | 5 | 600 | 불사의 토템이 5회 발동되면 달성. |

## 크리티컬

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `crit_1` | `crit_kill` | 1,000 | 1,500 | 크리티컬 히트(공중에서 적 공격) 1,000회를 달성. |

## PVP

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `pvp_1` | `pvp_kill` | 1 | 150 | 다른 플레이어를 1명 처치하면 달성. |
| `pvp_2` | `pvp_kill` | 10 | 700 | 다른 플레이어를 10명 처치하면 달성. |
| `pvp_3` | `pvp_kill` | 50 | 2,500 | 다른 플레이어를 50명 처치하면 달성. |
| `pvp_4` | `pvp_kill` | 100 | 7,000 | 다른 플레이어를 100명 처치하면 달성. |
| `pvp_5` | `pvp_kill` | 400 | 10,000 | 다른 플레이어를 400명 처치하면 달성. |
| `pvp_pentakill` | `pvp_pentakill` | 1 | 2,000 | [현실 시간] 10분 이내에 다른 플레이어를 5명 연속 처치하면 달성. |
| `pvp_revenge` | `pvp_revenge` | 1 | 400 | [현실 시간] 나를 죽인 플레이어에게 10분 이내에 복수에 성공하면 달성. |

## 사망 횟수

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `death_2` | `death_count` | 20 | 50 | 누적 20번 사망하면 달성. |
| `death_3` | `death_count` | 50 | 100 | 누적 50번 사망하면 달성. |
| `death_4` | `death_count` | 100 | 250 | 누적 100번 사망하면 달성. |
| `death_5` | `death_count` | 200 | 500 | 누적 200번 사망하면 달성. |
| `death_6` | `death_count` | 500 | 1,000 | 누적 500번 사망하면 달성. |
| `death_7` | `death_count` | 1,200 | 2,000 | 누적 1,200번 사망하면 달성. |

## 사망 원인별

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `death_fall` | `death_fall` | 1 | 20 | 추락사로 사망하면 달성. |
| `death_drown` | `death_drown` | 1 | 20 | 익사로 사망하면 달성. |
| `death_fire` | `death_fire` | 1 | 20 | 불에 타서 사망하면 달성. |
| `death_lava` | `death_lava` | 1 | 30 | 용암에 빠져 사망하면 달성. |
| `death_explode` | `death_explode` | 1 | 20 | 폭발로 사망하면 달성. |
| `death_cactus` | `death_cactus` | 1 | 30 | 선인장에 닿아 사망하면 달성. |
| `death_starve` | `death_starve` | 1 | 20 | 허기가 다 떨어져 아사하면 달성. |
| `death_void` | `death_void` | 1 | 50 | 공허(맵 밖)에 떨어져 사망하면 달성. |
| `death_magic` | `death_magic` | 1 | 30 | 독, 중독, 마법 등 마법 피해로 사망하면 달성. |
| `death_mob` | `death_mob` | 1 | 15 | 몹의 공격으로 사망하면 달성. |
| `death_lightning` | `death_lightning` | 1 | 200 | 낙뢰에 맞아 사망하면 달성. |

## 탐험

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `travel_1` | `travel_distance` | 1,000 | 20 | 총 이동 거리 1,000블록을 달성. |
| `travel_2` | `travel_distance` | 8,000 | 250 | 총 이동 거리 8,000블록을 달성. |
| `travel_3` | `travel_distance` | 50,000 | 1,500 | 총 이동 거리 50,000블록을 달성. |
| `travel_4` | `travel_distance` | 200,000 | 7,000 | 총 이동 거리 200,000블록을 달성. |
| `nether_visit` | `nether_visit` | 1 | 100 | 네더 차원에 처음 입장하면 달성. |
| `end_visit` | `end_visit` | 1 | 250 | 엔드 차원에 처음 입장하면 달성. |

## 탈것/차원 이동

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `boat_ride` | `boat_distance` | 30,000 | 300 | 보트 탑승 상태로 30,000블록 이동하면 달성. |
| `horse_ride` | `horse_distance` | 10,000 | 250 | 말·당나귀·노새 탑승 상태로 10,000블록 이동하면 달성. |
| `minecart_ride` | `minecart_distance` | 5,000 | 150 | 광산 수레 탑승 상태로 5,000블록 이동하면 달성. |
| `portal_use_10` | `portal_use` | 10 | 80 | 네더 또는 엔드 포탈을 누적 10회 사용하면 달성. |
| `portal_use_100` | `portal_use` | 100 | 300 | 네더 또는 엔드 포탈을 누적 100회 사용하면 달성. |
| `nether_walk_10000` | `nether_distance` | 10,000 | 250 | 네더 차원에서 누적 10,000블록 이동하면 달성. |
| `end_walk_10000` | `end_distance` | 10,000 | 350 | 엔드 차원에서 누적 10,000블록 이동하면 달성. |
| `sleep_in_nether` | `sleep_in_nether` | 1 | 100 | 네더에서 침대를 우클릭해 사용을 시도하면 달성. |
| `respawn_anchor` | `respawn_anchor` | 1 | 80 | 네더에서 리스폰 앵커를 충전하거나 스폰 지점으로 설정하면 달성. |

## 지도/책/도구

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `map_use` | `map_use` | 1 | 20 | 지도를 처음 인벤토리에 넣거나 손에 들면 달성. |
| `compass_use` | `compass_use` | 1 | 20 | 나침반을 처음 인벤토리에 넣거나 손에 들면 달성. |
| `lodestone` | `lodestone` | 1 | 80 | 자화된 나침반을 처음 인벤토리에 넣거나 손에 들면 달성. |
| `book_write` | `book_write` | 1 | 100 | 책과 깃펜을 작성한 뒤 서명하면 달성. |
| `rename_item` | `rename_item` | 1 | 50 | 모루 결과 슬롯에서 이름이 바뀐 아이템을 꺼내면 달성. |

## 탐험 심화 (Y좌표)

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `depth_y0` | `depth_y0` | 1 | 50 | Y 좌표 0 이하 지점에 처음 도달하면 달성. |
| `depth_y-50` | `depth_y-50` | 1 | 150 | Y 좌표 -50 이하 지점에 처음 도달하면 달성. |
| `depth_y-64` | `depth_y-64` | 1 | 400 | Y 좌표 -64(지하 최저층)에 처음 도달하면 달성. |
| `height_y256` | `height_y256` | 1 | 80 | Y 좌표 256 이상 지점에 처음 도달하면 달성. |
| `height_y320` | `height_y320` | 1 | 600 | Y 좌표 320(지상 최고층)에 처음 도달하면 달성. |

## 탐험 심화 (바이옴)

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `biome_desert` | `biome_desert` | 1 | 80 | 사막 바이옴을 처음 방문하면 달성. |
| `biome_jungle` | `biome_jungle` | 1 | 80 | 정글 바이옴을 처음 방문하면 달성. |
| `biome_snow` | `biome_snow` | 1 | 80 | 설원 바이옴을 처음 방문하면 달성. |
| `biome_mushroom` | `biome_mushroom` | 1 | 200 | 버섯섬 바이옴을 처음 방문하면 달성. |
| `biome_mangrove` | `biome_mangrove` | 1 | 80 | 맹그로브 늪 바이옴을 처음 방문하면 달성. |
| `biome_cherry` | `biome_cherry` | 1 | 80 | 벚꽃 숲 바이옴을 처음 방문하면 달성. |
| `biome_deep_ocean` | `biome_deep_ocean` | 1 | 150 | 심해 바이옴을 처음 방문하면 달성. |

## 플레이타임

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `playtime_1` | `playtime` | 3,600 | 30 | [현실 시간] 누적 플레이타임 1시간을 달성. |
| `playtime_2` | `playtime` | 43,200 | 150 | [현실 시간] 누적 플레이타임 12시간을 달성. |
| `playtime_3` | `playtime` | 259,200 | 1,000 | [현실 시간] 누적 플레이타임 3일(72시간)을 달성. |
| `playtime_4` | `playtime` | 1,209,600 | 5,000 | [현실 시간] 누적 플레이타임 14일(336시간)을 달성. |
| `night_owl` | `night_owl_count` | 10 | 250 | [현실 시간] 새벽 0~4시 사이에 서버에 있었던 날이 10번 이상이면 달성. 같은 날짜에는 1회만 집계. |
| `night_owl_2` | `night_owl_count` | 20 | 500 | [현실 시간] 새벽 0~4시 사이에 서버에 있었던 날이 20번 이상이면 달성. 같은 날짜에는 1회만 집계. |
| `early_bird` | `early_bird_count` | 10 | 250 | [현실 시간] 오전 6~8시 사이에 서버에 있었던 날이 10번 이상이면 달성. 같은 날짜에는 1회만 집계. |

## 플레이타임 심화

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `cruise_24h` | `cruise_24h` | 1 | 3,000 | [현실 시간] 한 번 접속한 동안 활동 시간이 24시간이 되면 달성. 1분 이하 잠수는 활동으로 치고, 1분 넘는 잠수는 뺀다. |
| `consecutive_days_7` | `consecutive_days` | 7 | 1,000 | [현실 시간] 7일 연속으로 서버에 접속하면 달성. |
| `consecutive_days_30` | `consecutive_days` | 30 | 5,000 | [현실 시간] 30일 연속으로 서버에 접속하면 달성. |

## 참신/재밌는 업적

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `noob_death` | `noob_death` | 1 | 40 | [현실 시간] 누적 플레이타임 3분 이내에 사망하면 달성. |
| `thirst_zero` | `thirst_zero` | 1 | 30 | 목이 탄다. 처음으로 갈증이 0이 되면 달성. |
| `thirst_death` | `thirst_death` | 1 | 80 | 사막엔 물이 없어. 갈증 때문에 사망하면 달성. |
| `thirst_oasis` | `thirst_oasis` | 1 | 300 | 오아시스. 사막·악지에서 갈증이 0이 되지 않고 1시간을 보내면 달성 (갈증이 0이 되면 처음부터). |
| `thirst_rain` | `thirst_rain` | 50 | 200 | 하늘이 주신 선"물". 비를 맞으며 하늘을 보고 마신 물로 갈증을 50 채우면 달성. |
| `coward` | `coward_count` | 5 | 80 | [현실 시간] 피해를 입은 직후 5초 이내에 로그아웃한 적이 5번 이상이면 달성. |
| `murder_witness` | `murder_witness` | 5 | 200 | 다른 플레이어가 사망한 장면을 20블록 이내에서 5번 목격하면 달성. |
| `beggar_death` | `beggar_death` | 1 | 40 | 인벤토리가 완전히 비어 있는 상태로 사망하면 달성. |
| `lv30_death` | `lv30_death` | 1 | 100 | 경험치 레벨 30 이상인 상태로 사망하면 달성. |
| `beast_heart` | `beast_heart` | 1 | 200 | 빈사 상태(체력 매우 낮음)에서 몹을 처치하면 달성. |
| `spawn_death` | `spawn_death` | 1 | 60 | 자기 리스폰 지점(침대·리스폰 정박기·개인 스폰) 10블록 이내에서 사망하면 달성. |
| `full_inv_drop` | `full_inv_drop` | 1 | 40 | 인벤토리가 꽉 찬 상태에서 아이템을 버리면 달성. |
| `night_worker` | `night_play` | 180,000 | 1,000 | [게임 시간] 야간(게임 내 밤 시간) 누적 플레이타임 50시간을 달성하면 달성. |
| `afk_5min` | `afk_5min` | 1 | 60 | [현실 시간] 30분 이상 아무 행동도 하지 않으면 달성. |
| `buddy_30h` | `buddy_time_max` | 108,000 | 1,000 | [현실 시간] 특정 플레이어와 같이 접속해 있는 시간이 30시간 이상이면 달성. |
| `greeter` | `greeter_count` | 3 | 300 | 신규 플레이어가 처음 들어온 날 20블록 이내에서 만난 신규 플레이어가 3명이면 달성. 같은 신규 플레이어는 1번만 집계. |
| `lava_diamond` | `lava_diamond` | 1 | 200 | 용암 3블록 이내에서 다이아몬드 광석을 채굴하면 달성. |
| `bare_hand_kill` | `bare_hand_kill` | 100 | 400 | 맨손으로 몹을 100마리 처치하면 달성. |
| `lonely_death` | `lonely_death` | 1 | 60 | 주변 20블록 이내에 다른 플레이어가 없는 상태로 사망하면 달성. |
| `dark_child` | `dark_child` | 1 | 100 | [현실 시간] 빛이 거의 없는 어두운 곳(밝기 3 이하)에서 5분 연속으로 있으면 달성. |
| `superman` | `superman` | 1 | 150 | 엘리트라를 착용하고 처음으로 비행을 시작하면 달성. |
| `full_inv_death` | `full_inv_death` | 1 | 100 | keepInventory가 꺼진 상태에서 인벤토리가 꽉 찬 채로 사망하면 달성. |
| `bounce` | `jump_count` | 1,000 | 60 | 점프를 1,000번 달성. |
| `sneak_30s` | `sneak_30s` | 1 | 60 | [현실 시간] 웅크리기를 30초 이상 유지하면 달성. |
| `dizzy` | `dizzy` | 1 | 160 | 같은 방향으로 연속 4바퀴(1,440도) 이상 회전하면 달성. |
| `creeper_explode` | `creeper_explode` | 10 | 100 | 크리퍼 폭발로 피해를 10회 입으면 달성. |
| `tnt_self` | `tnt_self_death` | 1 | 80 | 자신이 기폭한 TNT 폭발로 사망하면 달성. |
| `arrow_self` | `arrow_self_hit` | 1 | 80 | 자신이 쏜 화살에 자신이 맞으면 달성. |
| `fall_300` | `fall_300` | 1 | 200 | 300블록 이상 낙하 거리로 추락사하면 달성. |
| `sculk_sensor` | `sculk_sensor` | 10 | 150 | 스컬크 센서가 작동할 때 10블록 이내에 10회 있으면 달성. |
| `warden_encounter` | `warden_encounter` | 1 | 300 | 워든이 해당 플레이어를 타겟으로 설정하면 달성. |
| `same_spot_death` | `same_spot_death` | 1 | 100 | 이전 사망 위치로부터 5블록 이내에서 다시 사망하면 달성. |
| `zero_damage_boss` | `zero_damage_boss` | 1 | 4,000 | 드래곤 또는 위더를 처치하는 순간 최대 체력을 유지하고 있으면 달성. |
| `killed_by_baby` | `killed_by_baby` | 1 | 100 | 아기 몹에게 사망하면 달성. |

## 행동 패턴 4

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `kill_passive_with_tnt` | `kill_passive_with_tnt` | 1 | 200 | TNT 폭발로 수동적인 몹을 처치하면 달성. |
| `shovel_while_rain` | `shovel_while_rain` | 50 | 100 | 비가 내리는 야외에서 삽으로 블록을 50개 파괴하면 달성. |
| `talk_during_death` | `talk_during_death` | 1 | 200 | [현실 시간] 채팅 입력 후 3초 이내에 사망하면 달성. |
| `open_inventory_death` | `open_inventory_death` | 1 | 90 | 인벤토리가 열린 상태에서 사망하면 달성. |
| `ride_strider` | `strider_lava_distance` | 100 | 200 | 스트라이더를 타고 용암 위를 100블록 이동하면 달성. |
| `killed_by_falling_anvil` | `killed_by_falling_anvil` | 1 | 400 | 떨어지는 모루에 맞아 사망하면 달성. |
| `throw_egg_1000` | `egg_throw` | 1,000 | 150 | 달걀을 1,000번 던지면 달성. |
| `log_in_on_fire` | `log_in_on_fire` | 1 | 90 | 로그인 직후 불이 붙은 상태이면 달성. |
| `starve_full_inv` | `starve_full_inv` | 1 | 200 | 음식이 인벤토리에 남아 있는 상태로 아사하면 달성. |
| `log_out_in_lava` | `log_out_in_lava` | 1 | 90 | 용암 속에서 로그아웃하면 달성. |

## 행동 패턴 3

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `eat_everything` | `unique_food_eat` | 30 | 300 | 서로 다른 음식 종류를 30가지 이상 먹으면 달성(편들 음식 포함). |
| `sprint_into_wall` | `sprint_into_wall` | 30 | 100 | 스프린트 중 벽에 30번 부딪히면 달성. |
| `throw_away_diamond` | `throw_away_diamond` | 1 | 200 | 다이아몬드를 바닥에 버리면 달성. |
| `pet_creeper` | `pet_creeper` | 10 | 400 | 크리퍼 폭발 중심 1블록 이내에서 살아남은 횟수가 10번이면 달성. |
| `logout_in_air` | `logout_in_air` | 10 | 60 | 공중에 떠 있는 상태로 로그아웃한 횟수가 10번이면 달성. |
| `gravel_head` | `gravel_head` | 1 | 120 | 자갈 또는 모래에 머리가 파묻혀 질식사하면 달성. |
| `dig_straight_down` | `dig_straight_down` | 1 | 150 | 직하방으로 파다가 용암 또는 공허에 빠져 사망하면 달성. |
| `kill_in_water` | `kill_in_water` | 100 | 240 | 물속에서 몹을 100마리 처치하면 달성. |
| `hit_while_eating` | `hit_while_eating` | 50 | 150 | 음식을 먹는 도중 피해를 50번 받으면 달성. |

## 행동 패턴 2

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `door_spam` | `door_spam` | 1 | 60 | [현실 시간] 1분 이내에 문을 20번 이상 열고 닫으면 달성. |
| `bed_rejected` | `bed_rejected` | 10 | 60 | 낮 시간에 침대 사용을 10번 시도하면 달성. |
| `wrong_tool` | `wrong_tool` | 1,000 | 240 | 맨손으로 도구가 필요한 블록을 1,000개 파괴하면 달성. |
| `respawn_slow` | `respawn_slow` | 1 | 60 | [현실 시간] 사망 후 30초 이상 지나서 리스폰하면 달성. |
| `helmet_swap_10` | `helmet_swap` | 1 | 150 | [현실 시간] 1분 이내에 투구를 10번 갈아끼우면 달성. |
| `sneak_unsnek` | `sneak_unsnek` | 1 | 150 | [현실 시간] 다른 플레이어 근처에서 3초 안에 웅크렸다 일어서기를 5회 반복하면 달성. |
| `talk_to_self` | `talk_to_self` | 10 | 60 | 자신 외 다른 접속자가 없는 상태에서 채팅 10회를 입력하면 달성. |
| `same_message` | `same_message` | 1 | 60 | 같은 채팅 메시지를 5회 연속 입력하면 달성. |
| `stare_at_wall` | `stare_at_wall` | 1 | 150 | [현실 시간] 이동하지 않고 1블록 앞 벽을 5분 연속 바라보면 달성. |
| `kill_own_pet` | `kill_own_pet` | 1 | 320 | 자신이 길들인 동물을 직접 처치하면 달성. |

## 행동 패턴 1

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `look_up_5min` | `look_up_5min` | 1 | 60 | (숨김) [현실 시간] 하늘만 보는 각도로 30초 연속 시선을 유지하면 달성. |
| `look_down_5min` | `look_down_5min` | 1 | 60 | (숨김) [현실 시간] 땅만 보는 각도로 30초 연속 시선을 유지하면 달성. |
| `swap_hotbar` | `swap_hotbar` | 1 | 150 | [현실 시간] 1초 이내에 핫바 9칸을 모두 거치면 달성. |
| `place_break_same` | `place_break_same` | 1 | 150 | 같은 좌표에 블록을 놓고 부수는 행동을 10회 연속 반복하면 달성. |
| `afk_stare_player` | `afk_stare_player` | 1 | 320 | [현실 시간] 다른 플레이어를 3분 연속 시야에 유지하면 달성. |
| `login_logout_fast` | `login_logout_fast` | 1 | 60 | [현실 시간] 1분 이내에 접속을 3번 반복하면 달성. |
| `attack_passive` | `attack_passive` | 1 | 320 | 수동적인 몹 처치 수가 비수동적 몹보다 5배 이상 많고, 수동적 몹을 50마리 이상 처치한 상태가 되면 달성. |
| `stand_rain_5min` | `stand_rain` | 1 | 60 | [현실 시간] 비가 내리는 야외에서 5분 연속 같은 자리에 서 있으면 달성. |

## 거래

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `trade_count_1` | `trade_count` | 1 | 20 | 주민 또는 행상인과 거래를 1회 달성하면 달성. |
| `trade_count_2` | `trade_count` | 5 | 80 | 주민 또는 행상인과 거래를 5회 달성하면 달성. |
| `trade_count_3` | `trade_count` | 15 | 200 | 주민 또는 행상인과 거래를 15회 달성하면 달성. |
| `trade_count_4` | `trade_count` | 50 | 600 | 주민 또는 행상인과 거래를 50회 달성하면 달성. |
| `trade_count_5` | `trade_count` | 100 | 1,500 | 주민 또는 행상인과 거래를 100회 달성하면 달성. |
| `trade_count_6` | `trade_count` | 500 | 2,500 | 주민 또는 행상인과 거래를 500회 달성하면 달성. |

## 서버 기록

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `comeback_3d` | `comeback_3d` | 1 | 80 | [현실 시간] 마지막 접속으로부터 3일 이상 7일 미만 지난 후 복귀하면 달성. |
| `comeback_7d` | `comeback_7d` | 1 | 150 | [현실 시간] 마지막 접속으로부터 7일 이상 14일 미만 지난 후 복귀하면 달성. |
| `comeback_14d` | `comeback_14d` | 1 | 200 | [현실 시간] 마지막 접속으로부터 14일 이상 지난 후 복귀하면 달성. |
| `no_death_week` | `no_death_week` | 1 | 5,000 | [현실 시간] 사망 없이 누적 플레이타임 7일을 달성하면 달성. |
| `all_achievements` | `all_achievements` | 1 | 30,000 | 전체 업적의 75% 이상을 달성하면 달성(이벤트 때만 되는 업적은 세지 않음). |

---

## 통계

- **총 업적 수**: 480개 (all_achievements 제외 시 479개)
- **전역 조건**: 이벤트 한정 업적(`meteor_1`, `meteor_2`)을 뺀 477개 중 75% = 358개 이상 달성 시
- **업적 점수 합계**: 440,095점 (all_achievements 30,000점 포함)
- **일반 업적 점수 합계**: 410,095점 (all_achievements 제외)
- **점수 달성 가능 범위**: ~100,000점 (활발한 플레이어) ~ 410,095점 (전 업적 달성, 최초 달성 2배 제외)
- **활동량별 예상 점수대(대략)**:
  - 가볍게 체험하는 플레이어: `2,000 ~ 10,000점`
  - 꾸준히 정착하는 플레이어: `10,000 ~ 40,000점`
  - 활발하게 생존/탐험/전투를 병행하는 플레이어: `40,000 ~ 100,000점`
  - 장기 플레이 고인물: `100,000 ~ 200,000점`
  - 전 업적 수집형 플레이어: `410,095점`

## 0.2 검토 추가 업적

숨김 업적은 달성하기 전까지 이름과 조건이 `???`로 보입니다.

| ID | stat | threshold | points | 비고 |
|----|------|-----------|--------|------|
| `trial_first` | `trial_first` | 1 | 300 | 시련의 회랑(Trial Chambers) 금고(Vault)를 처음 연다 |
| `ominous_vault` | `ominous_vault` | 1 | 800 | 불길한 금고(Ominous Vault)를 연다 |
| `heavy_core` | `heavy_core` | 1 | 1,200 | 무거운 코어(Heavy Core)를 얻는다 |
| `mace_smash` | `mace_smash` | 1 | 600 | 철퇴(Mace) 낙하 공격으로 몹을 한 방에 처치한다 |
| `one_shot` | `one_shot` | 1 | 300 | 최대 체력 20 이상인 몹을 체력이 가득 찬 상태에서 한 번의 공격(근접·화살·삼지창·권총)으로 처치한다. 폭발·낙하 같은 환경 피해와 보스는 셈하지 않는다 |
| `wind_charge_jump` | `wind_charge_jump` | 1 | 150 | 돌풍구(Wind Charge)로 자기 몸을 날려 10블록 이상 올라간다 |
| `ancient_city` | `ancient_city` | 1 | 300 | 고대 도시 구조물 안에 들어간다 |
| `stronghold` | `stronghold` | 1 | 300 | 요새 안에 들어간다 |
| `woodland_mansion` | `woodland_mansion` | 1 | 500 | 삼림 대저택에 들어간다 |
| `ocean_monument` | `ocean_monument` | 1 | 300 | 바다 유적 안에 들어간다 |
| `bastion` | `bastion` | 1 | 300 | 피글린 보루 잔해에 들어간다 |
| `end_city` | `end_city` | 1 | 400 | 엔드 시티에 들어간다 |
| `elytra_find` | `elytra_find` | 1 | 500 | 겉날개를 처음 손에 넣는다 |
| `elytra_10k` | `elytra_distance` | 10,000 | 1,500 | 겉날개로 누적 10,000블록 난다 |
| `pale_garden` | `pale_garden` | 1 | 150 | 창백한 정원(Pale Garden) 바이옴에 간다 |
| `creaking_heart` | `creaking_heart` | 1 | 250 | 삐걱이 심장(Creaking Heart)을 부숴 삐걱이(Creaking)를 없앤다 |
| `biome_badlands` | `biome_badlands` | 1 | 80 | 악지 바이옴에 간다 |
| `biome_ice_spikes` | `biome_ice_spikes` | 1 | 150 | 역고드름 바이옴에 간다 |
| `biome_collector` | `unique_biomes` | 30 | 1,500 | 서로 다른 바이옴 30곳을 밟는다 |
| `biome_collector_2` | `unique_biomes` | 50 | 4,000 | 서로 다른 바이옴 50곳을 밟는다 |
| `far_lands` | `far_lands` | 1 | 800 | 원점에서 10만 블록 떨어진 곳에 간다 |
| `archaeology` | `archaeology` | 1 | 200 | 수상한 모래/자갈을 솔질해 유물을 얻는다 |
| `sherd_5` | `unique_sherds` | 5 | 500 | 서로 다른 도자기 조각 5종을 모은다 |
| `sniffer` | `sniffer` | 1 | 400 | 스니퍼 알(Sniffer Egg)을 부화시킨다 |
| `mount_camel` | `mount_camel` | 1 | 150 | 낙타에 두 명이 같이 탄다 |
| `happy_ghast` | `happy_ghast` | 1 | 400 | 행복한 가스트(Happy Ghast)에 하네스를 달고 탄다 |
| `dried_ghast` | `dried_ghast` | 1 | 250 | 말라붙은 가스트(Dried Ghast)를 물에 넣어 살려낸다 |
| `nether_roof` | `nether_roof` | 1 | 300 | (숨김) 네더 천장(y 128) 위에 올라간다 |
| `lost_compass` | `lost_compass` | 1 | 300 | 회복 나침반을 만든다 |
| `breeze_kill` | `breeze_kill` | 10 | 300 | 브리즈(Breeze)를 10마리 처치한다 |
| `bogged_kill` | `bogged_kill` | 20 | 200 | 보그드(Bogged)를 20마리 처치한다 |
| `creaking_escape` | `creaking_escape` | 1 | 400 | (숨김) 삐걱이(Creaking)에게 맞지 않고 삐걱이 심장(Creaking Heart)을 부순다 |
| `piglin_brute` | `piglin_brute` | 1 | 300 | 피글린 야수를 처치한다 |
| `raid_win` | `raid_win` | 1 | 800 | 습격을 막아낸다 |
| `raid_win_5` | `raid_win` | 5 | 2,500 | 습격을 5번 막아낸다 |
| `ravager` | `ravager` | 1 | 300 | 파괴수를 처치한다 |
| `evoker_fang` | `evoker_fang` | 1 | 300 | 소환사를 처치한다 |
| `shulker_kill` | `shulker_kill` | 20 | 500 | 셜커를 20마리 처치한다 |
| `levitation_fall` | `levitation_fall` | 1 | 150 | (숨김) 셜커 공중부양으로 떠올랐다가 떨어져 죽는다 |
| `phantom_kill` | `phantom_kill` | 30 | 250 | 팬텀을 30마리 처치한다 |
| `drowned_trident` | `drowned_trident` | 1 | 400 | 드라운드를 잡아 삼지창을 얻는다 |
| `witch_kill` | `witch_kill` | 20 | 200 | 마녀를 20마리 처치한다 |
| `slime_kill` | `slime_kill` | 100 | 150 | 슬라임을 100마리 처치한다 |
| `blaze_kill` | `blaze_kill` | 30 | 300 | 블레이즈를 30마리 처치한다 |
| `wither_skeleton_skull` | `wither_skull_drop` | 3 | 600 | 위더 스켈레톤 머리 3개를 모은다 |
| `spider_jockey` | `spider_jockey` | 1 | 300 | (숨김) 거미 기수(거미 위 스켈레톤)를 둘 다 처치한다 |
| `chicken_jockey` | `chicken_jockey` | 1 | 300 | (숨김) 닭 기수(닭 위 아기 좀비)를 처치한다 |
| `one_hp_win` | `one_hp_win` | 1 | 1,500 | (숨김) 체력 1 이하로 보스(위더/드래곤/워든/엘더 가디언)를 잡는다 |
| `creeper_bow` | `creeper_bow_kill` | 50 | 300 | 크리퍼를 활로만 50마리 처치한다 |
| `wolf_armor` | `wolf_armor` | 1 | 150 | 늑대에게 늑대 갑옷을 입힌다 |
| `warden_escape` | `warden_escape` | 1 | 500 | (숨김) 워든에게 쫓긴 뒤 맞지 않고 30블록 도망친다 |
| `dragon_egg` | `dragon_egg` | 1 | 1,000 | 드래곤 알을 손에 넣는다 |
| `kill_with_pet` | `pet_assist_kill` | 100 | 300 | 길들인 늑대와 같이 몹 100마리를 잡는다 |
| `snow_golem_army` | `snow_golem_build` | 10 | 150 | 눈 골렘 10마리를 만든다 |
| `iron_golem_build` | `iron_golem_build` | 1 | 150 | 철 골렘을 직접 만든다 |
| `deepslate_diamond` | `deepslate_diamond_mine` | 100 | 800 | 심층암 다이아몬드 광석만 100개 캔다 |
| `nether_gold` | `nether_gold_mine` | 500 | 300 | 네더 금 광석 500개를 캔다 |
| `quartz` | `quartz_mine` | 1,000 | 500 | 네더 석영 광석 1,000개를 캔다 |
| `amethyst` | `amethyst_mine` | 50 | 200 | 자수정 송이를 50개 캔다 |
| `fortune_jackpot` | `fortune_jackpot` | 1 | 500 | (숨김) 행운 III 곡괭이로 다이아 광석 하나에서 다이아 4개를 얻는다 |
| `branch_mine` | `deep_block_break` | 5,000 | 1,000 | y -50 아래에서 블록 5,000개를 부순다 |
| `netherite_tool` | `netherite_tool` | 1 | 800 | 네더라이트 곡괭이를 만든다 |
| `pickaxe_break` | `pickaxe_break` | 10 | 150 | 곡괭이를 10개 부러뜨린다 |
| `bedrock_touch` | `bedrock_touch` | 1 | 80 | (숨김) 기반암 바로 위 블록을 캔다 |
| `gravel_flint` | `gravel_flint` | 50 | 150 | 자갈을 캐서 부싯돌을 50개 얻는다 |
| `copper_age` | `copper_age` | 1 | 200 | 구리 블록을 완전히 녹슬게 한 다음 밀랍칠한다 |
| `copper_golem` | `copper_golem` | 1 | 200 | 구리 골렘(Copper Golem)을 만든다 |
| `fish_1` | `fish_catch` | 1 | 20 | 물고기를 처음 낚는다 |
| `fish_100` | `fish_catch` | 100 | 300 | 100번 낚는다 |
| `fish_1000` | `fish_catch` | 1,000 | 2,500 | 1,000번 낚는다 |
| `fish_treasure` | `fish_treasure` | 1 | 300 | 낚시로 보물(인챈트 책, 이름표 등)을 낚는다 |
| `fish_junk` | `fish_junk` | 50 | 100 | (숨김) 낚시로 쓰레기를 50번 낚는다 |
| `brew_1` | `brew_count` | 1 | 50 | 물약을 처음 만든다 |
| `brew_100` | `brew_count` | 100 | 500 | 물약을 100개 만든다 |
| `brew_strong` | `brew_strong` | 1 | 200 | 힘 II 물약을 마신다 |
| `cake` | `cake` | 1 | 150 | 케이크를 만들어 한 판 다 먹는다 |
| `suspicious_stew` | `suspicious_stew` | 1 | 80 | (숨김) 수상한 스튜를 먹는다 |
| `honey` | `honey_bottle` | 50 | 200 | 꿀병 50개를 모은다 |
| `bee_sting` | `bee_sting` | 10 | 60 | (숨김) 벌에게 10번 쏘인다 |
| `breed_10_types` | `unique_breeds` | 10 | 600 | 서로 다른 동물 10종을 교배한다 |
| `blue_axolotl` | `blue_axolotl` | 1 | 2,000 | (숨김) 파란 아홀로틀을 태어나게 한다 |
| `parrot_dance` | `parrot_dance` | 1 | 150 | (숨김) 주크박스 옆에서 앵무새를 춤추게 한다 |
| `horse_stats` | `horse_stats` | 1 | 400 | 속도 13 이상인 말을 길들인다 |
| `armadillo` | `armadillo_scute` | 20 | 200 | 아르마딜로 인갑(Armadillo Scute)을 20개 모은다 |
| `pumpkin_farm` | `pumpkin_harvest` | 500 | 200 | 호박을 500개 수확한다 |
| `vegetarian` | `vegetarian_streak` | 200 | 500 | (숨김) 고기를 먹지 않고 음식을 200번 먹는다 |
| `carnivore` | `carnivore_streak` | 200 | 300 | (숨김) 고기만 연속 200번 먹는다 |
| `pufferfish` | `pufferfish` | 1 | 80 | (숨김) 복어를 날로 먹는다 |
| `sheep_rainbow` | `sheep_rainbow` | 1 | 800 | 16가지 색 양을 모두 가진 목장(반경 32블록)을 만든다 |
| `crafter` | `crafter_craft` | 100 | 400 | 제작기(Crafter)로 아이템을 100개 만든다 |
| `piston_100` | `piston_place` | 50 | 100 | 피스톤을 50개 설치한다 |
| `beacon` | `beacon` | 1 | 800 | 신호기를 켠다 |
| `beacon_max` | `beacon_max` | 1 | 3,000 | 4단 피라미드 신호기를 켠다 |
| `conduit` | `conduit` | 1 | 800 | 전달체를 활성화한다 |
| `note_block` | `note_block_play` | 100 | 60 | (숨김) 소리 블록을 100번 친다 |
| `jukebox` | `unique_discs` | 5 | 300 | 서로 다른 음반 5장을 주크박스에 넣는다 |
| `sign_writer` | `sign_write` | 20 | 80 | 표지판에 글을 20개 쓴다 |
| `map_wall` | `map_frame` | 16 | 300 | 지도를 액자에 16개 건다 |
| `tnt_minecart` | `tnt_minecart` | 1 | 150 | (숨김) TNT 광산 수레로 블록을 터뜨린다 |
| `glass_house` | `glass_place` | 500 | 150 | 유리를 500개 설치한다 |
| `give_item` | `give_item` | 50 | 200 | 다른 플레이어에게 아이템을 던져 줘서 주워 가게 한다 50회 |
| `give_diamond` | `give_diamond` | 1 | 300 | 다른 플레이어에게 다이아몬드를 준다 |
| `first_meet` | `first_meet` | 1 | 300 | 랜덤 스폰 후 다른 플레이어와 처음으로 10블록 안에서 만난다 |
| `meet_all` | `meet_all` | 1 | 1,500 | 등록된 멤버 전원과 한 번씩 10블록 안에서 만난다 |
| `same_bed_area` | `same_bed_area` | 1 | 300 | 다른 플레이어 침대 8블록 안에 내 침대를 둔다 |
| `co_boss` | `co_boss` | 1 | 1,000 | 두 명 이상이 같이 싸워 보스를 잡는다 |
| `carry_friend` | `carry_distance` | 1,000 | 300 | 다른 플레이어를 보트/낙타에 태우고 1,000블록 간다 |
| `revive` | `revive` | 1 | 400 | 체력 3 이하 플레이어 옆(5블록)에서 같이 버텨 30초 뒤 둘 다 살아 있다 |
| `barter_piglin` | `barter_piglin` | 100 | 300 | 피글린에게 금괴를 100번 준다 |
| `wandering_trader` | `wandering_trade` | 10 | 200 | 떠돌이 상인과 10번 거래한다 |
| `librarian` | `librarian` | 1 | 400 | 수선 책을 파는 사서와 거래한다 |
| `hero_village` | `hero_village` | 1 | 500 | 마을의 영웅 효과를 받는다 |
| `spawn_alone_day1` | `spawn_alone_day1` | 1 | 800 | 랜덤 스폰 후 다른 사람 안 만나고 게임 3일을 버틴다 |
| `find_home` | `find_home` | 1 | 400 | 랜덤 스폰 지점에서 원점(0,0) 100블록 안까지 걸어온다 |
| `half_heart_escape` | `half_heart_escape` | 1 | 300 | 체력 1 이하로 떨어졌다가 1분 동안 살아남는다 |
| `starving_survive` | `starving_survive` | 1 | 200 | 허기 0인 상태로 30초를 버티고 살아남는다 |
| `lava_escape` | `lava_escape` | 1 | 300 | 용암에 빠졌다가 살아 나온다 10번 |
| `water_bucket_clutch` | `water_bucket_clutch` | 1 | 600 | (숨김) 20블록 이상 떨어지다가 물을 부어 피해 없이 착지한다 |
| `totem_chain` | `totem_chain` | 1 | 800 | (숨김) 1분 안에 토템이 두 번 터진다 |
| `naked_night` | `naked_night` | 1 | 400 | (숨김) 갑옷 없이 게임 밤 하나를 야외에서 넘긴다 |
| `first_death_items` | `first_death_items` | 1 | 150 | 죽은 뒤 5분 안에 떨어진 아이템을 되찾는다 |
| `nether_lost` | `nether_lost` | 1 | 400 | (숨김) 네더 포탈 없이 네더에서 30분 버틴다 |
| `voice_first` | `voice_first` | 1 | 20 | 보이스챗으로 처음 말한다 |
| `voice_near` | `voice_near_seconds` | 3,600 | 500 | 다른 플레이어 근처에서 보이스로 누적 1시간 말한다 |
| `voice_scream_death` | `voice_scream_death` | 1 | 200 | (숨김) 죽기 직전 3초 안에 보이스로 말한다 |
| `voice_silent` | `voice_silent` | 1 | 150 | (숨김) 근처에 사람이 있는데 1시간 동안 한 마디도 안 한다 |
| `voice_group` | `voice_group` | 1 | 200 | 보이스 그룹에 3명 이상 모인다 |
| `chicken_kill_by_egg` | `chicken_kill_by_egg` | 1 | 150 | (숨김) 내가 던진 달걀에서 나온 닭을 내가 잡는다 |
| `drown_in_cauldron` | `drown_in_cauldron` | 1 | 200 | (숨김) 가마솥 물 안에서 익사한다 |
| `killed_by_bee_swarm` | `killed_by_bee_swarm` | 1 | 120 | (숨김) 벌에게 죽는다 |
| `killed_by_pufferfish` | `killed_by_pufferfish` | 1 | 150 | (숨김) 복어 독으로 죽는다 |
| `killed_by_llama` | `killed_by_llama` | 1 | 200 | (숨김) 라마 침에 맞아 죽는다 |
| `killed_by_goat` | `killed_by_goat` | 1 | 200 | (숨김) 염소에게 밀려 떨어져 죽는다 |
| `killed_by_dripstone` | `killed_by_dripstone` | 1 | 200 | (숨김) 떨어지는 종유석에 맞아 죽는다 |
| `killed_by_sweet_berry` | `killed_by_sweet_berry` | 1 | 150 | (숨김) 달콤한 열매 덤불에 찔려 죽는다 |
| `killed_by_snowman` | `killed_by_snowman` | 1 | 200 | (숨김) 눈 골렘 눈덩이에 밀려 떨어져 죽는다 |
| `kill_with_fish` | `kill_with_fish` | 1 | 100 | (숨김) 생선을 들고 몹을 처치한다 |
| `rename_pig_dinnerbone` | `rename_pig_dinnerbone` | 1 | 100 | (숨김) 돼지 이름을 Dinnerbone으로 짓는다 |
| `jeb_sheep` | `jeb_sheep` | 1 | 100 | (숨김) 양 이름을 jeb_로 짓는다 |
| `sleep_on_flowers` | `sleep_on_flowers` | 1 | 80 | (숨김) 꽃 위에 놓은 침대에서 잔다 |
| `anvil_rename_shame` | `anvil_rename_shame` | 1 | 60 | (숨김) 아이템 이름에 'ㅋㅋㅋ'를 넣는다 |
| `boat_on_land` | `boat_land_distance` | 100 | 150 | (숨김) 땅 위에서 보트로 100블록 간다 |
| `eat_cake_alone` | `eat_cake_alone` | 1 | 100 | (숨김) 주변에 아무도 없을 때 케이크를 다 먹는다 |
| `afk_fall_in_hole` | `afk_fall_in_hole` | 1 | 150 | (숨김) 5분 넘게 가만히 있다가 몹에게 죽는다 |
| `ender_pearl_void` | `ender_pearl_void` | 1 | 200 | (숨김) 엔더 진주를 던졌다가 공허로 떨어져 죽는다 |
| `killed_by_own_wolf` | `killed_by_own_wolf` | 1 | 100 | (숨김) 내가 길들인 늑대에게 맞는다 |
| `trident_lightning` | `trident_lightning` | 1 | 300 | (숨김) 집전 삼지창으로 번개를 부른다 |
| `kill_dragon_with_bed` | `kill_dragon_with_bed` | 1 | 1,500 | (숨김) 드래곤 마무리 일격을 침대 폭발로 낸다 |
| `powder_snow` | `powder_snow` | 1 | 120 | (숨김) 가루눈에 빠져 얼어 죽는다 |
| `piglin_angry_gold` | `piglin_angry_gold` | 1 | 100 | (숨김) 금 갑옷 없이 네더에서 피글린한테 죽는다 |
| `days_30` | `unique_days` | 30 | 1,000 | 서로 다른 날짜에 30일 접속한다(연속 아님) |
| `days_100` | `unique_days` | 100 | 4,000 | 서로 다른 날짜에 100일 접속한다 |
| `days_365` | `unique_days` | 365 | 15,000 | 서로 다른 날짜에 365일 접속한다 |
| `playtime_100h` | `playtime` | 360,000 | 2,000 | 누적 플레이 100시간 |
| `playtime_500h` | `playtime` | 1,800,000 | 8,000 | 누적 플레이 500시간 |
| `home_base_100d` | `home_base_100d` | 1 | 1,500 | 같은 리스폰 지점을 100일 유지한다 |

## 0.4 합류 + 거래 업적

평판 업적 이름은 사용자가 정했다: rep_up_1 추천 받는 사람, rep_high_10 동네 유명인, rep_high_30 마을 스타, rep_down_1 뭘 했길래, rep_low_10 블랙리스트, rep_low_30 공공의 적, vote_cast_1 한 표 행사. 평판 수치는 받은 좋아요 수에서 싫어요 수를 뺀 값이다.

| ID | 통계 키 | 기준 | 점수 | 조건 |
| --- | --- | ---: | ---: | --- |
| `direct_trade_1` | `direct_trade` | 1 | 50 | 다른 플레이어와 직접 거래를 1번 마친다 |
| `direct_trade_10` | `direct_trade` | 10 | 300 | 직접 거래를 10번 마친다 |
| `market_sold_1` | `market_sold` | 1 | 80 | 자유시장에 올린 내 제안이 1번 거래된다 |
| `market_sold_10` | `market_sold` | 10 | 400 | 내 제안이 10번 거래된다 |
| `market_bought_1` | `market_bought` | 1 | 50 | 자유시장에서 남의 제안으로 1번 거래한다 |
| `rep_up_1` | `rep_up_got` | 1 | 50 | 좋아요를 처음 받는다 |
| `rep_high_10` | `rep_high` | 10 | 300 | 평판 +10에 이른다 |
| `rep_high_30` | `rep_high` | 30 | 1,000 | 평판 +30에 이른다 |
| `rep_down_1` | `rep_down_got` | 1 | 10 | (숨김) 싫어요를 처음 받는다 |
| `rep_low_10` | `rep_low` | 10 | 10 | (숨김) 평판 -10에 이른다 |
| `rep_low_30` | `rep_low` | 30 | 10 | (숨김) 평판 -30에 이른다 |
| `vote_cast_1` | `vote_cast` | 1 | 30 | 다른 사람을 처음 평가한다 |

평판·평가 통계는 평가가 생길 때와 접속할 때 서버의 평판 기록에 맞춰 올린다(내려가지 않음). 접속하지 않은 동안 팔린 자유시장 제안은 다음 접속 때 센다.

## 새 광물·음식 업적 (#46)

아다만타이트 광석·운석 블록은 플레이어가 설치한 것을 세지 않는다. 냄비 요리는 결과 칸에서 손으로 꺼낸 것만 세고 깔때기로 나온 것은 세지 않는다. 구운 음식과 육포는 `cook_count`에 센다.

| ID | 통계 키 | 기준 | 점수 | 조건 |
| --- | --- | ---: | ---: | --- |
| `adamantite_1` | `adamantite_mine` | 1 | 300 | 자연에서 생긴 아다만타이트 광석을 네더라이트 이상 곡괭이로 1개 캔다 |
| `adamantite_2` | `adamantite_mine` | 15 | 800 | 아다만타이트 광석을 15개 캔다 |
| `adamantite_3` | `adamantite_mine` | 90 | 3,500 | 아다만타이트 광석을 90개 캔다 |
| `adamantite_4` | `adamantite_mine` | 200 | 12,000 | 아다만타이트 광석을 200개 캔다 |
| `meteor_1` | `meteor_mine` | 1 | 300 | 운석 블록을 네더라이트 이상 곡괭이로 1개 캔다 |
| `meteor_2` | `meteor_mine` | 30 | 1,500 | 운석 블록을 30개 캔다 |
| `adamantite_ingot` | `adamantite_ingot` | 1 | 200 | 아다만타이트 주괴를 만든다 |
| `astrite_ingot` | `astrite_ingot` | 1 | 300 | 아스트라이트 주괴를 만든다 |
| `adamantite_block` | `adamantite_block` | 1 | 1,000 | 아다만타이트 블록을 만든다 |
| `astrite_block` | `astrite_block` | 1 | 1,500 | 아스트라이트 블록을 만든다 |
| `adamantite_tool` | `adamantite_tool` | 1 | 800 | 아다만타이트 곡괭이를 만든다 |
| `astrite_smith` | `astrite_smith` | 1 | 800 | 대장장이 작업대에서 다이아몬드 장비를 아스트라이트로 강화한다 |
| `astrite_template_copy` | `astrite_template_copy` | 1 | 400 | 아스트라이트 강화 형판을 복제한다 |
| `full_adamantite_armor` | `full_adamantite_armor` | 1 | 2,500 | 아다만타이트 갑옷 풀셋을 입는다 |
| `full_astrite_armor` | `full_astrite_armor` | 1 | 3,500 | 아스트라이트 갑옷 풀셋을 입는다 |
| `adamantite_guard` | `adamantite_guard` | 100 | 400 | 아다만타이트 풀셋으로 몹·플레이어의 공격을 100번 완전히 막는다(같은 상대는 1분에 5번까지) |
| `astrite_reflect_kill` | `astrite_reflect_kill` | 10 | 400 | 아스트라이트 풀셋이 되돌려준 피해로 몹을 10마리 처치한다 |
| `astrite_heal` | `astrite_heal` | 200 | 600 | 아스트라이트 무기로 때려 체력을 모두 200(하트 100개) 회복한다 |
| `astrite_fall` | `astrite_fall` | 1 | 300 | (숨김) 아스트라이트 풀셋을 입고 30블록 이상 떨어져 살아남는다 |
| `ore_no_drop` | `ore_no_drop` | 1 | 60 | (숨김) 등급이 모자란 곡괭이로 아다만타이트 광석이나 운석 블록을 캐서 아무것도 얻지 못한다 |
| `lava_sea_death` | `lava_sea_death` | 1 | 150 | (숨김) 네더에서 자연에서 생긴 아다만타이트 광석 5블록 안에서 용암에 빠져 죽는다 |
| `pot_place` | `pot_place` | 1 | 30 | 조리 냄비를 설치한다 |
| `pot_dish_1` | `pot_dish` | 1 | 30 | 조리 냄비에서 요리를 직접 1개 꺼낸다 |
| `pot_dish_2` | `pot_dish` | 64 | 200 | 조리 냄비에서 요리를 직접 64개 꺼낸다 |
| `pot_dish_3` | `pot_dish` | 500 | 800 | 조리 냄비에서 요리를 직접 500개 꺼낸다 |
| `pot_dish_4` | `pot_dish` | 2,000 | 2,500 | 조리 냄비에서 요리를 직접 2,000개 꺼낸다 |
| `dish_8` | `unique_dish_eat` | 8 | 300 | 편들 음식을 8종류 먹는다 |
| `dish_all` | `unique_dish_eat` | 16 | 1,500 | 편들 음식을 16종류 모두 먹는다 |
| `full_course` | `full_course` | 1 | 300 | [현실 시간] 하루에 편들 음식을 5종류 먹는다 |
| `pot_batch` | `pot_batch` | 1 | 100 | 조리 냄비에 가득 찬 요리(16개)를 한 번에 꺼낸다 |
| `jerky_eat` | `jerky_eat` | 200 | 120 | 육포를 200번 먹는다 |
| `iced_water_hot` | `iced_water_hot` | 10 | 150 | 사막이나 악지에서 얼음물을 10번 마신다 |
| `hotpot_on_fire` | `hotpot_on_fire` | 1 | 120 | (숨김) 몸에 불이 붙은 채로 네더 버섯 전골을 먹는다 |
| `fish_soup_underwater` | `fish_soup_underwater` | 1 | 120 | (숨김) 물속에서 생선 수프를 먹는다 |
| `cactus_sick` | `cactus_sick` | 1 | 60 | (숨김) 선인장 즙을 마시고 배탈이 난다 |

## 칭호

업적을 달성하면 함께 얻는 칭호다(`TitleDefs`, #37). 위키와 패치노트에는 목록을 적지 않는다. 문구를 바꾸면 `scripts/make-title-font.py`로 칭호 글꼴을 다시 만든다.

| 업적 ID | 칭호 | 색 |
| --- | --- | --- |
| `block_break_6` | 산을 옮긴 사람 | `#C9A06B` |
| `diamond_7` | 반짝이는 손 | `#7FE3E8` |
| `netherite_4` | 검은 왕관 | `#B5A0BD` |
| `iron_7` | 강철 심장 | `#C9D3DC` |
| `gold_7` | 황금빛 인생 | `#FFC94A` |
| `lapis_4` | 푸른 현자 | `#7AA2FF` |
| `wood_6` | 나무꾼 | `#A9C06A` |
| `farm_5` | 드루이드 | `#D8C24E` |
| `cook_3` | 명품 요리사 | `#FF9A62` |
| `fish_1000` | 세월을 낚는 자 | `#6FC3D9` |
| `trade_count_6` | 큰 손 | `#5FD08A` |
| `mob_kill_7` | 밤을 걷는 자 | `#A99BFF` |
| `dragon_1` | 이야기의 주인공 | `#D79BFF` |
| `dragon_4` | 끝을 아는 자 | `#C47BFF` |
| `wither_4` | 재앙을 부르는 자 | `#9FB3C8` |
| `warden_kill` | 고요를 깬 자 | `#3FB8AF` |
| `bow_2` | 천리안 | `#9BE37A` |
| `pvp_5` | 붉은 이름 | `#E57A95` |
| `zero_damage_boss` | 닿지 않는 자 | `#CFE6FF` |
| `travel_4` | 길 위의 사람 | `#E0B07A` |
| `biome_collector_2` | 탐험 가이드 | `#8FD6A0` |
| `elytra_10k` | 구름 위 산책 | `#A9C8FF` |
| `days_365` | 한결같은 사람 | `#FFB3A0` |
| `playtime_500h` | 이 세계의 주민 | `#7ED987` |
| `home_base_100d` | 우리 집이 최고 | `#F0A97C` |
| `meet_all` | 모두의 지인 | `#FF9FD0` |
| `rep_high_30` | 좋은 이웃 | `#FFC2DD` |
| `noob_death` | 시작은 미약하나 | `#C2B8A3` |
| `death_7` | 저승 단골 | `#9A9FB0` |
| `death_lightning` | 하늘의 선택 | `#E6D7FF` |

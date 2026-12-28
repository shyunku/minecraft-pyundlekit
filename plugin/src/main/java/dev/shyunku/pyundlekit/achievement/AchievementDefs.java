package dev.shyunku.pyundlekit.achievement;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AchievementDefs {
    public static final String ALL_ACHIEVEMENTS_ID = "all_achievements";
    /** Only possible while a server event runs, so 명예의 전당 counts them neither as needed nor as done (#46). */
    public static final Set<String> EVENT_ONLY_IDS = Set.of("meteor_1", "meteor_2");

    public static final Map<String, AchievementDef> DEFS = createDefinitions();
    private static final Map<String, List<AchievementDef>> BY_STAT = createStatIndex();

    private AchievementDefs() {
    }

    public static List<AchievementDef> getByStatKey(String statKey) {
        return BY_STAT.getOrDefault(statKey, List.of());
    }

    public static int getUnlockableCount() {
        return DEFS.size() - 1;
    }

    public static int getAllAchievementsRequiredCount() {
        return (int) Math.ceil((getUnlockableCount() - EVENT_ONLY_IDS.size()) * 0.75D);
    }

    private static Map<String, List<AchievementDef>> createStatIndex() {
        Map<String, List<AchievementDef>> index = new LinkedHashMap<>();
        for (AchievementDef definition : DEFS.values()) {
            index.computeIfAbsent(definition.statKey(), ignored -> new ArrayList<>()).add(definition);
        }
        return Map.copyOf(index);
    }

    private static Map<String, AchievementDef> createDefinitions() {
        Map<String, AchievementDef> defs = new LinkedHashMap<>();

        add(defs, "block_break_2", "초급 광부", "block_break", 100, 50);
        add(defs, "block_break_3", "광부", "block_break", 1000, 150);
        add(defs, "block_break_4", "전문 광부", "block_break", 3000, 500);
        add(defs, "block_break_5", "채굴 중독", "block_break", 10000, 1500);
        add(defs, "block_break_6", "지형 파괴자", "block_break", 30000, 5000);

        add(defs, "coal_1", "까매진 손", "coal_mine", 1, 10);
        add(defs, "coal_2", "석탄 채굴기", "coal_mine", 500, 120);
        add(defs, "coal_3", "발열량 MAX", "coal_mine", 3000, 600);
        add(defs, "coal_4", "화력발전소", "coal_mine", 20000, 2500);

        add(defs, "copper_1", "이걸 어디다 써?", "copper_mine", 1, 10);
        add(defs, "copper_2", "구리구리", "copper_mine", 200, 120);
        add(defs, "copper_3", "구리성애자", "copper_mine", 1500, 600);
        add(defs, "copper_4", "너 구리", "copper_mine", 8000, 2500);

        add(defs, "redstone_1", "전기공학의 시작", "redstone_mine", 1, 15);
        add(defs, "redstone_2", "공돌이", "redstone_mine", 500, 120);
        add(defs, "redstone_3", "회로 설계사", "redstone_mine", 3000, 600);
        add(defs, "redstone_4", "전기공학부 교수", "redstone_mine", 20000, 2500);

        add(defs, "lapis_2", "청금석 수집가", "lapis_mine", 500, 120);
        add(defs, "lapis_3", "파란 피가 흐른다", "lapis_mine", 3000, 600);
        add(defs, "lapis_4", "청금석의 신", "lapis_mine", 20000, 2500);

        add(defs, "iron_1", "철분 보충", "iron_mine", 1, 20);
        add(defs, "iron_2", "철이 철철", "iron_mine", 50, 80);
        add(defs, "iron_4", "고철덩이", "iron_mine", 500, 500);
        add(defs, "iron_5", "철의 왕", "iron_mine", 1000, 1000);
        add(defs, "iron_6", "제철소장", "iron_mine", 3000, 2500);
        add(defs, "iron_7", "아이언맨", "iron_mine", 10000, 6000);

        add(defs, "gold_1", "비트코인보다 금!", "gold_mine", 1, 20);
        add(defs, "gold_2", "금반지", "gold_mine", 50, 80);
        add(defs, "gold_4", "황 금 인 간", "gold_mine", 500, 500);
        add(defs, "gold_5", "금에 미친자", "gold_mine", 1000, 1000);
        add(defs, "gold_6", "금 시장 흔들기", "gold_mine", 3000, 2500);
        add(defs, "gold_7", "Gold I", "gold_mine", 10000, 6000);

        add(defs, "diamond_1", "다이아 발견!", "diamond_mine", 1, 50);
        add(defs, "diamond_2", "탐욕의 시작", "diamond_mine", 10, 150);
        add(defs, "diamond_3", "약혼반지 하나", "diamond_mine", 50, 400);
        add(defs, "diamond_4", "블러드다이아몬드", "diamond_mine", 100, 800);
        add(defs, "diamond_5", "다이아 중독", "diamond_mine", 500, 2500);
        add(defs, "diamond_6", "다이아 부자", "diamond_mine", 1000, 5000);
        add(defs, "diamond_7", "Infinite Diamond", "diamond_mine", 3000, 12000);

        add(defs, "emerald_1", "교환의 시작", "emerald_mine", 1, 50);
        add(defs, "emerald_2", "아직 에메하네요", "emerald_mine", 30, 250);
        add(defs, "emerald_3", "주민의 최애", "emerald_mine", 300, 1500);
        add(defs, "emerald_4", "경제 조직", "emerald_mine", 2000, 5000);

        add(defs, "netherite_1", "옛날 옛적에", "netherite_mine", 1, 300);
        add(defs, "netherite_2", "고대의 흔적", "netherite_mine", 10, 800);
        add(defs, "netherite_3", "고대의 시련", "netherite_mine", 50, 3500);
        add(defs, "netherite_4", "태초", "netherite_mine", 120, 12000);

        add(defs, "armor_first", "첫 갑옷", "armor_equip", 1, 10);
        add(defs, "full_armor", "완전무장", "full_armor", 1, 50);
        add(defs, "full_iron_armor", "철벽남", "full_iron_armor", 1, 120);
        add(defs, "full_diamond_armor", "다이아 요새", "full_diamond_armor", 1, 400);
        add(defs, "full_netherite_armor", "전설의 갑옷", "full_netherite_armor", 1, 1500);
        add(defs, "pumpkin_head", "호박머리", "pumpkin_head", 1, 30);
        add(defs, "mob_head", "코스프레", "mob_head", 1, 50);
        add(defs, "armor_durability", "닳고 닳은 전투복", "armor_durability", 1, 80);
        add(defs, "turtle_helmet", "거북이 머리", "turtle_helmet", 1, 50);
        add(defs, "full_enchant_armor", "강화인간", "full_enchant_armor", 1, 1000);

        add(defs, "first_enchant", "마법사 입문", "enchant_count", 1, 20);
        add(defs, "enchant_lv30", "풀인챈트", "enchant_lv30", 1, 120);
        add(defs, "enchant_100", "마법 중독", "enchant_count", 100, 250);
        add(defs, "enchant_500", "마법사", "enchant_count", 500, 1000);
        add(defs, "silk_touch", "장인의 손길", "silk_touch", 1, 150);
        add(defs, "fortune_3", "금손", "fortune_3", 1, 150);
        add(defs, "mending", "자가수복", "mending", 1, 250);
        add(defs, "sharpness_5", "예리한 날", "sharpness_5", 1, 150);
        add(defs, "protection_4", "보호 본능", "protection_4", 1, 150);
        add(defs, "anvil_use", "모?루", "anvil_use", 50, 150);
        add(defs, "grindstone_use", "무효야 무효", "grindstone_use", 20, 120);

        add(defs, "mob_kill_1", "피 묻은 손", "mob_kill", 1, 10);
        add(defs, "mob_kill_2", "사냥 입문", "mob_kill", 50, 80);
        add(defs, "mob_kill_3", "몹 사냥꾼", "mob_kill", 200, 300);
        add(defs, "mob_kill_4", "베테랑 사냥꾼", "mob_kill", 500, 800);
        add(defs, "mob_kill_5", "몬스터 헌터", "mob_kill", 1500, 2500);
        add(defs, "mob_kill_6", "학살 기계", "mob_kill", 4000, 6000);
        add(defs, "mob_kill_7", "에이스", "mob_kill", 10000, 15000);
        add(defs, "kill_chicken", "치킨런", "chicken_kill", 100, 80);
        add(defs, "kill_cow", "도축업자", "cow_kill", 100, 80);
        add(defs, "kill_creeper", "폭탄제거반", "creeper_kill", 50, 150);
        add(defs, "kill_enderman", "뭘 쳐다봐?", "enderman_kill", 50, 200);
        add(defs, "kill_ghast", "러브레터 차단", "ghast_kill", 20, 300);
        add(defs, "kill_elder_guardian", "심해의 공포", "elder_guardian_kill", 1, 1000);
        add(defs, "warden_kill", "괴물을 죽인 괴물", "warden_kill", 1, 4000);

        add(defs, "dragon_1", "용사", "dragon_kill", 1, 1500);
        add(defs, "dragon_2", "2회차", "dragon_kill", 2, 2500);
        add(defs, "dragon_3", "드래곤의 천적", "dragon_kill", 5, 5000);
        add(defs, "dragon_4", "드래곤 슬레이어", "dragon_kill", 10, 12000);

        add(defs, "death_2", "죽고 또 죽고", "death_count", 20, 50);
        add(defs, "death_3", "인생 100회차", "death_count", 50, 100);
        add(defs, "death_4", "난 죽음을 선택하겠다", "death_count", 100, 250);
        add(defs, "death_5", "Death Expert", "death_count", 200, 500);
        add(defs, "death_6", "회색 화면", "death_count", 500, 1000);
        add(defs, "death_7", "죽음의 화신", "death_count", 1200, 2000);

        add(defs, "death_fall", "날 수 있을 줄 알았지", "death_fall", 1, 20);
        add(defs, "death_drown", "물고기가 되고 싶어", "death_drown", 1, 20);
        add(defs, "death_fire", "불장난", "death_fire", 1, 20);
        add(defs, "death_lava", "용암에서 수영을", "death_lava", 1, 30);
        add(defs, "death_explode", "알라후아크바르", "death_explode", 1, 20);
        add(defs, "death_cactus", "따가운 죽음", "death_cactus", 1, 30);
        add(defs, "death_starve", "아사", "death_starve", 1, 20);
        add(defs, "death_void", "허공에서 춤을", "death_void", 1, 50);
        add(defs, "death_magic", "Magical Death", "death_magic", 1, 30);
        add(defs, "death_mob", "살살 때려주세요", "death_mob", 1, 15);
        add(defs, "death_lightning", "날벼락", "death_lightning", 1, 200);

        add(defs, "travel_1", "첫 발걸음", "travel_distance", 1000, 20);
        add(defs, "travel_2", "여행자", "travel_distance", 8000, 250);
        add(defs, "travel_3", "탐험가", "travel_distance", 50000, 1500);
        add(defs, "travel_4", "세계 일주", "travel_distance", 200000, 7000);
        add(defs, "nether_visit", "사후세계", "nether_visit", 1, 100);
        add(defs, "end_visit", "모든 것의 끝에서", "end_visit", 1, 250);
        add(defs, "boat_ride", "뱃사공", "boat_distance", 30000, 300);
        add(defs, "horse_ride", "기마병", "horse_distance", 10000, 250);
        add(defs, "minecart_ride", "KTX", "minecart_distance", 5000, 150);
        add(defs, "portal_use_10", "차원 여행자", "portal_use", 10, 80);
        add(defs, "portal_use_100", "차원 중독자", "portal_use", 100, 300);
        add(defs, "nether_walk_10000", "네더 탐험가", "nether_distance", 10000, 250);
        add(defs, "end_walk_10000", "엔드 탐험가", "end_distance", 10000, 350);
        add(defs, "sleep_in_nether", "침대(무기)", "sleep_in_nether", 1, 100);
        add(defs, "respawn_anchor", "네더 거주자", "respawn_anchor", 1, 80);
        add(defs, "map_use", "대동여지도", "map_use", 1, 20);
        add(defs, "compass_use", "길치", "compass_use", 1, 20);
        add(defs, "lodestone", "자기장의 힘", "lodestone", 1, 80);
        add(defs, "book_write", "펜은 최고의 무기", "book_write", 1, 100);
        add(defs, "rename_item", "작명학원", "rename_item", 1, 50);

        add(defs, "playtime_1", "입문자", "playtime", 3600, 30);
        add(defs, "playtime_2", "당직근무", "playtime", 3600 * 12L, 150);
        add(defs, "playtime_3", "그래도 시간은 간다", "playtime", 3600 * 24L * 3L, 1000);
        add(defs, "playtime_4", "폐인", "playtime", 3600 * 24L * 14L, 5000);
        add(defs, "night_owl", "올빼미", "night_owl_count", 10, 250);
        add(defs, "night_owl_2", "잠 좀 자세요", "night_owl_count", 20, 500);
        add(defs, "early_bird", "일찍 일어나는 새", "early_bird_count", 10, 250);

        add(defs, "wood_1", "나무야 미안해", "wood_chop", 1, 10);
        add(defs, "wood_2", "아낌없이 주는 나무", "wood_chop", 100, 80);
        add(defs, "wood_3", "황폐화", "wood_chop", 500, 250);
        add(defs, "wood_4", "나무랄데 없는 벌목", "wood_chop", 2000, 800);
        add(defs, "wood_5", "민둥산", "wood_chop", 5000, 2500);
        add(defs, "wood_6", "벌목의 신", "wood_chop", 15000, 6000);

        add(defs, "farm_1", "첫 수확", "farm_harvest", 1, 10);
        add(defs, "farm_2", "농부 입문", "farm_harvest", 100, 80);
        add(defs, "farm_3", "전업 농부", "farm_harvest", 1000, 300);
        add(defs, "farm_4", "농업 전문가", "farm_harvest", 4000, 1500);
        add(defs, "farm_5", "농업의 신", "farm_harvest", 20000, 5000);

        add(defs, "cook_1", "생애 첫 요리", "cook_count", 1, 20);
        add(defs, "cook_2", "동네 요리사", "cook_count", 60, 150);
        add(defs, "cook_3", "셰프", "cook_count", 300, 800);
        add(defs, "bed_first", "이불이 푹신해", "bed_sleep", 1, 15);
        add(defs, "no_sleep", "불면증", "no_sleep_count", 20, 500);
        add(defs, "die_in_bed", "이불 밖은 위험해", "die_in_bed", 1, 60);
        add(defs, "milk_drink", "키가 쑥쑥", "milk_drink", 50, 50);
        add(defs, "bread_eat", "빵돌이", "bread_eat", 100, 80);
        add(defs, "apples", "Bad Apple", "apple_eat", 100, 80);
        add(defs, "golden_apples", "도금된 사과", "golden_apple_eat", 10, 150);
        add(defs, "enchanted_golden_apple", "당장 사과해", "enchanted_apple_eat", 1, 300);
        add(defs, "eat_rotten_flesh", "살기위해 어디까지", "rotten_flesh_eat", 10, 50);
        add(defs, "eat_spider_eye", "특이한 입맛", "spider_eye_eat", 1, 50);
        add(defs, "breed_animal", "목장주", "breed_count", 50, 120);
        add(defs, "tame_wolf", "인간의 친구", "tame_wolf", 1, 80);
        add(defs, "tame_cat", "고양이 집사", "tame_cat", 1, 80);
        add(defs, "animal_hater", "동물학대", "animal_hater", 5, 60);
        add(defs, "cure_villager", "살아있는 백신", "cure_villager", 1, 200);
        add(defs, "snowball_throw", "눈싸움", "snowball_throw", 100, 80);
        add(defs, "trident_throw", "창을 던져 피해를 입힙니다", "trident_throw", 50, 150);
        add(defs, "crossbow_use", "석궁 장인", "crossbow_fire", 300, 250);

        add(defs, "wither_1", "위더 사냥꾼", "wither_kill", 1, 1200);
        add(defs, "wither_2", "위더 학살자", "wither_kill", 5, 3000);
        add(defs, "wither_3", "위더 농장주", "wither_kill", 20, 8000);
        add(defs, "wither_4", "위더의 천적", "wither_kill", 30, 12000);

        add(defs, "bow_1", "스나이퍼", "bow_kill", 50, 300);
        add(defs, "bow_2", "전설의 스나이퍼", "bow_kill", 500, 2500);
        add(defs, "shield_block", "막았죠?", "shield_block", 1, 50);
        add(defs, "shield_block_500", "백날 때려봐라", "shield_block", 500, 350);
        add(defs, "totem_use", "죽다 살았네", "totem_use", 1, 200);
        add(defs, "totem_use_5", "죽음을 거부하는 자", "totem_use", 5, 600);

        add(defs, "crit_1", "치명타의 신", "crit_kill", 1000, 1500);

        add(defs, "pvp_1", "퍼스트 블러드", "pvp_kill", 1, 150);
        add(defs, "pvp_2", "무법자", "pvp_kill", 10, 700);
        add(defs, "pvp_3", "인간혐오", "pvp_kill", 50, 2500);
        add(defs, "pvp_4", "전쟁광", "pvp_kill", 100, 7000);
        add(defs, "pvp_5", "PVP의 신", "pvp_kill", 400, 10000);
        add(defs, "pvp_pentakill", "펜타킬", "pvp_pentakill", 1, 2000);
        add(defs, "pvp_revenge", "복수 성공", "pvp_revenge", 1, 400);

        add(defs, "depth_y0", "동굴 탐험가", "depth_y0", 1, 50);
        add(defs, "depth_y-50", "심연 탐험가", "depth_y-50", 1, 150);
        add(defs, "depth_y-64", "내핵까지", "depth_y-64", 1, 400);
        add(defs, "height_y256", "구름 위를 걷다", "height_y256", 1, 80);
        add(defs, "height_y320", "하늘 끝까지", "height_y320", 1, 600);

        add(defs, "biome_desert", "메마른 곳", "biome_desert", 1, 80);
        add(defs, "biome_jungle", "정글 탐험", "biome_jungle", 1, 80);
        add(defs, "biome_snow", "제설.. 해야겠지?", "biome_snow", 1, 80);
        add(defs, "biome_mushroom", "버섯섬이다!", "biome_mushroom", 1, 200);
        add(defs, "biome_mangrove", "축축한 늪", "biome_mangrove", 1, 80);
        add(defs, "biome_cherry", "벚꽃 구경", "biome_cherry", 1, 80);
        add(defs, "biome_deep_ocean", "심해와의 조우", "biome_deep_ocean", 1, 150);

        add(defs, "cruise_24h", "하루종일", "cruise_24h", 1, 3000);
        add(defs, "consecutive_days_7", "7일 연속으로", "consecutive_days", 7, 1000);
        add(defs, "consecutive_days_30", "30일 연속으로", "consecutive_days", 30, 5000);

        add(defs, "noob_death", "뉴비", "noob_death", 1, 40);
        add(defs, "coward", "겁쟁이", "coward_count", 5, 80);
        add(defs, "murder_witness", "살인 목격자", "murder_witness", 5, 200);
        add(defs, "beggar_death", "거지", "beggar_death", 1, 40);
        add(defs, "lv30_death", "덧없는 인생", "lv30_death", 1, 100);
        add(defs, "beast_heart", "야수의 심장", "beast_heart", 1, 200);
        add(defs, "spawn_death", "집에 보내줘", "spawn_death", 1, 60);
        add(defs, "full_inv_drop", "오버플로우", "full_inv_drop", 1, 40);
        add(defs, "night_worker", "다크테마", "night_play", 3600 * 50L, 1000);
        add(defs, "afk_5min", "식물인간", "afk_5min", 1, 60);
        add(defs, "buddy_30h", "단짝", "buddy_time_max", 3600 * 30L, 1000);
        add(defs, "greeter", "마중 나온 이웃", "greeter_count", 3, 300);
        add(defs, "lava_diamond", "안전불감증", "lava_diamond", 1, 200);
        add(defs, "bare_hand_kill", "무형검", "bare_hand_kill", 100, 400);
        add(defs, "lonely_death", "고독사", "lonely_death", 1, 60);
        add(defs, "dark_child", "어둠의 자식", "dark_child", 1, 100);
        add(defs, "superman", "슈퍼맨", "superman", 1, 150);
        add(defs, "full_inv_death", "모든 것을 잃었어", "full_inv_death", 1, 100);
        add(defs, "bounce", "탱탱볼", "jump_count", 1000, 60);
        add(defs, "sneak_30s", "아이고 허리야", "sneak_30s", 1, 60);
        add(defs, "dizzy", "어지러워", "dizzy", 1, 160);
        add(defs, "creeper_explode", "레제", "creeper_explode", 10, 100);
        add(defs, "tnt_self", "자폭", "tnt_self_death", 1, 80);
        add(defs, "arrow_self", "자업자득", "arrow_self_hit", 1, 80);
        add(defs, "fall_300", "낙하산이 안 펴져", "fall_300", 1, 200);
        add(defs, "sculk_sensor", "정숙해주시기 바랍니다", "sculk_sensor", 10, 150);
        add(defs, "warden_encounter", "도망가야해", "warden_encounter", 1, 300);
        add(defs, "same_spot_death", "같은 실수 반복하기", "same_spot_death", 1, 100);
        add(defs, "zero_damage_boss", "무결점 플레이", "zero_damage_boss", 1, 4000);
        add(defs, "killed_by_baby", "Hydrogen Baby", "killed_by_baby", 1, 100);
        add(defs, "kill_passive_with_tnt", "과잉진압", "kill_passive_with_tnt", 1, 200);
        add(defs, "shovel_while_rain", "배수로 작업", "shovel_while_rain", 50, 100);
        add(defs, "talk_during_death", "마지막 유언", "talk_during_death", 1, 200);
        add(defs, "open_inventory_death", "전방주시하세요", "open_inventory_death", 1, 90);
        add(defs, "ride_strider", "용암 서퍼", "strider_lava_distance", 100, 200);
        add(defs, "killed_by_falling_anvil", "와장창", "killed_by_falling_anvil", 1, 400);
        add(defs, "throw_egg_1000", "닭의 눈물", "egg_throw", 1000, 150);
        add(defs, "log_in_on_fire", "불타는 귀환", "log_in_on_fire", 1, 90);
        add(defs, "starve_full_inv", "풍요 속의 빈곤", "starve_full_inv", 1, 200);
        add(defs, "log_out_in_lava", "생각할 시간이 필요해", "log_out_in_lava", 1, 90);
        add(defs, "eat_everything", "미식가", "unique_food_eat", 30, 300);
        add(defs, "sprint_into_wall", "우다다다", "sprint_into_wall", 30, 100);
        add(defs, "throw_away_diamond", "사치", "throw_away_diamond", 1, 200);
        add(defs, "pet_creeper", "크리퍼 애호가", "pet_creeper", 10, 400);
        add(defs, "logout_in_air", "지연된 죽음", "logout_in_air", 10, 60);
        add(defs, "gravel_head", "질식사", "gravel_head", 1, 120);
        add(defs, "dig_straight_down", "학습의 동물", "dig_straight_down", 1, 150);
        add(defs, "kill_in_water", "아쿠아맨", "kill_in_water", 100, 240);
        add(defs, "hit_while_eating", "밥 먹을 땐 개도 안 건드려", "hit_while_eating", 50, 150);
        add(defs, "door_spam", "문 고장", "door_spam", 1, 60);
        add(defs, "bed_rejected", "뒤집힌 생활패턴", "bed_rejected", 10, 60);
        add(defs, "wrong_tool", "맨손공사", "wrong_tool", 1000, 240);
        add(defs, "respawn_slow", "현실 부정", "respawn_slow", 1, 60);
        add(defs, "helmet_swap_10", "패션피플", "helmet_swap", 1, 150);
        add(defs, "sneak_unsnek", "인사", "sneak_unsnek", 1, 150);
        add(defs, "talk_to_self", "독백", "talk_to_self", 10, 60);
        add(defs, "same_message", "공허한 외침", "same_message", 1, 60);
        add(defs, "stare_at_wall", "면벽자", "stare_at_wall", 1, 150);
        add(defs, "kill_own_pet", "반인륜적 행위", "kill_own_pet", 1, 320);
        add(defs, "look_up_5min", "목 디스크", "look_up_5min", 1, 60, true);
        add(defs, "look_down_5min", "거북목", "look_down_5min", 1, 60, true);
        add(defs, "swap_hotbar", "재빠른 손", "swap_hotbar", 1, 150);
        add(defs, "place_break_same", "강박증", "place_break_same", 1, 150);
        add(defs, "afk_stare_player", "스토커", "afk_stare_player", 1, 320);
        add(defs, "login_logout_fast", "접속 불량", "login_logout_fast", 1, 60);
        add(defs, "attack_passive", "강약약강", "attack_passive", 1, 320);
        add(defs, "stand_rain_5min", "가랑비에 옷 젖듯", "stand_rain", 1, 60);

        add(defs, "trade_count_1", "트레이드", "trade_count", 1, 20);
        add(defs, "trade_count_2", "이게 흥정이지", "trade_count", 5, 80);
        add(defs, "trade_count_3", "장돌뱅이", "trade_count", 15, 200);
        add(defs, "trade_count_4", "시장에 활기가", "trade_count", 50, 600);
        add(defs, "trade_count_5", "경제가 살아난다", "trade_count", 100, 1500);
        add(defs, "trade_count_6", "시장 그 자체", "trade_count", 500, 2500);

        add(defs, "comeback_3d", "잠깐 다녀왔어", "comeback_3d", 1, 80);
        add(defs, "comeback_7d", "일주일 만의 귀환", "comeback_7d", 1, 150);
        add(defs, "comeback_14d", "2주면 강산이 변한다", "comeback_14d", 1, 200);
        add(defs, "no_death_week", "무사고 7일", "no_death_week", 1, 5000);
        // ---- 0.2 review additions (docs/designs/previous/achievements-review.html, round 1)
        // 야생/탐험
        add(defs, "trial_first", "시련은 셀프", "trial_first", 1L, 300);
        add(defs, "ominous_vault", "불길한 예감은 틀리지 않아", "ominous_vault", 1L, 800);
        add(defs, "heavy_core", "무겁네요..", "heavy_core", 1L, 1200);
        add(defs, "mace_smash", "묵직한 한 방", "mace_smash", 1L, 600);
        add(defs, "one_shot", "한방컷", "one_shot", 1L, 300);
        add(defs, "wind_charge_jump", "바람따라 구름따라", "wind_charge_jump", 1L, 150);
        add(defs, "ancient_city", "쉿, 정숙하세요", "ancient_city", 1L, 300);
        add(defs, "stronghold", "THE END", "stronghold", 1L, 300);
        add(defs, "woodland_mansion", "대저택 발견!", "woodland_mansion", 1L, 500);
        add(defs, "ocean_monument", "해저 피라미드", "ocean_monument", 1L, 300);
        add(defs, "bastion", "돼지 소굴 무단침입", "bastion", 1L, 300);
        add(defs, "end_city", "외곽 신도시", "end_city", 1L, 400);
        add(defs, "elytra_find", "인생 첫 날개", "elytra_find", 1L, 500);
        add(defs, "elytra_10k", "I can fly!", "elytra_distance", 10000L, 1500);
        add(defs, "pale_garden", "창백한 정원", "pale_garden", 1L, 150);
        add(defs, "creaking_heart", "심장추적자", "creaking_heart", 1L, 250);
        add(defs, "biome_badlands", "그랜드 캐니언", "biome_badlands", 1L, 80);
        add(defs, "biome_ice_spikes", "얼음 가시밭", "biome_ice_spikes", 1L, 150);
        add(defs, "biome_collector", "바이옴 도감", "unique_biomes", 30L, 1500);
        add(defs, "biome_collector_2", "진정한 탐험가", "unique_biomes", 50L, 4000);
        add(defs, "far_lands", "너무 멀리 왔어", "far_lands", 1L, 800);
        add(defs, "archaeology", "인디아나 존스", "archaeology", 1L, 200);
        add(defs, "sherd_5", "도자기 덕후", "unique_sherds", 5L, 500);
        add(defs, "sniffer", "냄새 맡는 공룡", "sniffer", 1L, 400);
        add(defs, "mount_camel", "낙타가 무겁다는데요?", "mount_camel", 1L, 150);
        add(defs, "happy_ghast", "가스트 택시", "happy_ghast", 1L, 400);
        add(defs, "dried_ghast", "가스트 키우기", "dried_ghast", 1L, 250);
        add(defs, "nether_roof", "버그 아니고 스끼린데", "nether_roof", 1L, 300, true);
        add(defs, "lost_compass", "길 잃은 나침반", "lost_compass", 1L, 300);

        // 전투
        add(defs, "breeze_kill", "바람 잘 날 없다", "breeze_kill", 10L, 300);
        add(defs, "bogged_kill", "늪지 해골 퇴치", "bogged_kill", 20L, 200);
        add(defs, "creaking_escape", "얼음땡 고수", "creaking_escape", 1L, 400, true);
        add(defs, "piglin_brute", "형님 등판", "piglin_brute", 1L, 300);
        add(defs, "raid_win", "마을 지킴이", "raid_win", 1L, 800);
        add(defs, "raid_win_5", "용병 회사", "raid_win", 5L, 2500);
        add(defs, "ravager", "파괴수 처치!", "ravager", 1L, 300);
        add(defs, "evoker_fang", "럴커 잡기", "evoker_fang", 1L, 300);
        add(defs, "shulker_kill", "셜커상자 털이", "shulker_kill", 20L, 500);
        add(defs, "levitation_fall", "최후의 공중부양", "levitation_fall", 1L, 150, true);
        add(defs, "phantom_kill", "잠 좀 자라니까", "phantom_kill", 30L, 250);
        add(defs, "drowned_trident", "포세이돈의 선물", "drowned_trident", 1L, 400);
        add(defs, "witch_kill", "마녀사냥", "witch_kill", 20L, 200);
        add(defs, "slime_kill", "말랑말랑", "slime_kill", 100L, 150);
        add(defs, "blaze_kill", "불 끄러 왔습니다", "blaze_kill", 30L, 300);
        add(defs, "wither_skeleton_skull", "해골 수집가", "wither_skull_drop", 3L, 600);
        add(defs, "spider_jockey", "거미 기수 격파", "spider_jockey", 1L, 300, true);
        add(defs, "chicken_jockey", "치킨 너겟 기수", "chicken_jockey", 1L, 300, true);
        add(defs, "one_hp_win", "체력 반 칸의 기적", "one_hp_win", 1L, 1500, true);
        add(defs, "creeper_bow", "은밀하게 위대하게", "creeper_bow_kill", 50L, 300);
        add(defs, "wolf_armor", "댕댕이 무장", "wolf_armor", 1L, 150);
        add(defs, "warden_escape", "숨 참고 도망", "warden_escape", 1L, 500, true);
        add(defs, "dragon_egg", "알 도둑", "dragon_egg", 1L, 1000);
        add(defs, "kill_with_pet", "합동 작전", "pet_assist_kill", 100L, 300);
        add(defs, "snow_golem_army", "눈사람 경비대", "snow_golem_build", 10L, 150);
        add(defs, "iron_golem_build", "철거반장 소환", "iron_golem_build", 1L, 150);

        // 채굴/광물
        add(defs, "deepslate_diamond", "심층 다이아", "deepslate_diamond_mine", 100L, 800);
        add(defs, "nether_gold", "네더 금광", "nether_gold_mine", 500L, 300);
        add(defs, "quartz", "석영 수집가", "quartz_mine", 1000L, 500);
        add(defs, "amethyst", "자수정 동굴", "amethyst_mine", 50L, 200);
        add(defs, "fortune_jackpot", "로또 당첨", "fortune_jackpot", 1L, 500, true);
        add(defs, "branch_mine", "두더지", "deep_block_break", 5000L, 1000);
        add(defs, "netherite_tool", "광부의 끝판왕", "netherite_tool", 1L, 800);
        add(defs, "pickaxe_break", "곡괭이 장례식", "pickaxe_break", 10L, 150);
        add(defs, "bedrock_touch", "더는 못 파", "bedrock_touch", 1L, 80, true);
        add(defs, "gravel_flint", "부싯돌 운빨", "gravel_flint", 50L, 150);
        add(defs, "copper_age", "구리 시대", "copper_age", 1L, 200);
        add(defs, "copper_golem", "구리 친구", "copper_golem", 1L, 200);

        // 농사/요리/동물
        add(defs, "fish_1", "낚시꾼", "fish_catch", 1L, 20);
        add(defs, "fish_100", "강태공", "fish_catch", 100L, 300);
        add(defs, "fish_1000", "바다의 왕", "fish_catch", 1000L, 2500);
        add(defs, "fish_treasure", "월척... 아니 보물", "fish_treasure", 1L, 300);
        add(defs, "fish_junk", "환경미화원", "fish_junk", 50L, 100, true);
        add(defs, "brew_1", "연금술 입문", "brew_count", 1L, 50);
        add(defs, "brew_100", "약사", "brew_count", 100L, 500);
        add(defs, "brew_strong", "도핑 검사 불합격", "brew_strong", 1L, 200);
        add(defs, "cake", "생일 축하해", "cake", 1L, 150);
        add(defs, "suspicious_stew", "스튜 맛이 이상해", "suspicious_stew", 1L, 80, true);
        add(defs, "honey", "꿀 빠는 직업", "honey_bottle", 50L, 200);
        add(defs, "bee_sting", "벌집 건들면 이렇게 돼", "bee_sting", 10L, 60, true);
        add(defs, "breed_10_types", "동물 박사", "unique_breeds", 10L, 600);
        add(defs, "blue_axolotl", "0.08%의 기적", "blue_axolotl", 1L, 2000, true);
        add(defs, "parrot_dance", "흥 많은 앵무새", "parrot_dance", 1L, 150, true);
        add(defs, "horse_stats", "명마 길들이기", "horse_stats", 1L, 400);
        add(defs, "armadillo", "갑옷 공급망", "armadillo_scute", 20L, 200);
        add(defs, "pumpkin_farm", "핼러윈 준비", "pumpkin_harvest", 500L, 200);
        add(defs, "vegetarian", "채식주의자", "vegetarian_streak", 200L, 500, true);
        add(defs, "carnivore", "육식주의자", "carnivore_streak", 200L, 300, true);
        add(defs, "pufferfish", "복어 회 뜨기", "pufferfish", 1L, 80, true);
        add(defs, "sheep_rainbow", "무지개 목장", "sheep_rainbow", 1L, 800);

        // 건축/레드스톤
        add(defs, "crafter", "공장 자동화", "crafter_craft", 100L, 400);
        add(defs, "piston_100", "뭘 만들려고..", "piston_place", 50L, 100);
        add(defs, "beacon", "등대지기", "beacon", 1L, 800);
        add(defs, "beacon_max", "피라미드 완성", "beacon_max", 1L, 3000);
        add(defs, "conduit", "바닷속 등불", "conduit", 1L, 800);
        add(defs, "note_block", "작곡가", "note_block_play", 100L, 60, true);
        add(defs, "jukebox", "DJ", "unique_discs", 5L, 300);
        add(defs, "sign_writer", "간판장이", "sign_write", 20L, 80);
        add(defs, "map_wall", "지도 박물관", "map_frame", 16L, 300);
        add(defs, "tnt_minecart", "철도 테러범", "tnt_minecart", 1L, 150, true);
        add(defs, "glass_house", "유리멘탈", "glass_place", 500L, 150);

        // 거래/협동
        add(defs, "give_item", "나눔의 미학", "give_item", 50L, 200);
        add(defs, "give_diamond", "다이아 기부천사", "give_diamond", 1L, 300);
        add(defs, "first_meet", "드디어 사람을 만났다", "first_meet", 1L, 300);
        add(defs, "meet_all", "인싸", "meet_all", 1L, 1500);
        add(defs, "same_bed_area", "한 지붕 두 가족", "same_bed_area", 1L, 300);
        add(defs, "co_boss", "보스 레이드", "co_boss", 1L, 1000);
        add(defs, "carry_friend", "택시 기사", "carry_distance", 1000L, 300);
        add(defs, "revive", "제가 길을 열겠습니다", "revive", 1L, 400);
        add(defs, "barter_piglin", "암시장", "barter_piglin", 100L, 300);
        add(defs, "wandering_trader", "보부상 단골", "wandering_trade", 10L, 200);
        add(defs, "librarian", "사서 섭외 완료", "librarian", 1L, 400);
        add(defs, "hero_village", "마을의 영웅", "hero_village", 1L, 500);

        // 생존 위기
        add(defs, "spawn_alone_day1", "무인도 생존기", "spawn_alone_day1", 1L, 800);
        add(defs, "find_home", "내 고향", "find_home", 1L, 400);
        add(defs, "half_heart_escape", "간당간당", "half_heart_escape", 1L, 300);
        add(defs, "starving_survive", "참을 수 있는 굶주림", "starving_survive", 1L, 200);
        add(defs, "lava_escape", "아 뜨거", "lava_escape", 1L, 300);
        add(defs, "water_bucket_clutch", "물 양동이 클러치", "water_bucket_clutch", 1L, 600, true);
        add(defs, "totem_chain", "목숨이 여러 개", "totem_chain", 1L, 800, true);
        add(defs, "naked_night", "알몸 캠핑", "naked_night", 1L, 400, true);
        add(defs, "first_death_items", "유품 회수", "first_death_items", 1L, 150);
        add(defs, "nether_lost", "네더 미아", "nether_lost", 1L, 400, true);

        // 보이스챗
        add(defs, "voice_first", "잘 들려?", "voice_first", 1L, 20);
        add(defs, "voice_near", "수다쟁이", "voice_near_seconds", 3600L, 500);
        add(defs, "voice_scream_death", "비명횡사", "voice_scream_death", 1L, 200, true);
        add(defs, "voice_silent", "묵언수행", "voice_silent", 1L, 150, true);
        add(defs, "voice_group", "회의 중", "voice_group", 1L, 200);

        // 숨김/웃긴
        add(defs, "chicken_kill_by_egg", "닭이 먼저냐 달걀이 먼저냐", "chicken_kill_by_egg", 1L, 150, true);
        add(defs, "drown_in_cauldron", "가마솥 다이빙", "drown_in_cauldron", 1L, 200, true);
        add(defs, "killed_by_bee_swarm", "꿀벌 대참사", "killed_by_bee_swarm", 1L, 120, true);
        add(defs, "killed_by_pufferfish", "복어 독", "killed_by_pufferfish", 1L, 150, true);
        add(defs, "killed_by_llama", "침 맞고 사망", "killed_by_llama", 1L, 200, true);
        add(defs, "killed_by_goat", "산양 들이받기", "killed_by_goat", 1L, 200, true);
        add(defs, "killed_by_dripstone", "종유석 낙하", "killed_by_dripstone", 1L, 200, true);
        add(defs, "killed_by_sweet_berry", "너무 따가워", "killed_by_sweet_berry", 1L, 150, true);
        add(defs, "killed_by_snowman", "누가 밀었는가", "killed_by_snowman", 1L, 200, true);
        add(defs, "kill_with_fish", "생선으로 뺨때리기", "kill_with_fish", 1L, 100, true);
        add(defs, "rename_pig_dinnerbone", "리버스 돼지", "rename_pig_dinnerbone", 1L, 100, true);
        add(defs, "jeb_sheep", "빛나는 양", "jeb_sheep", 1L, 100, true);
        add(defs, "sleep_on_flowers", "꽃밭에서 잠들다", "sleep_on_flowers", 1L, 80, true);
        add(defs, "anvil_rename_shame", "ㅋㅋㅋ", "anvil_rename_shame", 1L, 60, true);
        add(defs, "boat_on_land", "육지 항해", "boat_land_distance", 100L, 150, true);
        add(defs, "eat_cake_alone", "혼자 먹는 생일 케이크", "eat_cake_alone", 1L, 100, true);
        add(defs, "afk_fall_in_hole", "자리 비움 사고", "afk_fall_in_hole", 1L, 150, true);
        add(defs, "ender_pearl_void", "죽음으로의 텔레포트", "ender_pearl_void", 1L, 200, true);
        add(defs, "killed_by_own_wolf", "나는 너를 믿었는데", "killed_by_own_wolf", 1L, 100, true);
        add(defs, "trident_lightning", "라이트닝 체인", "trident_lightning", 1L, 300, true);
        add(defs, "kill_dragon_with_bed", "침대 막타", "kill_dragon_with_bed", 1L, 1500, true);
        add(defs, "powder_snow", "눈사람 체험", "powder_snow", 1L, 120, true);
        add(defs, "piglin_angry_gold", "금 갑옷이 필요해", "piglin_angry_gold", 1L, 100, true);

        // 갈증
        add(defs, "thirst_zero", "목이 탄다", "thirst_zero", 1L, 30);
        add(defs, "thirst_death", "사막엔 물이 없어", "thirst_death", 1L, 80);
        add(defs, "thirst_oasis", "오아시스", "thirst_oasis", 1L, 300);
        add(defs, "thirst_rain", "하늘이 주신 선\"물\"", "thirst_rain", 50L, 200);

        // 거래
        add(defs, "direct_trade_1", "손에서 손으로", "direct_trade", 1L, 50);
        add(defs, "direct_trade_10", "믿을 만한 거래처", "direct_trade", 10L, 300);
        add(defs, "market_sold_1", "첫 손님", "market_sold", 1L, 80);
        add(defs, "market_sold_10", "장사의 신", "market_sold", 10L, 400);
        add(defs, "market_bought_1", "장 보러 왔어요", "market_bought", 1L, 50);

        // 평판
        add(defs, "rep_up_1", "추천 받는 사람", "rep_up_got", 1L, 50);
        add(defs, "rep_high_10", "동네 유명인", "rep_high", 10L, 300);
        add(defs, "rep_high_30", "마을 스타", "rep_high", 30L, 1000);
        add(defs, "rep_down_1", "뭘 했길래", "rep_down_got", 1L, 10, true);
        add(defs, "rep_low_10", "블랙리스트", "rep_low", 10L, 10, true);
        add(defs, "rep_low_30", "공공의 적", "rep_low", 30L, 10, true);
        add(defs, "vote_cast_1", "한 표 행사", "vote_cast", 1L, 30);

        // 새 광물 (#46)
        add(defs, "adamantite_1", "용암 바다의 보물", "adamantite_mine", 1L, 300);
        add(defs, "adamantite_2", "용암 밑 전세 냄", "adamantite_mine", 15L, 800);
        add(defs, "adamantite_3", "풀셋 각", "adamantite_mine", 90L, 3500);
        add(defs, "adamantite_4", "아다만티움 골격", "adamantite_mine", 200L, 12000);
        add(defs, "meteor_1", "별을 주웠다", "meteor_mine", 1L, 300);
        add(defs, "meteor_2", "운석 사냥꾼", "meteor_mine", 30L, 1500);
        add(defs, "adamantite_ingot", "조각 모음", "adamantite_ingot", 1L, 200);
        add(defs, "astrite_ingot", "별빛 제련", "astrite_ingot", 1L, 300);
        add(defs, "adamantite_block", "81조각의 결실", "adamantite_block", 1L, 1000);
        add(defs, "astrite_block", "별을 통째로", "astrite_block", 1L, 1500);
        add(defs, "adamantite_tool", "네더라이트는 이제 안녕", "adamantite_tool", 1L, 800);
        add(defs, "astrite_smith", "별의 대장장이", "astrite_smith", 1L, 800);
        add(defs, "astrite_template_copy", "복사가 된다고", "astrite_template_copy", 1L, 400);
        add(defs, "full_adamantite_armor", "절대 방어", "full_adamantite_armor", 1L, 2500);
        add(defs, "full_astrite_armor", "우주복", "full_astrite_armor", 1L, 3500);
        add(defs, "adamantite_guard", "간지럽지도 않아", "adamantite_guard", 100L, 400);
        add(defs, "astrite_reflect_kill", "가만히 있었는데요", "astrite_reflect_kill", 10L, 400);
        add(defs, "astrite_heal", "흡혈귀", "astrite_heal", 200L, 600);
        add(defs, "astrite_fall", "별똥별", "astrite_fall", 1L, 300, true);
        add(defs, "ore_no_drop", "헛수고", "ore_no_drop", 1L, 60, true);
        add(defs, "lava_sea_death", "보물을 눈앞에 두고", "lava_sea_death", 1L, 150, true);

        // 새 음식 (#46)
        add(defs, "pot_place", "자취 시작", "pot_place", 1L, 30);
        add(defs, "pot_dish_1", "라면 말고 요리", "pot_dish", 1L, 30);
        add(defs, "pot_dish_2", "백반집 사장", "pot_dish", 64L, 200);
        add(defs, "pot_dish_3", "냄비가 쉴 틈이 없다", "pot_dish", 500L, 800);
        add(defs, "pot_dish_4", "미슐랭 3스타", "pot_dish", 2000L, 2500);
        add(defs, "dish_8", "골고루 먹기", "unique_dish_eat", 8L, 300);
        add(defs, "dish_all", "메뉴판 정복", "unique_dish_eat", 16L, 1500);
        add(defs, "full_course", "풀코스", "full_course", 1L, 300);
        add(defs, "pot_batch", "한 솥 가득", "pot_batch", 1L, 100);
        add(defs, "jerky_eat", "질겅질겅", "jerky_eat", 200L, 120);
        add(defs, "iced_water_hot", "얼음 동동", "iced_water_hot", 10L, 150);
        add(defs, "hotpot_on_fire", "이열치열", "hotpot_on_fire", 1L, 120, true);
        add(defs, "fish_soup_underwater", "산지직송", "fish_soup_underwater", 1L, 120, true);
        add(defs, "cactus_sick", "몸에 좋다며", "cactus_sick", 1L, 60, true);

        // 장기 플레이
        add(defs, "days_30", "한 달 출석", "unique_days", 30L, 1000);
        add(defs, "days_100", "100일 출석", "unique_days", 100L, 4000);
        add(defs, "days_365", "1년 개근", "unique_days", 365L, 15000);
        add(defs, "playtime_100h", "100시간 돌파", "playtime", 360000L, 2000);
        add(defs, "playtime_500h", "편들 주민등록", "playtime", 1800000L, 8000);
        add(defs, "home_base_100d", "터줏대감", "home_base_100d", 1L, 1500);

        add(defs, ALL_ACHIEVEMENTS_ID, "명예의 전당", "all_achievements", 1, 30000);

        // Map.copyOf would shuffle the written order on every server start (#103).
        return Collections.unmodifiableMap(defs);
    }

    private static void add(
        Map<String, AchievementDef> defs,
        String id,
        String name,
        String statKey,
        long threshold,
        int points
    ) {
        add(defs, id, name, statKey, threshold, points, false);
    }

    private static void add(
        Map<String, AchievementDef> defs,
        String id,
        String name,
        String statKey,
        long threshold,
        int points,
        boolean hidden
    ) {
        if (defs.put(id, new AchievementDef(id, name, statKey, threshold, points, hidden)) != null) {
            throw new IllegalStateException("Duplicate achievement id: " + id);
        }
    }
}

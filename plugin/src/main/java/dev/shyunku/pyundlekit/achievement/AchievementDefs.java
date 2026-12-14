package dev.shyunku.pyundlekit.achievement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AchievementDefs {
    public static final String ALL_ACHIEVEMENTS_ID = "all_achievements";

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
        return (int) Math.ceil(getUnlockableCount() * 0.75D);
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

        add(defs, "block_break_1", "첫 삽질", "block_break", 1, 10);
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

        add(defs, "lapis_1", "공군의 색", "lapis_mine", 1, 15);
        add(defs, "lapis_2", "청 금석이좋아 일병", "lapis_mine", 500, 120);
        add(defs, "lapis_3", "파란 피가 흐른다", "lapis_mine", 3000, 600);
        add(defs, "lapis_4", "청금석의 신", "lapis_mine", 20000, 2500);

        add(defs, "iron_1", "철분 보충", "iron_mine", 1, 20);
        add(defs, "iron_2", "철이 철철", "iron_mine", 50, 80);
        add(defs, "iron_3", "총, 균 그리고 쇠", "iron_mine", 100, 150);
        add(defs, "iron_4", "고철덩이", "iron_mine", 500, 500);
        add(defs, "iron_5", "철의 왕", "iron_mine", 1000, 1000);
        add(defs, "iron_6", "제철소장", "iron_mine", 3000, 2500);
        add(defs, "iron_7", "아이언맨", "iron_mine", 10000, 6000);

        add(defs, "gold_1", "비트코인보다 금!", "gold_mine", 1, 20);
        add(defs, "gold_2", "금반지", "gold_mine", 50, 80);
        add(defs, "gold_3", "금괴단지", "gold_mine", 100, 150);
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
        add(defs, "diamond_8", "다이아의 신", "diamond_mine", 10000, 20000);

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
        add(defs, "mob_kill_2", "신병", "mob_kill", 50, 80);
        add(defs, "mob_kill_3", "일병", "mob_kill", 200, 300);
        add(defs, "mob_kill_4", "상병", "mob_kill", 500, 800);
        add(defs, "mob_kill_5", "병장", "mob_kill", 1500, 2500);
        add(defs, "mob_kill_6", "전문하사 할래?", "mob_kill", 4000, 6000);
        add(defs, "mob_kill_7", "에이스", "mob_kill", 10000, 15000);
        add(defs, "kill_chicken", "치킨런", "chicken_kill", 100, 80);
        add(defs, "kill_cow", "도축업자", "cow_kill", 100, 80);
        add(defs, "kill_creeper", "폭탄제거반", "creeper_kill", 50, 150);
        add(defs, "kill_enderman", "뭘 쳐다봐?", "enderman_kill", 50, 200);
        add(defs, "kill_ghast", "러브레터 차단", "ghast_kill", 20, 300);
        add(defs, "kill_elder_guardian", "심해의 공포", "elder_guardian_kill", 1, 1000);
        add(defs, "warden_kill", "괴물을 죽인 괴물", "warden_kill", 1, 2500);

        add(defs, "dragon_1", "용사", "dragon_kill", 1, 1500);
        add(defs, "dragon_2", "2회차", "dragon_kill", 2, 2500);
        add(defs, "dragon_3", "드래곤의 천적", "dragon_kill", 5, 5000);
        add(defs, "dragon_4", "드래곤 슬레이어", "dragon_kill", 10, 12000);

        add(defs, "death_1", "죽어도 전역은 없어", "death_count", 1, 10);
        add(defs, "death_2", "죽고 또 죽고", "death_count", 20, 50);
        add(defs, "death_3", "인생 100회차", "death_count", 50, 100);
        add(defs, "death_4", "난 죽음을 선택하겠다", "death_count", 100, 250);
        add(defs, "death_5", "Death Expert", "death_count", 200, 500);
        add(defs, "death_6", "회색 화면", "death_count", 500, 1000);
        add(defs, "death_7", "죽음의 화신", "death_count", 1200, 2000);

        add(defs, "death_fall", "I can fly!", "death_fall", 1, 20);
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
        add(defs, "playtime_3", "그래도 국방시계는 간다", "playtime", 3600 * 24L * 3L, 1000);
        add(defs, "playtime_4", "폐인", "playtime", 3600 * 24L * 14L, 5000);
        add(defs, "night_owl", "야간근무", "night_owl_count", 10, 250);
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
        add(defs, "cook_2", "작통 요리사", "cook_count", 60, 150);
        add(defs, "cook_3", "작통 셰프", "cook_count", 300, 800);
        add(defs, "bed_first", "동이불이 푹신해", "bed_sleep", 1, 15);
        add(defs, "no_sleep", "불면증", "no_sleep_count", 20, 200);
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
        add(defs, "wither_4", "위더의 천적", "wither_kill", 50, 18000);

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

        add(defs, "cruise_24h", "짱 근무", "cruise_24h", 1, 3000);
        add(defs, "consecutive_days_7", "7일 연속으로", "consecutive_days", 7, 1000);
        add(defs, "consecutive_days_30", "30일 연속으로", "consecutive_days", 30, 5000);
        add(defs, "weekend_6h", "주말 외출 제한", "weekend_6h", 1, 400);

        add(defs, "noob_death", "뉴비", "noob_death", 1, 40);
        add(defs, "phoenix", "불사조", "phoenix_count", 20, 200);
        add(defs, "coward", "겁쟁이", "coward_count", 5, 80);
        add(defs, "murder_witness", "살인 목격자", "murder_witness", 10, 200);
        add(defs, "beggar_death", "거지", "beggar_death", 1, 40);
        add(defs, "lv30_death", "덧없는 인생", "lv30_death", 1, 100);
        add(defs, "beast_heart", "야수의 심장", "beast_heart", 1, 200);
        add(defs, "spawn_death", "집에 가고 싶다", "spawn_death", 1, 60);
        add(defs, "full_inv_drop", "오버플로우", "full_inv_drop", 1, 40);
        add(defs, "night_worker", "다크테마", "night_play", 3600 * 50L, 1000);
        add(defs, "afk_5min", "식물인간", "afk_5min", 1, 60);
        add(defs, "buddy_30h", "전우야", "buddy_time_max", 3600 * 30L, 1000);
        add(defs, "greeter", "생활관장", "greeter_count", 5, 300);
        add(defs, "lava_diamond", "안전불감증", "lava_diamond", 1, 200);
        add(defs, "bare_hand_kill", "무형검", "bare_hand_kill", 100, 400);
        add(defs, "first_night", "첫날밤", "first_night", 1, 200);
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
        add(defs, "look_up_5min", "목 디스크", "look_up_5min", 1, 60);
        add(defs, "look_down_5min", "거북목", "look_down_5min", 1, 60);
        add(defs, "swap_hotbar", "재빠른 손", "swap_hotbar", 1, 150);
        add(defs, "inventory_open_1000", "인벤토리 중독", "inventory_open", 1000, 150);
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
        add(defs, "trade_count_6", "시장 그 자체", "trade_count", 500, 8000);

        add(defs, "score_1000", "1000점 달성!", "score", 1000, 50);
        add(defs, "score_10000", "10000점 달성!", "score", 10000, 300);
        add(defs, "score_100000", "10만점 달성!", "score", 100000, 2000);
        add(defs, "comeback_3d", "외출 복귀", "comeback_3d", 1, 80);
        add(defs, "comeback_7d", "휴가 복귀", "comeback_7d", 1, 150);
        add(defs, "comeback_14d", "2주면 강산이 변한다", "comeback_14d", 1, 200);
        add(defs, "no_death_week", "무사고 7일", "no_death_week", 1, 5000);
        add(defs, ALL_ACHIEVEMENTS_ID, "전역이다!", "all_achievements", 1, 30000);

        return Map.copyOf(defs);
    }

    private static void add(
        Map<String, AchievementDef> defs,
        String id,
        String name,
        String statKey,
        long threshold,
        int points
    ) {
        defs.put(id, new AchievementDef(id, name, statKey, threshold, points));
    }
}

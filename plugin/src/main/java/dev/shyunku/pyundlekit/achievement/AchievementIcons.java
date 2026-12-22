package dev.shyunku.pyundlekit.achievement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Icon for each achievement tile in the client menu, keyed by the achievement's stat.
 * "minecraft:*" is a vanilla item rendered as an item; "pyundle:*" is one of the
 * client mod's own textures (assets/pyundlekit/textures/gui/achievement/*.png),
 * used only where no vanilla item fits; "pyundlekit:*" is one of our items, drawn with its item model.
 * Every achievement looks different: achievements whose stat has several thresholds share
 * one item and show a tier numeral (I, II, ...), everything else gets its own item through
 * an id override (docs/designs: achievement icon overlap review).
 */
public final class AchievementIcons {
    private static final String FALLBACK = "minecraft:book";
    private static final Map<String, String> ICONS = createIcons();
    private static final Map<String, String> ID_ICONS = createIdIcons();
    private static volatile Map<String, Integer> tiers;

    private AchievementIcons() {
    }

    public static String iconFor(AchievementDef definition) {
        String byId = ID_ICONS.get(definition.id());
        return byId != null ? byId : ICONS.getOrDefault(baseKey(definition), FALLBACK);
    }

    /** 1-based tier among achievements of the same stat (lowest threshold first); 0 when alone. */
    public static int tierFor(AchievementDef definition) {
        Map<String, Integer> current = tiers;
        if (current == null) {
            current = createTiers();
            tiers = current;
        }
        return current.getOrDefault(definition.id(), 0);
    }

    private static String baseKey(AchievementDef definition) {
        String statKey = definition.statKey();
        int separator = statKey.indexOf(':');
        return separator < 0 ? statKey : statKey.substring(0, separator);
    }

    private static Map<String, Integer> createTiers() {
        Map<String, List<AchievementDef>> byStat = new LinkedHashMap<>();
        for (AchievementDef definition : AchievementDefs.DEFS.values()) {
            if (!AchievementDefs.ALL_ACHIEVEMENTS_ID.equals(definition.id())) {
                byStat.computeIfAbsent(baseKey(definition), key -> new ArrayList<>()).add(definition);
            }
        }
        Map<String, Integer> result = new HashMap<>();
        for (List<AchievementDef> series : byStat.values()) {
            if (series.size() < 2) {
                continue;
            }
            List<AchievementDef> sorted = new ArrayList<>(series);
            sorted.sort(Comparator.comparingLong(AchievementDef::threshold));
            for (int i = 0; i < sorted.size(); i++) {
                result.put(sorted.get(i).id(), i + 1);
            }
        }
        return result;
    }

    /** Achievements that would otherwise share an item with an unrelated achievement. */
    private static Map<String, String> createIdIcons() {
        Map<String, String> ids = new HashMap<>();
        ids.put("armor_durability", "minecraft:chainmail_chestplate"); // 닳고 닳은 전투복
        ids.put("fortune_3", "minecraft:lapis_block"); // 금손
        ids.put("mending", "minecraft:iron_ingot"); // 자가수복
        ids.put("sharpness_5", "minecraft:diamond_axe"); // 예리한 날
        ids.put("protection_4", "minecraft:netherite_helmet"); // 보호 본능
        ids.put("death_fire", "minecraft:orange_candle"); // 불장난
        ids.put("death_explode", "minecraft:firework_star"); // 알라후아크바르
        ids.put("death_mob", "minecraft:husk_spawn_egg"); // 살살 때려주세요
        ids.put("no_sleep", "minecraft:glow_berries"); // 불면증
        ids.put("cure_villager", "minecraft:splash_potion"); // 살아있는 백신
        ids.put("depth_y-64", "minecraft:deepslate_bricks"); // 내핵까지
        ids.put("cruise_24h", "minecraft:daylight_detector"); // 하루종일
        ids.put("coward", "minecraft:white_dye"); // 겁쟁이
        ids.put("beggar_death", "minecraft:stick"); // 거지
        ids.put("lv30_death", "minecraft:sculk_catalyst"); // 덧없는 인생
        ids.put("afk_5min", "minecraft:firefly_bush"); // 식물인간
        ids.put("buddy_30h", "minecraft:pink_petals"); // 단짝
        ids.put("greeter", "minecraft:oak_hanging_sign"); // 마중 나온 이웃
        ids.put("superman", "minecraft:red_cushion"); // 슈퍼맨
        ids.put("full_inv_death", "minecraft:chest_minecart"); // 모든 것을 잃었어
        ids.put("same_spot_death", "minecraft:bone_block"); // 같은 실수 반복하기
        ids.put("kill_passive_with_tnt", "minecraft:cooked_mutton"); // 과잉진압
        ids.put("talk_during_death", "minecraft:written_book"); // 마지막 유언
        ids.put("open_inventory_death", "minecraft:crafting_table"); // 전방주시하세요
        ids.put("killed_by_falling_anvil", "minecraft:damaged_anvil"); // 와장창
        ids.put("starve_full_inv", "minecraft:pumpkin_pie"); // 풍요 속의 빈곤
        ids.put("log_out_in_lava", "minecraft:magma_cream"); // 생각할 시간이 필요해
        ids.put("eat_everything", "minecraft:rabbit_stew"); // 미식가
        ids.put("throw_away_diamond", "minecraft:diamond_shovel"); // 사치
        ids.put("pet_creeper", "minecraft:creeper_spawn_egg"); // 크리퍼 애호가
        ids.put("logout_in_air", "minecraft:light_gray_candle"); // 지연된 죽음
        ids.put("kill_in_water", "minecraft:prismarine_crystals"); // 아쿠아맨
        ids.put("hit_while_eating", "minecraft:baked_potato"); // 밥 먹을 땐 개도 안 건드려
        ids.put("bed_rejected", "minecraft:spider_spawn_egg"); // 뒤집힌 생활패턴
        ids.put("respawn_slow", "minecraft:soul_campfire"); // 현실 부정
        ids.put("sneak_unsnek", "minecraft:chainmail_leggings"); // 인사
        ids.put("same_message", "minecraft:repeater"); // 공허한 외침
        ids.put("look_up_5min", "minecraft:end_rod"); // 목 디스크
        ids.put("look_down_5min", "minecraft:turtle_scute"); // 거북목
        ids.put("afk_stare_player", "minecraft:observer"); // 스토커
        ids.put("stand_rain_5min", "minecraft:light_blue_dye"); // 가랑비에 옷 젖듯
        ids.put("comeback_3d", "minecraft:birch_door"); // 잠깐 다녀왔어
        ids.put("comeback_7d", "minecraft:spruce_door"); // 일주일 만의 귀환
        ids.put("comeback_14d", "minecraft:iron_door"); // 2주면 강산이 변한다
        ids.put("no_death_week", "minecraft:chainmail_helmet"); // 무사고 7일
        ids.put("ancient_city", "minecraft:warden_spawn_egg"); // 쉿, 정숙하세요
        ids.put("woodland_mansion", "minecraft:woodland_mansion_map"); // 대저택 발견!
        ids.put("elytra_10k", "minecraft:breeze_spawn_egg"); // I can fly!
        ids.put("biome_collector", "minecraft:map"); // 바이옴 도감
        ids.put("biome_collector_2", "minecraft:map"); // 진정한 탐험가
        ids.put("far_lands", "minecraft:barrier"); // 너무 멀리 왔어
        ids.put("mount_camel", "minecraft:camel_spawn_egg"); // 낙타가 무겁다는데요?
        ids.put("nether_roof", "minecraft:red_mushroom"); // 버그 아니고 스끼린데
        ids.put("lost_compass", "minecraft:buried_mineshaft_map"); // 길 잃은 나침반
        ids.put("bogged_kill", "minecraft:bogged_spawn_egg"); // 늪지 해골 퇴치
        ids.put("raid_win", "minecraft:ominous_bottle"); // 마을 지킴이
        ids.put("raid_win_5", "minecraft:ominous_bottle"); // 용병 회사
        ids.put("ravager", "minecraft:ravager_spawn_egg"); // 파괴수 처치!
        ids.put("evoker_fang", "minecraft:evoker_spawn_egg"); // 럴커 잡기
        ids.put("levitation_fall", "minecraft:shulker_spawn_egg"); // 최후의 공중부양
        ids.put("phantom_kill", "minecraft:phantom_spawn_egg"); // 잠 좀 자라니까
        ids.put("drowned_trident", "minecraft:drowned_spawn_egg"); // 포세이돈의 선물
        ids.put("wither_skeleton_skull", "minecraft:wither_skeleton_spawn_egg"); // 해골 수집가
        ids.put("chicken_jockey", "minecraft:chicken_spawn_egg"); // 치킨 너겟 기수
        ids.put("one_hp_win", "minecraft:glistering_melon_slice"); // 체력 반 칸의 기적
        ids.put("creeper_bow", "minecraft:lime_candle"); // 은밀하게 위대하게
        ids.put("kill_with_pet", "minecraft:wolf_spawn_egg"); // 합동 작전
        ids.put("snow_golem_army", "minecraft:snow"); // 눈사람 경비대
        ids.put("fortune_jackpot", "minecraft:diamond_pickaxe"); // 로또 당첨
        ids.put("branch_mine", "minecraft:copper_pickaxe"); // 두더지
        ids.put("fish_treasure", "minecraft:nautilus_shell"); // 월척... 아니 보물
        ids.put("fish_junk", "minecraft:lily_pad"); // 환경미화원
        ids.put("breed_10_types", "minecraft:cow_spawn_egg"); // 동물 박사
        ids.put("give_item", "minecraft:hopper"); // 나눔의 미학
        ids.put("give_diamond", "minecraft:diamond_horse_armor"); // 다이아 기부천사
        ids.put("first_meet", "minecraft:villager_spawn_egg"); // 드디어 사람을 만났다
        ids.put("same_bed_area", "minecraft:pink_cushion"); // 한 지붕 두 가족
        ids.put("carry_friend", "minecraft:furnace_minecart"); // 택시 기사
        ids.put("revive", "minecraft:lingering_potion"); // 제가 길을 열겠습니다
        ids.put("wandering_trader", "minecraft:wandering_trader_spawn_egg"); // 보부상 단골
        ids.put("librarian", "minecraft:book"); // 사서 섭외 완료
        ids.put("find_home", "minecraft:plains_village_map"); // 내 고향
        ids.put("starving_survive", "minecraft:dried_kelp"); // 참을 수 있는 굶주림
        ids.put("lava_escape", "minecraft:strider_spawn_egg"); // 아 뜨거
        ids.put("totem_chain", "minecraft:iron_chain"); // 목숨이 여러 개
        ids.put("naked_night", "minecraft:rabbit_hide"); // 알몸 캠핑
        ids.put("first_death_items", "minecraft:buried_treasure_map"); // 유품 회수
        ids.put("nether_lost", "minecraft:crying_obsidian"); // 네더 미아
        ids.put("voice_first", "minecraft:jukebox"); // 잘 들려?
        ids.put("voice_silent", "minecraft:white_candle"); // 묵언수행
        ids.put("chicken_kill_by_egg", "minecraft:brown_egg"); // 닭이 먼저냐 달걀이 먼저냐
        ids.put("killed_by_bee_swarm", "minecraft:bee_spawn_egg"); // 꿀벌 대참사
        ids.put("killed_by_pufferfish", "minecraft:pufferfish_bucket"); // 복어 독
        ids.put("killed_by_llama", "minecraft:llama_spawn_egg"); // 침 맞고 사망
        ids.put("killed_by_goat", "minecraft:goat_spawn_egg"); // 산양 들이받기
        ids.put("killed_by_snowman", "minecraft:snow_golem_spawn_egg"); // 누가 밀었는가
        ids.put("kill_with_fish", "minecraft:salmon"); // 생선으로 뺨때리기
        ids.put("rename_pig_dinnerbone", "minecraft:carrot_on_a_stick"); // 리버스 돼지
        ids.put("anvil_rename_shame", "minecraft:paper"); // ㅋㅋㅋ
        ids.put("boat_on_land", "minecraft:dirt"); // 육지 항해
        ids.put("eat_cake_alone", "minecraft:candle"); // 혼자 먹는 생일 케이크
        ids.put("afk_fall_in_hole", "minecraft:bucket"); // 자리 비움 사고
        ids.put("ender_pearl_void", "minecraft:chorus_fruit"); // 죽음으로의 텔레포트
        ids.put("killed_by_own_wolf", "minecraft:red_candle"); // 나는 너를 믿었는데
        ids.put("trident_lightning", "minecraft:copper_ingot"); // 라이트닝 체인
        ids.put("kill_dragon_with_bed", "minecraft:dragon_breath"); // 침대 막타
        ids.put("days_30", "minecraft:knowledge_book"); // 한 달 출석
        ids.put("days_100", "minecraft:knowledge_book"); // 100일 출석
        ids.put("days_365", "minecraft:knowledge_book"); // 1년 개근
        ids.put("home_base_100d", "minecraft:campfire"); // 터줏대감
        ids.put("thirst_zero", "minecraft:sponge"); // 목이 탄다
        ids.put("thirst_death", "minecraft:sandstone"); // 사막엔 물이 없어
        ids.put("thirst_oasis", "minecraft:sugar_cane"); // 오아시스
        ids.put("thirst_rain", "minecraft:blue_orchid"); // 하늘이 주신 선"물"
        ids.put("direct_trade_1", "minecraft:emerald");
        ids.put("direct_trade_10", "minecraft:emerald_block");
        ids.put("market_sold_1", "minecraft:chest");
        ids.put("market_sold_10", "minecraft:barrel");
        ids.put("market_bought_1", "minecraft:bundle");
        ids.put("rep_up_1", "minecraft:sunflower");
        ids.put("rep_high_10", "minecraft:golden_apple");
        ids.put("rep_high_30", "minecraft:enchanted_golden_apple");
        ids.put("rep_down_1", "minecraft:rotten_flesh");
        ids.put("rep_low_10", "minecraft:poisonous_potato");
        ids.put("rep_low_30", "minecraft:wither_skeleton_skull");
        ids.put("vote_cast_1", "minecraft:writable_book");
        return ids;
    }

    private static Map<String, String> createIcons() {
        Map<String, String> icons = new HashMap<>();
        icons.put("diamond_mine", "minecraft:diamond");
        icons.put("mob_kill", "minecraft:iron_sword");
        icons.put("iron_mine", "minecraft:raw_iron");
        icons.put("gold_mine", "minecraft:raw_gold");
        icons.put("death_count", "minecraft:skeleton_skull");
        icons.put("wood_chop", "minecraft:oak_log");
        icons.put("trade_count", "minecraft:emerald");
        icons.put("block_break", "minecraft:iron_pickaxe");
        icons.put("pvp_kill", "minecraft:diamond_sword");
        icons.put("farm_harvest", "minecraft:wheat");
        icons.put("wither_kill", "minecraft:wither_skeleton_skull");
        icons.put("travel_distance", "minecraft:leather_boots");
        icons.put("redstone_mine", "minecraft:redstone");
        icons.put("playtime", "minecraft:clock");
        icons.put("netherite_mine", "minecraft:ancient_debris");
        icons.put("lapis_mine", "minecraft:lapis_lazuli");
        icons.put("emerald_mine", "minecraft:emerald_ore");
        icons.put("dragon_kill", "minecraft:dragon_head");
        icons.put("copper_mine", "minecraft:raw_copper");
        icons.put("coal_mine", "minecraft:coal");
        icons.put("score", "pyundle:trophy");
        icons.put("enchant_count", "minecraft:enchanting_table");
        icons.put("cook_count", "minecraft:furnace");
        icons.put("totem_use", "minecraft:totem_of_undying");
        icons.put("shield_block", "minecraft:shield");
        icons.put("portal_use", "minecraft:obsidian");
        icons.put("night_owl_count", "minecraft:phantom_membrane");
        icons.put("consecutive_days", "pyundle:calendar");
        icons.put("bow_kill", "minecraft:bow");
        icons.put("zero_damage_boss", "minecraft:nether_star");
        icons.put("wrong_tool", "minecraft:wooden_shovel");
        icons.put("weekend_6h", "pyundle:calendar");
        icons.put("warden_kill", "minecraft:echo_shard");
        icons.put("warden_encounter", "minecraft:sculk_shrieker");
        icons.put("unique_food_eat", "minecraft:cake");
        icons.put("turtle_helmet", "minecraft:turtle_helmet");
        icons.put("trident_throw", "minecraft:trident");
        icons.put("tnt_self_death", "minecraft:tnt");
        icons.put("throw_away_diamond", "minecraft:dropper");
        icons.put("tame_wolf", "minecraft:bone");
        icons.put("tame_cat", "minecraft:cod");
        icons.put("talk_to_self", "pyundle:chat");
        icons.put("talk_during_death", "pyundle:chat");
        icons.put("swap_hotbar", "minecraft:bundle");
        icons.put("superman", "minecraft:elytra");
        icons.put("strider_lava_distance", "minecraft:warped_fungus_on_a_stick");
        icons.put("starve_full_inv", "minecraft:rotten_flesh");
        icons.put("stare_at_wall", "pyundle:eye");
        icons.put("stand_rain", "minecraft:water_bucket");
        icons.put("sprint_into_wall", "minecraft:cobblestone_wall");
        icons.put("spider_eye_eat", "minecraft:spider_eye");
        icons.put("spawn_death", "minecraft:recovery_compass");
        icons.put("snowball_throw", "minecraft:snowball");
        icons.put("sneak_unsnek", "minecraft:leather_leggings");
        icons.put("sneak_30s", "minecraft:leather_leggings");
        icons.put("sleep_in_nether", "minecraft:fire_charge");
        icons.put("silk_touch", "minecraft:enchanted_book");
        icons.put("shovel_while_rain", "minecraft:iron_shovel");
        icons.put("sharpness_5", "minecraft:enchanted_book");
        icons.put("sculk_sensor", "minecraft:sculk_sensor");
        icons.put("same_spot_death", "minecraft:bone");
        icons.put("same_message", "pyundle:chat");
        icons.put("rotten_flesh_eat", "minecraft:rotten_flesh");
        icons.put("respawn_slow", "minecraft:clock");
        icons.put("respawn_anchor", "minecraft:respawn_anchor");
        icons.put("rename_item", "minecraft:name_tag");
        icons.put("pvp_revenge", "minecraft:golden_sword");
        icons.put("pvp_pentakill", "minecraft:netherite_sword");
        icons.put("pumpkin_head", "minecraft:carved_pumpkin");
        icons.put("protection_4", "minecraft:enchanted_book");
        icons.put("place_break_same", "minecraft:grass_block");
        icons.put("phoenix_count", "minecraft:totem_of_undying");
        icons.put("pet_creeper", "minecraft:creeper_head");
        icons.put("open_inventory_death", "minecraft:chest");
        icons.put("noob_death", "minecraft:wooden_sword");
        icons.put("no_sleep_count", "minecraft:phantom_membrane");
        icons.put("no_death_week", "pyundle:calendar");
        icons.put("night_play", "minecraft:lantern");
        icons.put("nether_visit", "minecraft:netherrack");
        icons.put("nether_distance", "minecraft:crimson_nylium");
        icons.put("murder_witness", "minecraft:spyglass");
        icons.put("mob_head", "minecraft:zombie_head");
        icons.put("minecart_distance", "minecraft:minecart");
        icons.put("milk_drink", "minecraft:milk_bucket");
        icons.put("mending", "minecraft:enchanted_book");
        icons.put("map_use", "minecraft:filled_map");
        icons.put("lv30_death", "minecraft:experience_bottle");
        icons.put("look_up_5min", "pyundle:eye");
        icons.put("look_down_5min", "pyundle:eye");
        icons.put("lonely_death", "minecraft:dead_bush");
        icons.put("logout_in_air", "minecraft:feather");
        icons.put("login_logout_fast", "pyundle:door");
        icons.put("log_out_in_lava", "minecraft:lava_bucket");
        icons.put("log_in_on_fire", "minecraft:flint_and_steel");
        icons.put("lodestone", "minecraft:lodestone");
        icons.put("lava_diamond", "minecraft:diamond_ore");
        icons.put("killed_by_falling_anvil", "minecraft:anvil");
        icons.put("killed_by_baby", "minecraft:zombie_spawn_egg");
        icons.put("kill_passive_with_tnt", "minecraft:tnt_minecart");
        icons.put("kill_own_pet", "minecraft:lead");
        icons.put("kill_in_water", "minecraft:pufferfish");
        icons.put("jump_count", "minecraft:rabbit_foot");
        icons.put("inventory_open", "minecraft:chest");
        icons.put("horse_distance", "minecraft:saddle");
        icons.put("hit_while_eating", "minecraft:cooked_beef");
        icons.put("helmet_swap", "minecraft:iron_helmet");
        icons.put("height_y320", "minecraft:firework_rocket");
        icons.put("height_y256", "minecraft:ladder");
        icons.put("grindstone_use", "minecraft:grindstone");
        icons.put("greeter_count", "pyundle:chat");
        icons.put("gravel_head", "minecraft:gravel");
        icons.put("golden_apple_eat", "minecraft:golden_apple");
        icons.put("ghast_kill", "minecraft:ghast_tear");
        icons.put("full_netherite_armor", "minecraft:netherite_chestplate");
        icons.put("full_iron_armor", "minecraft:iron_chestplate");
        icons.put("full_inv_drop", "minecraft:dropper");
        icons.put("full_inv_death", "minecraft:chest");
        icons.put("full_enchant_armor", "minecraft:golden_chestplate");
        icons.put("full_diamond_armor", "minecraft:diamond_chestplate");
        icons.put("full_armor", "minecraft:leather_chestplate");
        icons.put("fortune_3", "minecraft:enchanted_book");
        icons.put("first_night", "minecraft:torch");
        icons.put("fall_300", "minecraft:feather");
        icons.put("end_visit", "minecraft:end_portal_frame");
        icons.put("end_distance", "minecraft:end_stone");
        icons.put("enderman_kill", "minecraft:ender_pearl");
        icons.put("enchanted_apple_eat", "minecraft:enchanted_golden_apple");
        icons.put("enchant_lv30", "minecraft:experience_bottle");
        icons.put("elder_guardian_kill", "minecraft:wet_sponge");
        icons.put("egg_throw", "minecraft:egg");
        icons.put("early_bird_count", "minecraft:sunflower");
        icons.put("door_spam", "minecraft:oak_door");
        icons.put("dizzy", "pyundle:swirl");
        icons.put("dig_straight_down", "minecraft:stone_pickaxe");
        icons.put("die_in_bed", "minecraft:red_bed");
        icons.put("depth_y0", "minecraft:stone");
        icons.put("depth_y-64", "minecraft:bedrock");
        icons.put("depth_y-50", "minecraft:deepslate");
        icons.put("death_void", "minecraft:black_concrete");
        icons.put("death_starve", "minecraft:bowl");
        icons.put("death_mob", "minecraft:zombie_head");
        icons.put("death_magic", "minecraft:potion");
        icons.put("death_lightning", "minecraft:lightning_rod");
        icons.put("death_lava", "minecraft:lava_bucket");
        icons.put("death_fire", "minecraft:blaze_powder");
        icons.put("death_fall", "minecraft:hay_block");
        icons.put("death_explode", "minecraft:tnt");
        icons.put("death_drown", "minecraft:kelp");
        icons.put("death_cactus", "minecraft:cactus");
        icons.put("dark_child", "minecraft:black_dye");
        icons.put("cure_villager", "minecraft:golden_carrot");
        icons.put("cruise_24h", "minecraft:clock");
        icons.put("crossbow_fire", "minecraft:crossbow");
        icons.put("crit_kill", "minecraft:netherite_axe");
        icons.put("creeper_kill", "minecraft:gunpowder");
        icons.put("creeper_explode", "minecraft:creeper_head");
        icons.put("coward_count", "minecraft:white_banner");
        icons.put("cow_kill", "minecraft:beef");
        icons.put("compass_use", "minecraft:compass");
        icons.put("comeback_7d", "pyundle:door");
        icons.put("comeback_3d", "pyundle:door");
        icons.put("comeback_14d", "pyundle:door");
        icons.put("chicken_kill", "minecraft:chicken");
        icons.put("buddy_time_max", "minecraft:poppy");
        icons.put("breed_count", "minecraft:wheat_seeds");
        icons.put("bread_eat", "minecraft:bread");
        icons.put("book_write", "minecraft:writable_book");
        icons.put("boat_distance", "minecraft:oak_boat");
        icons.put("biome_snow", "minecraft:snow_block");
        icons.put("biome_mushroom", "minecraft:red_mushroom_block");
        icons.put("biome_mangrove", "minecraft:mangrove_propagule");
        icons.put("biome_jungle", "minecraft:jungle_sapling");
        icons.put("biome_desert", "minecraft:sand");
        icons.put("biome_deep_ocean", "minecraft:heart_of_the_sea");
        icons.put("biome_cherry", "minecraft:cherry_sapling");
        icons.put("beggar_death", "minecraft:bowl");
        icons.put("bed_sleep", "minecraft:white_bed");
        icons.put("bed_rejected", "minecraft:red_bed");
        icons.put("beast_heart", "minecraft:porkchop");
        icons.put("bare_hand_kill", "minecraft:leather");
        icons.put("attack_passive", "minecraft:pig_spawn_egg");
        icons.put("arrow_self_hit", "minecraft:arrow");
        icons.put("armor_equip", "minecraft:armor_stand");
        icons.put("armor_durability", "minecraft:anvil");
        icons.put("apple_eat", "minecraft:apple");
        icons.put("anvil_use", "minecraft:anvil");
        icons.put("animal_hater", "minecraft:iron_axe");
        icons.put("afk_stare_player", "pyundle:eye");
        icons.put("afk_5min", "minecraft:clock");
        // 0.2 review additions
icons.put("trial_first", "minecraft:trial_key");
        icons.put("ominous_vault", "minecraft:ominous_trial_key");
        icons.put("heavy_core", "minecraft:heavy_core");
        icons.put("mace_smash", "minecraft:mace");
        icons.put("one_shot", "minecraft:netherite_sword");
        icons.put("wind_charge_jump", "minecraft:wind_charge");
        icons.put("ancient_city", "minecraft:sculk_shrieker");
        icons.put("stronghold", "minecraft:ender_eye");
        icons.put("woodland_mansion", "minecraft:totem_of_undying");
        icons.put("ocean_monument", "minecraft:prismarine_shard");
        icons.put("bastion", "minecraft:gilded_blackstone");
        icons.put("end_city", "minecraft:purpur_block");
        icons.put("elytra_find", "minecraft:elytra");
        icons.put("elytra_distance", "minecraft:elytra");
        icons.put("pale_garden", "minecraft:pale_oak_log");
        icons.put("creaking_heart", "minecraft:creaking_heart");
        icons.put("biome_badlands", "minecraft:terracotta");
        icons.put("biome_ice_spikes", "minecraft:packed_ice");
        icons.put("unique_biomes", "minecraft:filled_map");
        icons.put("far_lands", "minecraft:compass");
        icons.put("archaeology", "minecraft:brush");
        icons.put("unique_sherds", "minecraft:angler_pottery_sherd");
        icons.put("sniffer", "minecraft:sniffer_egg");
        icons.put("mount_camel", "minecraft:cactus");
        icons.put("happy_ghast", "minecraft:white_harness");
        icons.put("dried_ghast", "minecraft:dried_ghast");
        icons.put("nether_roof", "minecraft:bedrock");
        icons.put("lost_compass", "minecraft:recovery_compass");
        icons.put("breeze_kill", "minecraft:breeze_rod");
        icons.put("bogged_kill", "minecraft:bow");
        icons.put("creaking_escape", "minecraft:resin_clump");
        icons.put("piglin_brute", "minecraft:golden_axe");
        icons.put("raid_win", "minecraft:white_banner");
        icons.put("ravager", "minecraft:saddle");
        icons.put("evoker_fang", "minecraft:totem_of_undying");
        icons.put("shulker_kill", "minecraft:shulker_shell");
        icons.put("levitation_fall", "minecraft:shulker_shell");
        icons.put("phantom_kill", "minecraft:phantom_membrane");
        icons.put("drowned_trident", "minecraft:trident");
        icons.put("witch_kill", "minecraft:glass_bottle");
        icons.put("slime_kill", "minecraft:slime_ball");
        icons.put("blaze_kill", "minecraft:blaze_rod");
        icons.put("wither_skull_drop", "minecraft:wither_skeleton_skull");
        icons.put("spider_jockey", "minecraft:string");
        icons.put("chicken_jockey", "minecraft:chicken");
        icons.put("one_hp_win", "minecraft:golden_apple");
        icons.put("creeper_bow_kill", "minecraft:arrow");
        icons.put("wolf_armor", "minecraft:wolf_armor");
        icons.put("warden_escape", "minecraft:sculk");
        icons.put("dragon_egg", "minecraft:dragon_egg");
        icons.put("pet_assist_kill", "minecraft:bone");
        icons.put("snow_golem_build", "minecraft:carved_pumpkin");
        icons.put("iron_golem_build", "minecraft:iron_block");
        icons.put("deepslate_diamond_mine", "minecraft:deepslate_diamond_ore");
        icons.put("nether_gold_mine", "minecraft:nether_gold_ore");
        icons.put("quartz_mine", "minecraft:quartz");
        icons.put("amethyst_mine", "minecraft:amethyst_shard");
        icons.put("fortune_jackpot", "minecraft:diamond");
        icons.put("deep_block_break", "minecraft:iron_pickaxe");
        icons.put("netherite_tool", "minecraft:netherite_pickaxe");
        // new ores and foods (#46): our own item models
        icons.put("adamantite_mine", "pyundlekit:adamantite_ore");
        icons.put("meteor_mine", "pyundlekit:meteor_block");
        icons.put("adamantite_ingot", "pyundlekit:adamantite_ingot");
        icons.put("astrite_ingot", "pyundlekit:astrite_ingot");
        icons.put("adamantite_block", "pyundlekit:adamantite_block");
        icons.put("astrite_block", "pyundlekit:astrite_block");
        icons.put("adamantite_tool", "pyundlekit:adamantite_pickaxe");
        icons.put("astrite_smith", "pyundlekit:astrite_sword");
        icons.put("astrite_template_copy", "pyundlekit:astrite_upgrade_smithing_template");
        icons.put("full_adamantite_armor", "pyundlekit:adamantite_chestplate");
        icons.put("full_astrite_armor", "pyundlekit:astrite_chestplate");
        icons.put("adamantite_guard", "pyundlekit:adamantite_helmet");
        icons.put("astrite_reflect_kill", "pyundlekit:astrite_fragment");
        icons.put("astrite_heal", "pyundlekit:astrite_axe");
        icons.put("astrite_fall", "pyundlekit:astrite_boots");
        icons.put("ore_no_drop", "pyundlekit:adamantite_fragment");
        icons.put("lava_sea_death", "minecraft:magma_block");
        icons.put("pot_place", "pyundlekit:cooking_pot");
        icons.put("pot_dish", "pyundlekit:beef_stew");
        icons.put("unique_dish_eat", "pyundlekit:honey_glazed_pork");
        icons.put("full_course", "pyundlekit:omelette");
        icons.put("pot_batch", "pyundlekit:vegetable_stew");
        icons.put("jerky_eat", "pyundlekit:jerky");
        icons.put("iced_water_hot", "pyundlekit:iced_water");
        icons.put("hotpot_on_fire", "pyundlekit:nether_mushroom_hotpot");
        icons.put("fish_soup_underwater", "pyundlekit:fish_soup");
        icons.put("cactus_sick", "pyundlekit:cactus_juice");
        icons.put("pickaxe_break", "minecraft:wooden_pickaxe");
        icons.put("bedrock_touch", "minecraft:bedrock");
        icons.put("gravel_flint", "minecraft:flint");
        icons.put("copper_age", "minecraft:honeycomb");
        icons.put("copper_golem", "minecraft:copper_block");
        icons.put("fish_catch", "minecraft:fishing_rod");
        icons.put("fish_treasure", "minecraft:name_tag");
        icons.put("fish_junk", "minecraft:leather_boots");
        icons.put("brew_count", "minecraft:brewing_stand");
        icons.put("brew_strong", "minecraft:blaze_powder");
        icons.put("cake", "minecraft:cake");
        icons.put("suspicious_stew", "minecraft:suspicious_stew");
        icons.put("honey_bottle", "minecraft:honey_bottle");
        icons.put("bee_sting", "minecraft:bee_nest");
        icons.put("unique_breeds", "minecraft:wheat");
        icons.put("blue_axolotl", "minecraft:axolotl_bucket");
        icons.put("parrot_dance", "minecraft:music_disc_cat");
        icons.put("horse_stats", "minecraft:golden_carrot");
        icons.put("armadillo_scute", "minecraft:armadillo_scute");
        icons.put("pumpkin_harvest", "minecraft:pumpkin");
        icons.put("vegetarian_streak", "minecraft:carrot");
        icons.put("carnivore_streak", "minecraft:cooked_beef");
        icons.put("pufferfish", "minecraft:pufferfish");
        icons.put("sheep_rainbow", "minecraft:white_wool");
        icons.put("crafter_craft", "minecraft:crafter");
        icons.put("piston_place", "minecraft:piston");
        icons.put("beacon", "minecraft:beacon");
        icons.put("beacon_max", "minecraft:netherite_block");
        icons.put("conduit", "minecraft:conduit");
        icons.put("note_block_play", "minecraft:note_block");
        icons.put("unique_discs", "minecraft:music_disc_13");
        icons.put("sign_write", "minecraft:oak_sign");
        icons.put("map_frame", "minecraft:item_frame");
        icons.put("tnt_minecart", "minecraft:tnt_minecart");
        icons.put("glass_place", "minecraft:glass");
        icons.put("give_item", "minecraft:chest");
        icons.put("give_diamond", "minecraft:diamond");
        icons.put("first_meet", "minecraft:player_head");
        icons.put("meet_all", "minecraft:player_head");
        icons.put("same_bed_area", "minecraft:red_bed");
        icons.put("co_boss", "minecraft:end_crystal");
        icons.put("carry_distance", "minecraft:oak_boat");
        icons.put("revive", "minecraft:golden_apple");
        icons.put("barter_piglin", "minecraft:gold_ingot");
        icons.put("wandering_trade", "minecraft:emerald");
        icons.put("librarian", "minecraft:enchanted_book");
        icons.put("hero_village", "minecraft:emerald_block");
        icons.put("spawn_alone_day1", "minecraft:oak_sapling");
        icons.put("find_home", "minecraft:compass");
        icons.put("half_heart_escape", "minecraft:red_dye");
        icons.put("starving_survive", "minecraft:rotten_flesh");
        icons.put("lava_escape", "minecraft:lava_bucket");
        icons.put("water_bucket_clutch", "minecraft:water_bucket");
        icons.put("totem_chain", "minecraft:totem_of_undying");
        icons.put("naked_night", "minecraft:leather_chestplate");
        icons.put("first_death_items", "minecraft:chest");
        icons.put("nether_lost", "minecraft:obsidian");
        icons.put("voice_first", "minecraft:note_block");
        icons.put("voice_near_seconds", "minecraft:bell");
        icons.put("voice_scream_death", "minecraft:goat_horn");
        icons.put("voice_silent", "minecraft:white_wool");
        icons.put("voice_group", "minecraft:lectern");
        icons.put("chicken_kill_by_egg", "minecraft:egg");
        icons.put("drown_in_cauldron", "minecraft:cauldron");
        icons.put("killed_by_bee_swarm", "minecraft:bee_nest");
        icons.put("killed_by_pufferfish", "minecraft:pufferfish");
        icons.put("killed_by_llama", "minecraft:lead");
        icons.put("killed_by_goat", "minecraft:goat_horn");
        icons.put("killed_by_dripstone", "minecraft:pointed_dripstone");
        icons.put("killed_by_sweet_berry", "minecraft:sweet_berries");
        icons.put("killed_by_snowman", "minecraft:snowball");
        icons.put("kill_with_fish", "minecraft:cod");
        icons.put("rename_pig_dinnerbone", "minecraft:name_tag");
        icons.put("jeb_sheep", "minecraft:pink_wool");
        icons.put("sleep_on_flowers", "minecraft:poppy");
        icons.put("anvil_rename_shame", "minecraft:anvil");
        icons.put("boat_land_distance", "minecraft:oak_boat");
        icons.put("eat_cake_alone", "minecraft:cake");
        icons.put("afk_fall_in_hole", "minecraft:clock");
        icons.put("ender_pearl_void", "minecraft:ender_pearl");
        icons.put("killed_by_own_wolf", "minecraft:bone");
        icons.put("trident_lightning", "minecraft:trident");
        icons.put("kill_dragon_with_bed", "minecraft:red_bed");
        icons.put("powder_snow", "minecraft:powder_snow_bucket");
        icons.put("piglin_angry_gold", "minecraft:golden_helmet");
        icons.put("unique_days", "minecraft:clock");
        icons.put("home_base_100d", "minecraft:red_bed");
        return icons;
    }
}

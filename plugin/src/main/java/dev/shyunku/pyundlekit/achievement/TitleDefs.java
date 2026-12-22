package dev.shyunku.pyundlekit.achievement;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Titles (owner 2026-12-22, #37): unlocking the achievement gives its title. The wording never repeats an achievement's
 * name, because a worn title is seen by everyone and achievement names are not public.
 */
public final class TitleDefs {
    /** id: the achievement that gives it. color: 0xRRGGBB, one per title. */
    public record Title(String id, String name, int color) {
    }

    private static final Map<String, Title> TITLES = new LinkedHashMap<>();

    static {
        add("block_break_6", "산을 옮긴 사람", 0xC9A06B);
        add("diamond_7", "반짝이는 손", 0x7FE3E8);
        add("netherite_4", "검은 왕관", 0xB5A0BD);
        add("iron_7", "강철 심장", 0xC9D3DC);
        add("gold_7", "황금빛 인생", 0xFFC94A);
        add("lapis_4", "푸른 현자", 0x7AA2FF);
        add("wood_6", "나무꾼", 0xA9C06A);
        add("farm_5", "드루이드", 0xD8C24E);
        add("cook_3", "명품 요리사", 0xFF9A62);
        add("fish_1000", "세월을 낚는 자", 0x6FC3D9);
        add("trade_count_6", "큰 손", 0x5FD08A);
        add("mob_kill_7", "밤을 걷는 자", 0xA99BFF);
        add("dragon_1", "이야기의 주인공", 0xD79BFF);
        add("dragon_4", "끝을 아는 자", 0xC47BFF);
        add("wither_4", "재앙을 부르는 자", 0x9FB3C8);
        add("warden_kill", "고요를 깬 자", 0x3FB8AF);
        add("bow_2", "천리안", 0x9BE37A);
        add("pvp_5", "붉은 이름", 0xE57A95);
        add("zero_damage_boss", "닿지 않는 자", 0xCFE6FF);
        add("travel_4", "길 위의 사람", 0xE0B07A);
        add("biome_collector_2", "탐험 가이드", 0x8FD6A0);
        add("elytra_10k", "구름 위 산책", 0xA9C8FF);
        add("days_365", "한결같은 사람", 0xFFB3A0);
        add("playtime_500h", "이 세계의 주민", 0x7ED987);
        add("home_base_100d", "우리 집이 최고", 0xF0A97C);
        add("meet_all", "모두의 지인", 0xFF9FD0);
        add("rep_high_30", "좋은 이웃", 0xFFC2DD);
        add("noob_death", "시작은 미약하나", 0xC2B8A3);
        add("death_7", "저승 단골", 0x9A9FB0);
        add("death_lightning", "하늘의 선택", 0xE6D7FF);
    }

    private TitleDefs() {
    }

    private static void add(String id, String name, int color) {
        TITLES.put(id, new Title(id, name, color));
    }

    /** The title this achievement gives, or null. */
    public static Title of(String achievementId) {
        return achievementId == null ? null : TITLES.get(achievementId);
    }

    public static Collection<Title> all() {
        return java.util.Collections.unmodifiableCollection(TITLES.values());
    }
}

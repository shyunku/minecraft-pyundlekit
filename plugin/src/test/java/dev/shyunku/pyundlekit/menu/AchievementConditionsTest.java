package dev.shyunku.pyundlekit.menu;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.shyunku.pyundlekit.achievement.AchievementDefs;
import org.junit.jupiter.api.Test;

/** Every achievement tells how it is earned in words, never an id or a title color (#105). */
class AchievementConditionsTest {
    @Test
    void everyConditionIsReadableText() {
        for (String id : AchievementDefs.DEFS.keySet()) {
            String condition = AchievementConditions.of(id);
            assertTrue(condition.matches(".*[가-힣]{2,}.*"), id + ": " + condition);
            assertFalse(condition.matches(".*(#[0-9A-Fa-f]{6}|[a-z]+_[a-z]+).*"), id + ": " + condition);
            assertFalse(condition.startsWith("(숨김)"), id + ": " + condition);
        }
    }
}

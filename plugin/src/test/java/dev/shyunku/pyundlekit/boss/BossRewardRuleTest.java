package dev.shyunku.pyundlekit.boss;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class BossRewardRuleTest {
    @Test
    void givingUpForfeitsTheReward() {
        BossFight.Part part = new BossFight.Part(UUID.randomUUID(), "a");
        assertFalse(part.rewarded());
        part.contributor = true;
        assertTrue(part.rewarded());
        part.gaveUp = true;
        assertFalse(part.rewarded());
    }
}

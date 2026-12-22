package dev.shyunku.pyundlekit.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BossFootstepsTest {
    @Test
    void twoStepsPerCycleAtOneAndThreeQuarters() {
        List<Integer> at = new ArrayList<>();
        for (int t = 1; t <= 80; t++) {
            if (SimpleBrain.stepsBy(t, 40) > SimpleBrain.stepsBy(t - 1, 40)) {
                at.add(t);
            }
        }
        assertEquals(List.of(10, 30, 50, 70), at);
        assertEquals(0, SimpleBrain.stepsBy(0, 40));
    }
}

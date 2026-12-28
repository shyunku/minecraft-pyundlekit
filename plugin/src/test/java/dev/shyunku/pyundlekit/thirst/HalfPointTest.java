package dev.shyunku.pyundlekit.thirst;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HalfPointTest {
    @Test
    void twoHalvesCostOnePoint() {
        double per = 8.1D;
        double exhaustion = 0;
        int lost = 0;
        for (int i = 1; i <= 40; i++) {
            exhaustion += 0.5D * per;
            int points = ThirstService.points(exhaustion, per);
            exhaustion -= points * per;
            lost += points;
            assertEquals(i / 2, lost);
        }
    }

    @Test
    void aWholePointLeavesTheRest() {
        assertEquals(1, ThirstService.points(8.1D + 3, 8.1D));
        assertEquals(0, ThirstService.points(8.0D, 8.1D));
    }
}

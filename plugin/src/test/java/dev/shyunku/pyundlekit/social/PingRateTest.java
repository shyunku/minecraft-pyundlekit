package dev.shyunku.pyundlekit.social;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class PingRateTest {
    @Test
    void halfSecondGapAndTenPerTenSeconds() {
        SocialService service = new SocialService(null, null, null);
        UUID player = UUID.randomUUID();
        assertTrue(service.allowPing(player, 0));
        assertFalse(service.allowPing(player, 499));
        long now = 500;
        for (int i = 1; i < 10; i++, now += 500) {
            assertTrue(service.allowPing(player, now), "ping " + i);
        }
        // ten pings between 0 and 4500: the eleventh waits until the first leaves the window
        assertFalse(service.allowPing(player, 5000));
        assertFalse(service.allowPing(player, 9999));
        assertTrue(service.allowPing(player, 10_000));
        // another player is not limited by the first
        assertTrue(service.allowPing(UUID.randomUUID(), 10_001));
    }
}

package dev.shyunku.pyundlekit.social;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class PingRateTest {
    @Test
    void doubleClickGuardAndEightPerWindow() {
        SocialService service = new SocialService(null, null, null);
        UUID player = UUID.randomUUID();
        assertTrue(service.allowPing(player, 0));
        // a double click is dropped, a quick second ping is not
        assertFalse(service.allowPing(player, 50));
        long now = 100;
        for (int i = 1; i < SocialService.PING_WINDOW_MAX; i++, now += 100) {
            assertTrue(service.allowPing(player, now), "ping " + i);
        }
        // eight pings between 0 and 700: the ninth waits until the first leaves the window
        assertFalse(service.allowPing(player, 1000));
        assertFalse(service.allowPing(player, SocialService.PING_WINDOW_MILLIS - 1));
        assertTrue(service.allowPing(player, SocialService.PING_WINDOW_MILLIS));
        // another player is not limited by the first
        assertTrue(service.allowPing(UUID.randomUUID(), SocialService.PING_WINDOW_MILLIS + 1));
    }
}

package dev.shyunku.pyundlekit.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ModVersionTest {
    @Test
    void tenComesAfterNine() {
        assertTrue(MenuChannel.compareVersions("0.9.0", "0.10.0") < 0);
        assertTrue(MenuChannel.compareVersions("0.10.0", "0.9.0") > 0);
        assertEquals(0, MenuChannel.compareVersions("0.10.0", "0.10.0"));
        assertTrue(MenuChannel.compareVersions("0.4.2", "0.10.0") < 0);
    }

    @Test
    void shortVersionKeepsBothDigits() {
        assertEquals("0.10", MenuChannel.shortVersion("0.10.0"));
        assertEquals("0.9", MenuChannel.shortVersion("0.9.0"));
    }
}

package dev.shyunku.pyundlekit.social;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CoordinateNameTest {
    @Test
    void noSpaceIsLeftWhereALongNameIsCut() {
        assertEquals("a".repeat(23), SocialService.cleanName("a".repeat(23) + " bcd"));
        assertEquals("a".repeat(24), SocialService.cleanName("a".repeat(30)));
        assertEquals("우리 집", SocialService.cleanName("  우리 집 "));
    }
}

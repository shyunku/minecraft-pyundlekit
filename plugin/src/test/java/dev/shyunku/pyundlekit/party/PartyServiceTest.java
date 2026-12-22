package dev.shyunku.pyundlekit.party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PartyServiceTest {
    @Test
    void breaksUpAfterFiveQuietMinutes() {
        assertFalse(PartyService.idle(1000, 1000 + 299_999, 5));
        assertTrue(PartyService.idle(1000, 1000 + 300_000, 5));
        assertFalse(PartyService.idle(0, Long.MAX_VALUE, 0));
    }

    @Test
    void everybodySeesThemselvesFirst() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        assertEquals(List.of(c, a, b), PartyService.seenBy(List.of(a, b, c), c));
        assertEquals(List.of(a, b, c), PartyService.seenBy(List.of(a, b, c), a));
        assertEquals(List.of(a, b), PartyService.seenBy(List.of(a, b), c));
    }
}

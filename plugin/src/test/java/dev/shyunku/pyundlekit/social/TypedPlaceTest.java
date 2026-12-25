package dev.shyunku.pyundlekit.social;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

class TypedPlaceTest {
    private static int[] place(String x, String y, String z) {
        JsonObject payload = new JsonObject();
        payload.addProperty("x", x);
        payload.addProperty("y", y);
        payload.addProperty("z", z);
        return SocialService.typedPlace(payload);
    }

    @Test
    void wholeNumbersInsideTheWorld() {
        assertArrayEquals(new int[] {-120, 64, 3000}, place("-120", " 64 ", "3000"));
        assertArrayEquals(new int[] {0, -64, 0}, place("0", "-64", "0"));
        assertArrayEquals(new int[] {29_999_983, 319, -29_999_983}, place("29999983", "319", "-29999983"));
    }

    @Test
    void anythingElseIsRefused() {
        assertNull(place("", "64", "0"));
        assertNull(place("12a", "64", "0"));
        assertNull(place("1.5", "64", "0"));
        assertNull(place("0", "-65", "0"));
        assertNull(place("0", "320", "0"));
        assertNull(place("29999984", "64", "0"));
        assertNull(place("0", "64", "-2147483648"));
        assertNull(place("99999999999", "64", "0"));
        assertNull(SocialService.typedPlace(new JsonObject()));
    }
}

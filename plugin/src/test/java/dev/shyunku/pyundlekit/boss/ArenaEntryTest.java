package dev.shyunku.pyundlekit.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class ArenaEntryTest {
    /** A player who only has an id. */
    private static Player player(UUID id) {
        return (Player) Proxy.newProxyInstance(ArenaEntryTest.class.getClassLoader(), new Class<?>[] {Player.class},
            (self, method, args) -> switch (method.getName()) {
                case "getUniqueId" -> id;
                case "equals" -> self == args[0];
                case "hashCode" -> id.hashCode();
                default -> id.toString();
            });
    }

    @Test
    void onlyThoseWhoWereAskedGoIn() {
        Player leader = player(UUID.randomUUID());
        Player ready = player(UUID.randomUUID());
        Player late = player(UUID.randomUUID());
        List<UUID> asked = List.of(leader.getUniqueId(), ready.getUniqueId());
        assertEquals(List.of(leader, ready), ArenaEntry.asked(List.of(leader, ready, late), asked));
        // someone who was asked and has left the party since stays out
        assertEquals(List.of(leader), ArenaEntry.asked(List.of(leader, late), asked));
    }
}

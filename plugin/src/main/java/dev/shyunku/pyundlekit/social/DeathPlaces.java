package dev.shyunku.pyundlekit.social;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.boss.ArenaWorld;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Where a player died, for as long as anything they dropped there still lies around (#93). The dropped item entities
 * carry the number of the place, so they are found again after their chunk was unloaded or the server restarted. An item
 * only ages while its chunk runs, so a place far from everybody keeps its time.
 */
public final class DeathPlaces implements Listener {
    /** Places kept for one player; the oldest gives way. */
    static final int MAX_PLACES = 5;
    /** The place moves along when nothing is left this close to it (water carried the items off). */
    private static final double STAY = 6;
    private static final int SAVE_EVERY = 60;
    private static final NamespacedKey TAG = new NamespacedKey(OreItems.NS, "death_place");

    /** One dropped stack. The entity is null while its chunk is not loaded. */
    static final class Stack {
        int amount;
        int left;
        int cx;
        int cz;
        Item entity;
    }

    /** A place of death. left: ticks until the first of its items is gone. */
    public static final class Place {
        private final long id;
        private final String player;
        private final String world;
        private final long at;
        private double x;
        private double y;
        private double z;
        private boolean shown;
        private final Map<UUID, Stack> stacks = new LinkedHashMap<>();

        private Place(long id, String player, String world, double x, double y, double z, boolean shown, long at) {
            this.id = id;
            this.player = player;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.shown = shown;
            this.at = at;
        }

        public long id() {
            return id;
        }

        public String player() {
            return player;
        }

        public double x() {
            return x;
        }

        public double y() {
            return y;
        }

        public double z() {
            return z;
        }

        public boolean shown() {
            return shown;
        }

        public int items() {
            return stacks.values().stream().mapToInt(s -> s.amount).sum();
        }

        public int left() {
            return stacks.values().stream().mapToInt(s -> s.left).min().orElse(0);
        }

        public World world() {
            return Bukkit.getWorlds().stream().filter(w -> w.getKey().toString().equals(world)).findFirst().orElse(null);
        }
    }

    private final PyundleKitPlugin plugin;
    private final SocialRepository repository;
    private final Map<Long, Place> places = new LinkedHashMap<>();
    private final Set<Long> unsaved = new HashSet<>();
    /** World name -> ticks an item lies around (spigot.yml). */
    private final Map<String, Integer> life = new HashMap<>();
    /** The death whose drops are coming out right now. */
    private Place dropping;
    private final List<ItemStack> expected = new ArrayList<>();
    private int rounds;

    DeathPlaces(PyundleKitPlugin plugin, SocialRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
    }

    void start() throws SQLException {
        for (SocialRepository.DeathPlace row : repository.deathPlaces()) {
            Place place = new Place(row.id(), row.player(), row.world(), row.x(), row.y(), row.z(), row.shown(), row.at());
            read(place, row.stacks());
            places.put(place.id, place);
        }
        // chunks that were loaded before the plugin
        for (World world : Bukkit.getWorlds()) {
            Set<Long> loaded = new HashSet<>();
            for (Item item : world.getEntitiesByClass(Item.class)) {
                attach(item);
            }
            for (org.bukkit.Chunk chunk : world.getLoadedChunks()) {
                if (chunk.isEntitiesLoaded()) {
                    loaded.add(chunk.getChunkKey());
                }
            }
            dropMissing(world, loaded);
        }
    }

    void stop() {
        for (Place place : places.values()) {
            refresh(place);
            save(place);
        }
    }

    // ---------------------------------------------------------------- reading

    /** A player's places, the latest first. */
    public List<Place> of(String player) {
        List<Place> mine = new ArrayList<>();
        for (Place place : places.values()) {
            if (place.player.equals(player) && !place.stacks.isEmpty()) {
                mine.add(place);
            }
        }
        mine.sort(Comparator.comparingLong((Place p) -> p.id).reversed());
        return mine;
    }

    public Place find(String player, long id) {
        Place place = places.get(id);
        return place == null || !place.player.equals(player) || place.stacks.isEmpty() ? null : place;
    }

    void show(String player, long id, boolean shown) {
        Place place = find(player, id);
        if (place != null) {
            place.shown = shown;
            save(place);
        }
    }

    // ---------------------------------------------------------------- the drops

    /** The last word on a death: keepInventory, the arena and the plugins that take drops away have had their say. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        dropping = null;
        expected.clear();
        Player player = event.getPlayer();
        if (event.getKeepInventory() || event.getDrops().isEmpty() || ArenaWorld.is(player.getWorld())) {
            return;
        }
        Location at = player.getLocation();
        String key = SocialService.key(player);
        try {
            long now = System.currentTimeMillis();
            long id = repository.addDeathPlace(key, at.getWorld().getKey().toString(), at.getX(), at.getY(), at.getZ(), now, "[]");
            dropping = new Place(id, key, at.getWorld().getKey().toString(), at.getX(), at.getY(), at.getZ(), true, now);
        } catch (SQLException exception) {
            plugin.getLogger().warning("death place: " + exception.getMessage());
            return;
        }
        for (ItemStack stack : event.getDrops()) {
            expected.add(stack.clone());
        }
        Place mine = dropping;
        places.put(mine.id, mine);
        // the drops come out right after this event; whatever spawns later is not of this death
        Bukkit.getScheduler().runTask(plugin, () -> settled(mine));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(ItemSpawnEvent event) {
        if (dropping == null || !event.getLocation().getWorld().getKey().toString().equals(dropping.world)) {
            return;
        }
        Item item = event.getEntity();
        ItemStack stack = item.getItemStack();
        for (int i = 0; i < expected.size(); i++) {
            if (expected.get(i).getAmount() == stack.getAmount() && expected.get(i).isSimilar(stack)) {
                expected.remove(i);
                item.getPersistentDataContainer().set(TAG, PersistentDataType.LONG, dropping.id);
                put(dropping, item);
                return;
            }
        }
    }

    private void settled(Place place) {
        if (dropping == place) {
            dropping = null;
            expected.clear();
        }
        if (place.stacks.isEmpty()) {
            end(place);
            return;
        }
        save(place);
        List<Place> mine = of(place.player);
        while (mine.size() > MAX_PLACES) {
            end(mine.remove(mine.size() - 1));
        }
        changed(place);
    }

    private void put(Place place, Item item) {
        Stack stack = place.stacks.computeIfAbsent(item.getUniqueId(), id -> new Stack());
        stack.entity = item;
        measure(stack);
        unsaved.add(place.id);
    }

    private void measure(Stack stack) {
        Item item = stack.entity;
        Location at = item.getLocation();
        stack.amount = item.getItemStack().getAmount();
        stack.left = item.isUnlimitedLifetime() ? life(item.getWorld()) : Math.max(0, life(item.getWorld()) - age(item));
        stack.cx = at.getBlockX() >> 4;
        stack.cz = at.getBlockZ() >> 4;
    }

    private java.lang.reflect.Method ageOf;

    /**
     * The age an item goes by when it disappears. A stack that a fresher one joined counts from that one again, which
     * getTicksLived does not tell.
     */
    private int age(Item item) {
        try {
            Object handle = item.getClass().getMethod("getHandle").invoke(item);
            if (ageOf == null) {
                ageOf = handle.getClass().getMethod("getAge");
            }
            return (int) ageOf.invoke(handle);
        } catch (ReflectiveOperationException exception) {
            return item.getTicksLived();
        }
    }

    private int life(World world) {
        return life.computeIfAbsent(world.getName(), name -> {
            YamlConfiguration config = Bukkit.spigot().getSpigotConfig();
            return config.getInt("world-settings." + name + ".item-despawn-rate", config.getInt("world-settings.default.item-despawn-rate", 6000));
        });
    }

    private Place placeOf(Item item) {
        Long id = item.getPersistentDataContainer().get(TAG, PersistentDataType.LONG);
        return id == null ? null : places.get(id);
    }

    /** One of ours lands in another stack: that stack is the player's now too, unless it belongs to another death. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMerge(ItemMergeEvent event) {
        Place place = placeOf(event.getEntity());
        if (place != null && placeOf(event.getTarget()) == null) {
            event.getTarget().getPersistentDataContainer().set(TAG, PersistentDataType.LONG, place.id);
            put(place, event.getTarget());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRemove(EntityRemoveEvent event) {
        if (!(event.getEntity() instanceof Item item)) {
            return;
        }
        Place place = placeOf(item);
        if (place == null) {
            return;
        }
        if (event.getCause() == EntityRemoveEvent.Cause.UNLOAD) {
            Stack stack = place.stacks.get(item.getUniqueId());
            // none if it was already let go when its chunk fell asleep
            if (stack != null && stack.entity != null) {
                measure(stack);
                stack.entity = null;
                unsaved.add(place.id);
            }
            return;
        }
        gone(place, item.getUniqueId());
    }

    private void gone(Place place, UUID item) {
        if (place.stacks.remove(item) == null) {
            return;
        }
        unsaved.add(place.id);
        if (place.stacks.isEmpty() && place != dropping) {
            end(place);
            changed(place);
        }
    }

    // ---------------------------------------------------------------- chunks

    @EventHandler
    public void onAdd(EntityAddToWorldEvent event) {
        if (event.getEntity() instanceof Item item) {
            attach(item);
        }
    }

    private void attach(Item item) {
        Place place = placeOf(item);
        if (place != null && place.world.equals(item.getWorld().getKey().toString())) {
            put(place, item);
        }
    }

    /** A chunk is back: stacks last seen in it that did not come along are gone. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        if (places.isEmpty()) {
            return;
        }
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Item item) {
                attach(item);
            }
        }
        dropMissing(event.getWorld(), Set.of(event.getChunk().getChunkKey()));
    }

    private void dropMissing(World world, Set<Long> chunks) {
        String key = world.getKey().toString();
        for (Place place : List.copyOf(places.values())) {
            if (!place.world.equals(key) || place == dropping) {
                continue;
            }
            List<UUID> missing = new ArrayList<>();
            place.stacks.forEach((id, stack) -> {
                if (stack.entity == null && chunks.contains(org.bukkit.Chunk.getChunkKey(stack.cx, stack.cz))) {
                    missing.add(id);
                }
            });
            missing.forEach(id -> gone(place, id));
        }
    }

    // ---------------------------------------------------------------- keeping

    /** Twice a second: counts and times of what is loaded; the times are written down now and then. */
    void tick() {
        boolean all = ++rounds % SAVE_EVERY == 0;
        for (Place place : List.copyOf(places.values())) {
            if (place == dropping) {
                continue;
            }
            boolean live = refresh(place);
            if (places.containsKey(place.id) && (unsaved.contains(place.id) || all && live)) {
                save(place);
            }
        }
    }

    /** True if any of its items is loaded. */
    private boolean refresh(Place place) {
        List<Item> here = new ArrayList<>();
        for (Map.Entry<UUID, Stack> entry : List.copyOf(place.stacks.entrySet())) {
            Stack stack = entry.getValue();
            if (stack.entity == null) {
                continue;
            }
            if (stack.entity.isDead()) {
                gone(place, entry.getKey());
                continue;
            }
            if (!stack.entity.isValid()) {
                // its chunk is falling asleep: out of the world, but not gone
                measure(stack);
                stack.entity = null;
                unsaved.add(place.id);
                continue;
            }
            int before = stack.amount;
            measure(stack);
            if (stack.amount != before) {
                unsaved.add(place.id);
            }
            here.add(stack.entity);
        }
        // follow the items only when every one of them has left; an unloaded one may still lie here
        if (!here.isEmpty() && here.size() == place.stacks.size()) {
            Item nearest = here.stream().min(Comparator.comparingDouble(item -> distance(place, item))).orElseThrow();
            if (distance(place, nearest) > STAY * STAY) {
                Location at = nearest.getLocation();
                place.x = at.getX();
                place.y = at.getY();
                place.z = at.getZ();
                unsaved.add(place.id);
            }
        }
        return !here.isEmpty();
    }

    private static double distance(Place place, Item item) {
        Location at = item.getLocation();
        return Math.pow(at.getX() - place.x, 2) + Math.pow(at.getY() - place.y, 2) + Math.pow(at.getZ() - place.z, 2);
    }

    private void end(Place place) {
        places.remove(place.id);
        unsaved.remove(place.id);
        try {
            repository.deleteDeathPlace(place.id);
        } catch (SQLException exception) {
            plugin.getLogger().warning("death place: " + exception.getMessage());
        }
    }

    private void save(Place place) {
        unsaved.remove(place.id);
        try {
            repository.updateDeathPlace(place.id, place.x, place.y, place.z, place.shown, write(place.stacks));
        } catch (SQLException exception) {
            plugin.getLogger().warning("death place: " + exception.getMessage());
        }
    }

    private void changed(Place place) {
        if (plugin.getMenuChannel() != null) {
            plugin.getMenuChannel().menuChanged(Bukkit.getPlayer(UUID.fromString(place.player)));
        }
    }

    static String write(Map<UUID, Stack> stacks) {
        JsonArray list = new JsonArray();
        stacks.forEach((id, stack) -> {
            JsonObject item = new JsonObject();
            item.addProperty("u", id.toString());
            item.addProperty("n", stack.amount);
            item.addProperty("left", stack.left);
            item.addProperty("cx", stack.cx);
            item.addProperty("cz", stack.cz);
            list.add(item);
        });
        return list.toString();
    }

    private static void read(Place place, String json) {
        for (JsonElement element : JsonParser.parseString(json).getAsJsonArray()) {
            JsonObject item = element.getAsJsonObject();
            Stack stack = new Stack();
            stack.amount = item.get("n").getAsInt();
            stack.left = item.get("left").getAsInt();
            stack.cx = item.get("cx").getAsInt();
            stack.cz = item.get("cz").getAsInt();
            place.stacks.put(UUID.fromString(item.get("u").getAsString()), stack);
        }
    }

    /** For tests. */
    public Collection<Place> all() {
        return List.copyOf(places.values());
    }
}

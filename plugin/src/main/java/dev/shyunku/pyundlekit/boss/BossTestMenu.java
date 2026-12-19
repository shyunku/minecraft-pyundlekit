package dev.shyunku.pyundlekit.boss;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.animation.AnimationIterator;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.tracker.EntityTracker;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/**
 * Boss model motion test menu for local test servers (config dev.bossTest). Spawns one test boss (a husk wearing a
 * BetterModel model, all AI goals removed) and a target dummy in front of the player, and plays the boss's
 * animations from a chest menu with impact sounds and hit effects on the dummy.
 */
public final class BossTestMenu implements Listener {
    private static final String TAG = "pyundle_bosstest";
    private static final double BOSS_DISTANCE = 9.0;
    private static final double DEFAULT_DUMMY_REACH = 3.0;

    /** core_open (held on its last frame) -> core_hold looped for CORE_HOLD_SECONDS -> core_close. */
    private static final String CORE_FULL = "core_full";
    private static final double CORE_HOLD_SECONDS = 4.0;
    /** Seconds into core_close when the plate meets the chest (the bang); before it the plate creaks up. */
    private static final double CORE_SHUT_AT = 1.35;
    private static final long HURT_SOUND_GAP_MS = 250;
    /** The walk button puts the dummy this far away so the boss walks long enough to measure its steady speed. */
    private static final double WALK_DUMMY = 7.0;

    /** One timed event inside an animation, in animation seconds. */
    private record Cue(double time, String sound, boolean hit) {
    }

    /** reach: where the dummy is put (blocks from the boss), 0 = leave it where it is. */
    private record Motion(String id, String label, Material icon, double reach, List<Cue> cues) {
    }

    /** footSpeed: ground speed of the walk animation without foot sliding, blocks/s. */
    private record Boss(String model, String label, Material icon, String soundPrefix, double footSpeed, double walkLength,
                        double hitboxWidth, double hitboxHeight, List<Motion> motions) {
    }

    private static final List<Boss> BOSSES = List.of(
        new Boss("gravekeeper", "무덤지기", Material.IRON_SHOVEL, "gk", 0.39, 2.13, 1.4, 3.625, List.of(
            new Motion("idle", "대기", Material.LANTERN, 0, List.of(new Cue(0.3, "idle", false))),
            new Motion("walk", "걷기", Material.LEATHER_BOOTS, WALK_DUMMY, List.of()),
            new Motion("shovel_slam", "삽 내려찍기", Material.IRON_SHOVEL, 2.5, List.of(new Cue(1.1, "shovel_slam", true))),
            new Motion("lantern_raise", "등불 들기", Material.SOUL_LANTERN, 0, List.of(new Cue(0.6, "lantern", false)))
        )),
        new Boss("ember_lord", "잿불 군주", Material.MAGMA_BLOCK, "el", 0.26, 2.67, 3.8, 4.81, List.of(
            new Motion("idle", "대기", Material.CAMPFIRE, 0, List.of(new Cue(0.3, "idle", false))),
            new Motion("walk", "걷기", Material.LEATHER_BOOTS, WALK_DUMMY, List.of()),
            new Motion("fist_slam", "주먹 내려찍기", Material.ANVIL, 3.4, List.of(new Cue(1.32, "fist_slam", true))),
            new Motion("magma_throw", "마그마 던지기", Material.MAGMA_CREAM, 7.0,
                List.of(new Cue(0.82, "magma_throw", false), new Cue(1.3, null, true))),
            new Motion(CORE_FULL, "코어 열기(전체)", Material.BLAZE_POWDER, 0, List.of(new Cue(0.0, "core_open", false)))
        )),
        new Boss("void_hunter", "공허의 사냥꾼", Material.ENDER_EYE, "vh", 3.54, 1.33, 1.5, 4.0, List.of(
            new Motion("idle", "대기", Material.ENDER_PEARL, 0, List.of(new Cue(0.3, "idle", false))),
            new Motion("walk", "걷기", Material.LEATHER_BOOTS, WALK_DUMMY, List.of()),
            new Motion("scythe_dash", "낫 돌진", Material.NETHERITE_HOE, 2.2,
                List.of(new Cue(0.0, "dash", false), new Cue(1.0, "scythe", true))),
            new Motion("cast", "주문 시전", Material.ENCHANTED_BOOK, 6.0,
                List.of(new Cue(0.0, "cast", false), new Cue(0.7, null, true)))
        ))
    );

    private static final int SLOT_LOOP = 5;
    private static final int SLOT_SLOW = 6;
    private static final int SLOT_RESPAWN_BOSS = 7;
    private static final int SLOT_RESPAWN_DUMMY = 8;
    private static final int SLOT_STOP = 4;
    private static final int FIRST_MOTION_SLOT = 18;

    private final JavaPlugin plugin;
    private final Map<String, String> lastSound = new HashMap<>();
    /** Measured walk: movement-speed attribute to use per model (starts from a guess, corrected after each walk). */
    private final Map<String, Double> walkAttribute = new HashMap<>();
    private Boss boss = BOSSES.get(0);
    private Husk bossEntity;
    private EntityTracker tracker;
    private Zombie dummy;
    private Location dummyHome;
    private Vector facing = new Vector(0, 0, 1);
    private boolean loop;
    private boolean slow;
    private BukkitTask running;
    private String runningMotion;
    private long lastHurtSound;

    private BossTestMenu(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /** Registers /보스테스트 and returns the shutdown hook. */
    public static Runnable enable(JavaPlugin plugin) {
        BossTestMenu menu = new BossTestMenu(plugin);
        plugin.getServer().getPluginManager().registerEvents(menu, plugin);
        Command command = new Command("보스테스트", "보스 모델 모션 테스트 메뉴 (로컬 테스트 서버 전용)", "/보스테스트", List.of("bosstest")) {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("플레이어만 쓸 수 있습니다.");
                    return true;
                }
                if (!player.isOp()) {
                    player.sendMessage(Component.text("op만 쓸 수 있습니다.", NamedTextColor.RED));
                    return true;
                }
                menu.open(player);
                return true;
            }
        };
        plugin.getServer().getCommandMap().register("pyundlekit", command);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.updateCommands();
        }
        plugin.getLogger().info("/보스테스트 registered (dev.bossTest).");
        return () -> {
            menu.stopMotion();
            menu.removeAll();
            HandlerList.unregisterAll(menu);
        };
    }

    private final class Holder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private void open(Player player) {
        Holder holder = new Holder();
        Inventory inventory = Bukkit.createInventory(holder, 54, Component.text("보스 모션 테스트"));
        holder.inventory = inventory;
        fill(inventory);
        player.openInventory(inventory);
    }

    private void fill(Inventory inventory) {
        inventory.clear();
        for (int i = 0; i < BOSSES.size(); i++) {
            Boss b = BOSSES.get(i);
            boolean selected = b == boss && bossEntity != null && bossEntity.isValid();
            inventory.setItem(i, item(b.icon(), (selected ? "▶ " : "") + b.label(), selected ? NamedTextColor.GOLD : NamedTextColor.YELLOW,
                List.of("모델: " + b.model(), "히트박스: " + b.hitboxWidth() + " × " + b.hitboxHeight() + " 블록",
                    "누르면 앞에 소환 (이전 테스트 보스는 지움)")));
        }
        inventory.setItem(SLOT_STOP, item(Material.BARRIER, "멈춤", NamedTextColor.RED, List.of("재생 중인 모션을 멈춤")));
        inventory.setItem(SLOT_LOOP, item(loop ? Material.LIME_DYE : Material.GRAY_DYE, "반복: " + (loop ? "켜짐" : "꺼짐"),
            NamedTextColor.WHITE, List.of("켜면 모션을 계속 반복함")));
        inventory.setItem(SLOT_SLOW, item(Material.CLOCK, "속도: " + (slow ? "0.5배" : "1배"), NamedTextColor.WHITE,
            List.of("0.5배로 느리게 보기 (소리·피격 시점도 같이 늦춤)")));
        inventory.setItem(SLOT_RESPAWN_BOSS, item(Material.SPAWNER, "보스 다시 소환", NamedTextColor.WHITE,
            List.of("지금 고른 보스를 내 앞에 다시 세움")));
        inventory.setItem(SLOT_RESPAWN_DUMMY, item(Material.HAY_BLOCK, "허수아비 다시 세우기", NamedTextColor.WHITE,
            List.of("보스 앞 " + DEFAULT_DUMMY_REACH + "칸에 허수아비를 다시 세움")));
        for (int i = 0; i < boss.motions().size(); i++) {
            Motion m = boss.motions().get(i);
            List<String> lore = new ArrayList<>();
            lore.add("애니메이션: " + m.id());
            if (m.id().equals("walk")) {
                lore.add(String.format(Locale.ROOT, "허수아비 쪽으로 몇 걸음 걸음 (발 기준 %.2f 블록/초)", boss.footSpeed()));
                lore.add("걸은 뒤 실제 속도와 맞는 이동 속도 값을 채팅에 알려 줌");
            }
            for (Cue cue : m.cues()) {
                if (cue.hit()) {
                    lore.add(String.format(Locale.ROOT, "맞는 순간 %.2f초", cue.time()));
                }
                if (cue.sound() != null) {
                    lore.add(String.format(Locale.ROOT, "소리 boss.%s_%s (%.2f초)", boss.soundPrefix(), cue.sound(), cue.time()));
                }
            }
            if (m.id().equals(CORE_FULL)) {
                lore.add("core_open → core_hold " + (int) CORE_HOLD_SECONDS + "초 (코어에서 불꽃) → core_close");
                lore.add("닫힘: 끼익(임시 숫돌·철 다락문) → 쾅 " + CORE_SHUT_AT + "초 (임시 철문 + 철골렘)");
            }
            if (m.reach() > 0) {
                lore.add(String.format(Locale.ROOT, "허수아비를 %.1f칸 앞에 세움", m.reach()));
            }
            boolean playing = m.id().equals(runningMotion);
            inventory.setItem(FIRST_MOTION_SLOT + i, item(m.icon(), (playing ? "▶ " : "") + m.label(),
                playing ? NamedTextColor.GOLD : NamedTextColor.AQUA, lore));
        }
    }

    private static ItemStack item(Material material, String name, NamedTextColor color, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
        List<Component> lines = new ArrayList<>();
        for (String line : lore) {
            lines.add(Component.text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(lines);
        stack.setItemMeta(meta);
        return stack;
    }

    /** The test boss does not lose health; a hit plays its hurt sound (at most every 0.25 s) and the model's red tint. */
    @EventHandler(ignoreCancelled = true)
    public void onBossDamaged(org.bukkit.event.entity.EntityDamageEvent event) {
        if (bossEntity == null || event.getEntity() != bossEntity) {
            return;
        }
        event.setDamage(0);
        long now = System.currentTimeMillis();
        if (now - lastHurtSound >= HURT_SOUND_GAP_MS) {
            lastHurtSound = now;
            playBossSound(boss.soundPrefix() + "_hurt", bossEntity.getLocation());
        }
        if (tracker != null) {
            tracker.damageTint();
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (bossEntity != null && bossEntity.isValid()) {
                AttributeInstance health = bossEntity.getAttribute(Attribute.MAX_HEALTH);
                bossEntity.setHealth(health != null ? health.getValue() : bossEntity.getHealth());
            }
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != event.getInventory()) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot < BOSSES.size()) {
            boss = BOSSES.get(slot);
            spawn(player);
        } else if (slot == SLOT_STOP) {
            stopMotion();
        } else if (slot == SLOT_LOOP) {
            loop = !loop;
        } else if (slot == SLOT_SLOW) {
            slow = !slow;
        } else if (slot == SLOT_RESPAWN_BOSS) {
            spawn(player);
        } else if (slot == SLOT_RESPAWN_DUMMY) {
            if (bossEntity == null || !bossEntity.isValid()) {
                player.sendMessage(Component.text("먼저 보스를 고르세요.", NamedTextColor.RED));
            } else {
                placeDummy(DEFAULT_DUMMY_REACH);
            }
        } else if (slot >= FIRST_MOTION_SLOT && slot < FIRST_MOTION_SLOT + boss.motions().size()) {
            if (bossEntity == null || !bossEntity.isValid() || tracker == null) {
                spawn(player);
            }
            if (tracker != null) {
                play(player, boss.motions().get(slot - FIRST_MOTION_SLOT));
            }
        }
        fill(event.getInventory());
    }

    // ---- entities ----

    private void spawn(Player player) {
        stopMotion();
        removeAll();
        Vector dir = player.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() < 1e-6) {
            dir = new Vector(0, 0, 1);
        }
        facing = dir.normalize().multiply(-1);   // the boss looks back at the player
        Location at = player.getLocation().clone().add(dir.clone().multiply(BOSS_DISTANCE));
        at.setY(player.getLocation().getY());
        at.setDirection(facing);
        at.setPitch(0);
        bossEntity = at.getWorld().spawn(at, Husk.class, h -> {
            h.addScoreboardTag(TAG);
            h.setSilent(true);
            h.setPersistent(false);
            h.setRemoveWhenFarAway(false);
            h.setShouldBurnInDay(false);
            h.setAdult();
            h.setCanPickupItems(false);
            h.getEquipment().clear();
            AttributeInstance health = h.getAttribute(Attribute.MAX_HEALTH);
            if (health != null) {
                health.setBaseValue(1000);
                h.setHealth(1000);
            }
        });
        Bukkit.getMobGoals().removeAllGoals(bossEntity);
        bossEntity.setRotation(at.getYaw(), 0);
        bossEntity.setBodyYaw(at.getYaw());
        Optional<EntityTracker> created = BetterModel.model(boss.model())
            .map(renderer -> renderer.getOrCreate(BukkitAdapter.adapt(bossEntity)));
        tracker = created.orElse(null);
        if (tracker == null) {
            player.sendMessage(Component.text("BetterModel 모델을 못 찾음: " + boss.model(), NamedTextColor.RED));
            return;
        }
        placeDummy(DEFAULT_DUMMY_REACH);
        player.sendMessage(Component.text(boss.label() + " 소환 (" + boss.model() + ")", NamedTextColor.YELLOW));
        Bukkit.getScheduler().runTaskLater(plugin, () -> logHitbox(player), 10L);
    }

    /** Logs the entities right around the boss so the hit box BetterModel made can be checked from the console. */
    private void logHitbox(Player player) {
        if (bossEntity == null || !bossEntity.isValid()) {
            return;
        }
        StringBuilder out = new StringBuilder();
        out.append(String.format(Locale.ROOT, "[bosstest] %s base %s box %.2fx%.2f", boss.model(), bossEntity.getType(),
            bossEntity.getBoundingBox().getWidthX(), bossEntity.getBoundingBox().getHeight()));
        for (Entity e : bossEntity.getNearbyEntities(4, 6, 4)) {
            if (e == dummy || e == player) {
                continue;
            }
            out.append(String.format(Locale.ROOT, " | %s %s box %.2fx%.2fx%.2f at %+.2f,%+.2f,%+.2f", e.getType(),
                e.getClass().getSimpleName(), e.getBoundingBox().getWidthX(), e.getBoundingBox().getHeight(),
                e.getBoundingBox().getWidthZ(), e.getLocation().getX() - bossEntity.getLocation().getX(),
                e.getLocation().getY() - bossEntity.getLocation().getY(), e.getLocation().getZ() - bossEntity.getLocation().getZ()));
        }
        plugin.getLogger().info(out.toString());
    }

    private void placeDummy(double reach) {
        if (bossEntity == null || !bossEntity.isValid()) {
            return;
        }
        Location at = bossEntity.getLocation().clone().add(facing.clone().multiply(reach));
        at.setDirection(facing.clone().multiply(-1));
        at.setPitch(0);
        dummyHome = at.clone();
        if (dummy != null && dummy.isValid()) {
            dummy.teleport(at);
            return;
        }
        dummy = at.getWorld().spawn(at, Zombie.class, z -> {
            z.addScoreboardTag(TAG);
            z.setAI(false);
            z.setSilent(true);
            z.setInvulnerable(true);
            z.setPersistent(false);
            z.setShouldBurnInDay(false);
            z.setAdult();
            z.setCanPickupItems(false);
            z.customName(Component.text("허수아비", NamedTextColor.GOLD));
            z.setCustomNameVisible(true);
            z.getEquipment().clear();
            z.getEquipment().setItem(EquipmentSlot.HEAD, new ItemStack(Material.CARVED_PUMPKIN));
            z.getEquipment().setItem(EquipmentSlot.CHEST, new ItemStack(Material.LEATHER_CHESTPLATE));
        });
    }

    private void removeAll() {
        if (tracker != null) {
            tracker.close();
            tracker = null;
        }
        for (var world : Bukkit.getWorlds()) {
            for (Entity e : world.getEntities()) {
                if (e.getScoreboardTags().contains(TAG)) {
                    e.remove();
                }
            }
        }
        bossEntity = null;
        dummy = null;
    }

    // ---- motions ----

    private void stopMotion() {
        if (running != null) {
            running.cancel();
            running = null;
        }
        if (tracker != null && runningMotion != null) {
            if (runningMotion.equals(CORE_FULL)) {
                tracker.stopAnimation("core_open");
                tracker.stopAnimation("core_hold");
                tracker.stopAnimation("core_close");
            } else {
                tracker.stopAnimation(runningMotion);
            }
        }
        if (bossEntity != null && bossEntity.isValid()) {
            bossEntity.getPathfinder().stopPathfinding();
        }
        runningMotion = null;
    }

    private void play(Player player, Motion motion) {
        stopMotion();
        if (motion.id().equals(CORE_FULL)) {
            playCore(motion);
            return;
        }
        float speed = slow ? 0.5f : 1f;
        double length = BetterModel.model(boss.model()).flatMap(r -> r.animation(motion.id())).map(a -> (double) a.length()).orElse(0.0);
        if (length <= 0) {
            player.sendMessage(Component.text("애니메이션 없음: " + motion.id(), NamedTextColor.RED));
            return;
        }
        if (motion.reach() > 0) {
            placeDummy(motion.reach());
        }
        boolean walk = motion.id().equals("walk");
        AnimationModifier modifier = AnimationModifier.builder()
            .type(loop || walk ? AnimationIterator.Type.LOOP : AnimationIterator.Type.PLAY_ONCE)
            .speed(speed)
            .start(1)
            .end(1)
            .build();
        tracker.animate(motion.id(), modifier);
        runningMotion = motion.id();
        if (walk) {
            startWalk(player, speed);
        }
        final double animLength = length;
        running = new org.bukkit.scheduler.BukkitRunnable() {
            private int tick;

            @Override
            public void run() {
                double before = tick / 20.0 * speed;
                tick++;
                double now = tick / 20.0 * speed;
                if (!loop && !walk && before >= animLength) {
                    stopMotion();
                    return;
                }
                List<Cue> cues = walk ? stepCues(animLength) : motion.cues();
                for (Cue cue : cues) {
                    double a = before % animLength;
                    double b = now % animLength;
                    boolean passed = a <= b ? (cue.time() >= a && cue.time() < b) : (cue.time() >= a || cue.time() < b);
                    if (!loop && !walk && before >= animLength) {
                        passed = false;
                    }
                    if (passed) {
                        fire(cue);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void playCore(Motion motion) {
        float speed = slow ? 0.5f : 1f;
        double open = BetterModel.model(boss.model()).flatMap(r -> r.animation("core_open")).map(a -> (double) a.length()).orElse(2.6);
        double close = BetterModel.model(boss.model()).flatMap(r -> r.animation("core_close")).map(a -> (double) a.length()).orElse(1.2);
        tracker.animate("core_open", AnimationModifier.builder().type(AnimationIterator.Type.HOLD_ON_LAST).speed(speed).start(1).end(1).build());
        runningMotion = CORE_FULL;
        for (Cue cue : motion.cues()) {
            fire(cue);
        }
        double holdEnd = open + CORE_HOLD_SECONDS;
        running = new org.bukkit.scheduler.BukkitRunnable() {
            private int tick;
            private int phase;
            private boolean shutPlayed;
            private boolean creakPlayed;

            @Override
            public void run() {
                tick++;
                double t = tick / 20.0 * speed;
                if (tracker == null || bossEntity == null || !bossEntity.isValid()) {
                    cancel();
                    return;
                }
                if (phase == 0 && t >= open) {
                    phase = 1;
                    tracker.animate("core_hold", AnimationModifier.builder().type(AnimationIterator.Type.LOOP).speed(speed).start(0).end(1).build());
                    tracker.stopAnimation("core_open");
                }
                if (phase == 1) {
                    if (tick % 4 == 0) {
                        Location core = coreLocation();
                        core.getWorld().spawnParticle(Particle.FLAME, core, 4, 0.25, 0.2, 0.1, 0.01);
                        core.getWorld().spawnParticle(Particle.LAVA, core, 1, 0.2, 0.15, 0.1, 0);
                    }
                    if (t >= holdEnd) {
                        phase = 2;
                        tracker.animate("core_close", AnimationModifier.builder().type(AnimationIterator.Type.PLAY_ONCE).speed(speed).start(0).end(1).build());
                        tracker.stopAnimation("core_hold");
                    }
                }
                if (phase == 2 && !creakPlayed) {
                    creakPlayed = true;
                    playCoreCreak();
                }
                if (phase == 2 && !shutPlayed && t >= holdEnd + CORE_SHUT_AT) {
                    shutPlayed = true;
                    playCoreShut();
                }
                if (phase == 2 && t >= holdEnd + close) {
                    cancel();
                    running = null;
                    runningMotion = null;
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** Placeholder creak while the plate rises (until boss.el_core_close exists). */
    private void playCoreCreak() {
        Location at = coreLocation();
        at.getWorld().playSound(at, org.bukkit.Sound.BLOCK_GRINDSTONE_USE, SoundCategory.HOSTILE, 1.0f, 0.5f);
        at.getWorld().playSound(at, org.bukkit.Sound.BLOCK_IRON_TRAPDOOR_OPEN, SoundCategory.HOSTILE, 0.8f, 0.5f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (bossEntity != null && bossEntity.isValid()) {
                bossEntity.getWorld().playSound(coreLocation(), org.bukkit.Sound.BLOCK_IRON_TRAPDOOR_OPEN, SoundCategory.HOSTILE, 0.8f, 0.55f);
            }
        }, slow ? 20L : 10L);
    }

    /**
     * The plate hitting the chest. Placeholder until boss.el_core_close exists: a low iron door slam over an iron
     * golem hit.
     */
    private void playCoreShut() {
        Location at = coreLocation();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        at.getWorld().playSound(at, org.bukkit.Sound.BLOCK_IRON_DOOR_CLOSE, SoundCategory.HOSTILE, 1.5f, 0.5f + random.nextFloat() * 0.1f);
        at.getWorld().playSound(at, org.bukkit.Sound.ENTITY_IRON_GOLEM_DAMAGE, SoundCategory.HOSTILE, 1.0f, 0.6f);
    }

    /** The Ember Lord's core: about 2.9 blocks up and 1 block in front of its pivot. */
    private Location coreLocation() {
        return bossEntity.getLocation().clone().add(facing.clone().multiply(1.0)).add(0, 2.9, 0);
    }

    private List<Cue> stepCues(double length) {
        String step = boss.soundPrefix().equals("vh") ? null : "step";
        return List.of(new Cue(length * 0.25, step, false), new Cue(length * 0.75, step, false));
    }

    private void fire(Cue cue) {
        if (bossEntity == null || !bossEntity.isValid()) {
            return;
        }
        if (cue.sound() != null) {
            playBossSound(boss.soundPrefix() + "_" + cue.sound(), bossEntity.getLocation());
        }
        if (cue.hit() && dummy != null && dummy.isValid()) {
            hitDummy();
        }
    }

    /** boss.<name>.<n>, never the same variant twice in a row, pitch 0.9-1.1. */
    private void playBossSound(String name, Location at) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        String previous = lastSound.get(name);
        String pick;
        do {
            pick = "pyundlekit:boss." + name + "." + (1 + random.nextInt(4));
        } while (pick.equals(previous));
        lastSound.put(name, pick);
        at.getWorld().playSound(at, pick, SoundCategory.HOSTILE, 1.5f, 0.9f + random.nextFloat() * 0.2f);
    }

    private void hitDummy() {
        Location base = dummyHome != null ? dummyHome : dummy.getLocation();
        dummy.playHurtAnimation(0);
        base.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, base.clone().add(0, 1.2, 0), 6, 0.25, 0.4, 0.25, 0.1);
        base.getWorld().spawnParticle(Particle.SWEEP_ATTACK, base.clone().add(0, 1.0, 0), 1);
        base.getWorld().playSound(base, org.bukkit.Sound.ENTITY_PLAYER_HURT, SoundCategory.HOSTILE, 0.6f, 1.0f);
        Location pushed = base.clone().add(facing.clone().multiply(0.35));
        dummy.teleport(pushed);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (dummy != null && dummy.isValid() && dummyHome != null) {
                dummy.teleport(dummyHome);
            }
        }, 8L);
    }

    /**
     * Walks the boss a few steps toward the dummy with its own movement (pathfinder), measures the real ground speed
     * and tells the movement-speed attribute that would match the walk animation's feet.
     */
    private void startWalk(Player player, float speed) {
        Location from = bossEntity.getLocation();
        double distance = dummy != null && dummy.isValid() ? from.distance(dummy.getLocation()) - 1.5 : 4;
        double steps = Math.max(1.5, Math.min(6, distance));
        Location target = from.clone().add(facing.clone().multiply(steps));
        double guess = walkAttribute.getOrDefault(boss.model(), boss.footSpeed() / 43.17 * 2);
        AttributeInstance move = bossEntity.getAttribute(Attribute.MOVEMENT_SPEED);
        if (move == null) {
            return;
        }
        move.setBaseValue(guess * speed);
        bossEntity.getPathfinder().moveTo(target, 1.0);
        final long[] startTick = {-1};
        final Location[] start = {null};
        new org.bukkit.scheduler.BukkitRunnable() {
            private int ticks;

            @Override
            public void run() {
                ticks++;
                if (ticks == 10 && bossEntity != null) {
                    startTick[0] = Bukkit.getCurrentTick();
                    start[0] = bossEntity.getLocation().clone();
                }
                if (bossEntity == null || !bossEntity.isValid() || !"walk".equals(runningMotion)) {
                    cancel();
                    return;
                }
                boolean arrived = bossEntity.getLocation().distance(target) < 1.0 || !bossEntity.getPathfinder().hasPath();
                if (!arrived && ticks < 20 * 30) {
                    return;
                }
                cancel();
                if (start[0] == null) {
                    player.sendMessage(Component.text("[걷기] 너무 짧게 걸어서 못 잼. 허수아비를 멀리 두고 다시 눌러 주세요.", NamedTextColor.YELLOW));
                    stopMotion();
                    return;
                }
                double moved = horizontal(bossEntity.getLocation(), start[0]);
                double seconds = (Bukkit.getCurrentTick() - startTick[0]) / 20.0;
                double measured = seconds > 0 ? moved / seconds : 0;
                double wanted = boss.footSpeed() * speed;
                double used = guess * speed;
                double fitted = measured > 0.01 ? used * wanted / measured : used;
                walkAttribute.put(boss.model(), fitted / speed);
                String text = String.format(Locale.ROOT,
                    "[걷기] %.2f칸을 %.1f초에 = %.2f 블록/초 (이동 속도 값 %.4f). 발 기준 %.2f 블록/초 → 맞는 값 %.4f (다음 걷기부터 적용)",
                    moved, seconds, measured, used, wanted, fitted / speed);
                player.sendMessage(Component.text(text, NamedTextColor.GREEN));
                plugin.getLogger().info("[bosstest] " + boss.model() + " " + text);
                stopMotion();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private static double horizontal(Location a, Location b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }
}

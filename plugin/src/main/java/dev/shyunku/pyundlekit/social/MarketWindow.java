package dev.shyunku.pyundlekit.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.shyunku.pyundlekit.PyundleKitPlugin;
import dev.shyunku.pyundlekit.ore.OreItems;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * The window for posting or changing a market offer (#62). It is a real 3×3 container holding what the
 * player gives, so every click, drag and key works as in a chest without any code here; the client draws
 * it with the wanted items and the item list beside it. Until the offer is stored the items belong to the
 * player: closing the window for whatever reason gives them back, and they are noted on the player, so a
 * server crash does not lose them.
 *
 * <p>When changing an offer, the stacks it already holds are shown as marked copies the player can't
 * move. The real stacks stay in the offer, and the copies never leave the window.
 */
public final class MarketWindow implements Listener {
    private static final String TITLE_NEW = "제안 올리기";
    private static final String TITLE_EDIT = "제안 수정하기";
    /** On the copy of a stack the offer already holds: its index in the offer. The client reads it too. */
    private static final NamespacedKey KEPT = new NamespacedKey(OreItems.NS, "market_kept");

    private final PyundleKitPlugin plugin;
    private final SocialService social;
    private final MarketItems items;

    MarketWindow(PyundleKitPlugin plugin, SocialService social, MarketItems items) {
        this.plugin = plugin;
        this.social = social;
        this.items = items;
    }

    final class Session implements InventoryHolder {
        private final Player player;
        private final long offerId;
        private final Inventory view;
        private boolean over;

        private Session(Player player, long offerId) {
            this.player = player;
            this.offerId = offerId;
            this.view = Bukkit.createInventory(this, InventoryType.DISPENSER, Component.text(offerId == 0L ? TITLE_NEW : TITLE_EDIT));
        }

        /** The offer being changed, or 0 for a new one. */
        long offerId() {
            return offerId;
        }

        @Override
        public Inventory getInventory() {
            return view;
        }

        /** What the player put in, in slot order. */
        List<ItemStack> added() {
            List<ItemStack> added = new ArrayList<>();
            for (ItemStack stack : view.getContents()) {
                if (stack != null && !stack.getType().isAir() && !isKept(stack)) {
                    added.add(stack.clone());
                }
            }
            return added;
        }

        /** The offer has the items now: nothing goes back when the window closes. */
        void taken() {
            over = true;
            view.clear();
            SocialService.inWindow(player, List.of());
        }

        /** Once a click or drag went through. */
        private void note() {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!over) {
                    SocialService.inWindow(player, added());
                }
            });
        }

        private void giveBack() {
            if (over) {
                return;
            }
            List<ItemStack> back = added();
            taken();
            if (back.isEmpty()) {
                return;
            }
            int boxed = social.give(SocialService.key(player), back, "market:window");
            SocialService.save(player);
            if (boxed > 0) {
                player.sendMessage(Component.text()
                    .append(Component.text("[거래] ", NamedTextColor.AQUA))
                    .append(Component.text("올리지 않은 물건 " + boxed + "개 묶음은 받을 물건함으로 갔어요. 빈칸이 생기면 자동으로 들어와요", NamedTextColor.WHITE))
                    .build());
            }
        }
    }

    /** offerId 0 and nothing posted for a new offer. */
    void open(Player player, long offerId, List<ItemStack> posted, JsonArray want) {
        Session session = new Session(player, offerId);
        for (int i = 0; i < posted.size() && i < session.view.getSize(); i++) {
            ItemStack copy = posted.get(i).clone();
            int index = i;
            copy.editMeta(meta -> meta.getPersistentDataContainer().set(KEPT, PersistentDataType.INTEGER, index));
            session.view.setItem(i, copy);
        }
        // the client needs this when the window arrives, so it goes first
        JsonObject setup = new JsonObject();
        setup.addProperty("t", "marketPost");
        setup.add("want", want);
        setup.add("items", items.list());
        plugin.getMenuChannel().sendRaw(player, setup);
        player.openInventory(session.view);
    }

    /** The player's open window, or null. */
    Session session(Player player) {
        return player.getOpenInventory().getTopInventory().getHolder(false) instanceof Session session && !session.over ? session : null;
    }

    private static boolean isKept(ItemStack stack) {
        return stack != null && stack.hasItemMeta() && stack.getItemMeta().getPersistentDataContainer().has(KEPT);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Session session) {
            if (session.over || isKept(event.getCurrentItem())) {
                event.setCancelled(true);
            }
            session.note();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof Session session) {
            if (session.over) {
                event.setCancelled(true);
            }
            session.note();
        }
    }

    /** Also on leaving, on death and when another window opens. */
    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder(false) instanceof Session session) {
            session.giveBack();
        }
    }

    /** The client drops its window when the world changes. */
    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        if (session(event.getPlayer()) != null) {
            event.getPlayer().closeInventory();
        }
    }

    /** Server stop: close events no longer reach a disabled plugin. */
    public void shutdown() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Session session = session(player);
            if (session != null) {
                session.giveBack();
                player.closeInventory();
            }
        }
    }
}

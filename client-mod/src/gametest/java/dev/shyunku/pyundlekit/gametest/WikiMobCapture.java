package dev.shyunku.pyundlekit.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Wiki material (#61): every living mob drawn alone on black and on white (for a transparent picture) and its default
 * attributes in wiki-mobs.json. Runs only when PYUNDLE_WIKI_MOBS (output folder) is set. With PYUNDLE_WIKI_PARTS=elites
 * only our six elite mobs (#36), in their own skins.
 */
public final class WikiMobCapture implements FabricClientGameTest {
    private static final Map<String, Holder<Attribute>> ATTRIBUTES = new LinkedHashMap<>();

    static {
        ATTRIBUTES.put("max_health", Attributes.MAX_HEALTH);
        ATTRIBUTES.put("attack_damage", Attributes.ATTACK_DAMAGE);
        ATTRIBUTES.put("armor", Attributes.ARMOR);
        ATTRIBUTES.put("armor_toughness", Attributes.ARMOR_TOUGHNESS);
        ATTRIBUTES.put("movement_speed", Attributes.MOVEMENT_SPEED);
        ATTRIBUTES.put("flying_speed", Attributes.FLYING_SPEED);
        ATTRIBUTES.put("knockback_resistance", Attributes.KNOCKBACK_RESISTANCE);
        ATTRIBUTES.put("follow_range", Attributes.FOLLOW_RANGE);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        String out = System.getenv("PYUNDLE_WIKI_MOBS");
        if (out == null || out.isBlank()) {
            return;
        }
        context.getInput().resizeWindow(1280, 720);
        context.runOnClient(client -> {
            client.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0);
            client.options.guiScale().set(2);
            client.resizeGui();
            org.lwjgl.sdl.SDLVideo.SDL_SetWindowPosition(client.getWindow().handle(), 2560 + 200, 120);
        });
        JsonObject all = new JsonObject();
        JsonObject items = new JsonObject();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            if ("elites".equals(System.getenv("PYUNDLE_WIKI_PARTS"))) {
                elites(context);
                return;
            }
            for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
                String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
                if (!DefaultAttributes.hasSupplier(type) || id.equals("player")) {
                    continue;
                }
                all.add(id, describe(type));
                if ("items".equals(System.getenv("PYUNDLE_WIKI_PARTS"))) {
                    continue;
                }
                Mob screen;
                try {
                    screen = context.computeOnClient(client -> new Mob(state(client, type)));
                } catch (RuntimeException exception) {
                    System.out.println("[WikiMobCapture] no picture for " + id + ": " + exception);
                    continue;
                }
                context.setScreen(() -> screen);
                for (int bg : new int[] {0xFF000000, 0xFFFFFFFF}) {
                    screen.background = bg;
                    context.waitTicks(1);
                    context.takeScreenshot("wikimob-" + id + (bg == 0xFF000000 ? "-black" : "-white"));
                }
            }
            List<ItemStack> stacks = context.computeOnClient(client -> BuiltInRegistries.ITEM.stream().filter(item -> item != net.minecraft.world.item.Items.AIR)
                .map(ItemStack::new).peek(stack -> stack.set(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false)).toList());
            for (int page = 0; page * Items.PER_PAGE < stacks.size(); page++) {
                List<ItemStack> shown = stacks.subList(page * Items.PER_PAGE, Math.min(stacks.size(), (page + 1) * Items.PER_PAGE));
                Items screen = context.computeOnClient(client -> new Items(shown));
                context.setScreen(() -> screen);
                for (int bg : new int[] {0xFF000000, 0xFFFFFFFF}) {
                    screen.background = bg;
                    context.waitTicks(3);
                    context.takeScreenshot("wikiitems-" + page + (bg == 0xFF000000 ? "-black" : "-white"));
                }
            }
            JsonArray order = new JsonArray();
            stacks.forEach(stack -> order.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()));
            items.add("order", order);
            context.setScreen(() -> null);
        }
        try {
            Files.writeString(Path.of(out, "wiki-items.json"), items.toString(), StandardCharsets.UTF_8);
            Files.createDirectories(Path.of(out));
            Files.writeString(Path.of(out, "wiki-mobs.json"), new GsonBuilder().setPrettyPrinting().create().toJson(all), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
        System.out.println("[WikiMobCapture] done, " + all.size() + " mobs");
    }

    private static void elites(ClientGameTestContext context) {
        Map<String, EntityType<?>> kinds = new LinkedHashMap<>();
        for (String[] e : new String[][] {{"berserker_zombie", "zombie"}, {"blast_creeper", "creeper"}, {"marksman_skeleton", "skeleton"},
            {"leaping_spider", "spider"}, {"deep_drowned", "drowned"}, {"frenzy_blaze", "blaze"}}) {
            kinds.put(e[0], BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(e[1])));
        }
        kinds.forEach((kind, type) -> {
            Mob screen = context.computeOnClient(client -> {
                // state() draws entity 1: the server's "this one is an elite" message for it
                JsonObject elite = new JsonObject();
                elite.addProperty("id", 1);
                elite.addProperty("k", kind);
                dev.shyunku.pyundlekit.client.Elites.handle(elite);
                return new Mob(state(client, type));
            });
            context.setScreen(() -> screen);
            for (int bg : new int[] {0xFF000000, 0xFFFFFFFF}) {
                screen.background = bg;
                context.waitTicks(1);
                context.takeScreenshot("wikielite-" + kind + (bg == 0xFF000000 ? "-black" : "-white"));
            }
        });
        context.setScreen(() -> null);
        System.out.println("[WikiMobCapture] done, " + kinds.size() + " elites");
    }

    @SuppressWarnings("unchecked")
    private static JsonObject describe(EntityType<?> type) {
        JsonObject o = new JsonObject();
        o.addProperty("category", type.getCategory().getName());
        o.addProperty("width", type.getWidth());
        o.addProperty("height", type.getHeight());
        o.addProperty("fire_immune", type.fireImmune());
        AttributeSupplier supplier = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type);
        ATTRIBUTES.forEach((name, attribute) -> {
            if (supplier.hasAttribute(attribute)) {
                o.addProperty(name, supplier.getBaseValue(attribute));
            }
        });
        return o;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static EntityRenderState state(Minecraft client, EntityType<?> type) {
        Entity entity = type.create(client.level, EntitySpawnReason.COMMAND);
        entity.setId(1);
        entity.snapTo(client.player.getX(), client.player.getY(), client.player.getZ(), 0, 0);
        EntityRenderer renderer = client.getEntityRenderDispatcher().getRenderer(entity);
        EntityRenderState state = renderer.createRenderState(entity, 1.0F);
        state.shadowPieces.clear();
        state.outlineColor = 0;
        state.nameTag = null;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180.0F + 32.0F;
            living.yRot = -8.0F;
            living.xRot = 0.0F;
            living.scale = 1.0F;
        }
        return state;
    }

    private static final class Mob extends Screen {
        private final EntityRenderState state;
        volatile int background = 0xFF000000;

        Mob(EntityRenderState state) {
            super(Component.literal("mob"));
            this.state = state;
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
            g.fill(0, 0, width, height, background);
            float w = state.boundingBoxWidth;
            float h = state.boundingBoxHeight;
            float scale = Math.min(160.0F / h, 160.0F / Math.max(w * 1.5F, 0.3F));
            Quaternionf turn = new Quaternionf().rotateZ((float) Math.PI).mul(new Quaternionf().rotateX((float) Math.toRadians(-12)));
            if (state.entityType == net.minecraft.world.entity.EntityTypes.ENDER_DRAGON) {
                // the dragon ignores the body turn and faces away
                turn.mul(new Quaternionf().rotateY((float) Math.toRadians(180 - 32)));
            }
            g.entity(state, scale, new Vector3f(0, h / 2, 0), turn, null, 0, 0, width, height);
        }
    }

    /** Every item in the game's own inventory look, 18 GUI pixels apart. */
    private static final class Items extends Screen {
        static final int COLUMNS = 35;
        static final int PER_PAGE = COLUMNS * 19;
        private final List<ItemStack> stacks;
        volatile int background = 0xFF000000;

        Items(List<ItemStack> stacks) {
            super(Component.literal("items"));
            this.stacks = stacks;
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
            g.fill(0, 0, width, height, background);
            for (int i = 0; i < stacks.size(); i++) {
                g.item(stacks.get(i), 1 + i % COLUMNS * 18, 1 + i / COLUMNS * 18);
            }
        }
    }
}

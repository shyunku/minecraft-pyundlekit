import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Writes the block numbers the wiki's item pages need and the game files do not hold (hardness, blast resistance, light) and the effects of potions.
 * Run it with the deobfuscated 26.3 jar and its libraries on the class path: java -cp ... DexFacts.java out.json
 */
public class DexFacts {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        JsonObject out = new JsonObject();
        for (Block block : BuiltInRegistries.BLOCK) {
            JsonObject o = new JsonObject();
            BlockState state = block.defaultBlockState();
            o.addProperty("hardness", block.defaultDestroyTime());
            o.addProperty("resistance", block.getExplosionResistance());
            int low = 15;
            int high = 0;
            for (BlockState s : block.getStateDefinition().getPossibleStates()) {
                low = Math.min(low, s.getLightEmission());
                high = Math.max(high, s.getLightEmission());
            }
            JsonArray light = new JsonArray();
            light.add(state.getLightEmission());
            light.add(low);
            light.add(high);
            o.add("light", light);
            o.addProperty("tool", state.requiresCorrectToolForDrops());
            o.addProperty("item", BuiltInRegistries.ITEM.getKey(block.asItem()).getPath());
            o.addProperty("block_item", block.asItem() instanceof BlockItem);
            out.add(BuiltInRegistries.BLOCK.getKey(block).getPath(), o);
        }
        JsonObject potions = new JsonObject();
        for (Potion potion : BuiltInRegistries.POTION) {
            JsonArray effects = new JsonArray();
            for (MobEffectInstance effect : potion.getEffects()) {
                JsonArray e = new JsonArray();
                e.add(effect.getEffect().unwrapKey().orElseThrow().identifier().getPath());
                e.add(effect.getAmplifier());
                e.add(effect.getDuration());
                effects.add(e);
            }
            potions.add(BuiltInRegistries.POTION.getKey(potion).getPath(), effects);
        }
        JsonObject all = new JsonObject();
        all.add("blocks", out);
        all.add("potions", potions);
        Files.writeString(Path.of(args[0]), new GsonBuilder().create().toJson(all));
        System.out.println(out.size() + " blocks");
        System.exit(0);
    }
}

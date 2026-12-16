package dev.shyunku.pyundlekit.client.mixin;

import java.util.Collection;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The vanilla effect list pieces, so 갈증 완화 can follow the real effects in the same style. */
@Mixin(EffectsInInventory.class)
public interface EffectsInInventoryInvoker {
    @Invoker("extractEffects")
    void pyundlekit$extractEffects(GuiGraphicsExtractor g, Collection<MobEffectInstance> effects, int x, int spacing,
                                   int mouseX, int mouseY, int maxWidth);

    @Invoker("extractBackground")
    int pyundlekit$extractBackground(GuiGraphicsExtractor g, Font font, Component name, Component duration, int x, int y,
                                     boolean ambient, int maxWidth);
}

package dev.shyunku.pyundlekit.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where a container screen sits, for drawing next to it like the vanilla effect list. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenPosAccessor {
    @Accessor("leftPos")
    int pyundlekit$leftPos();

    @Accessor("topPos")
    int pyundlekit$topPos();

    @Accessor("imageWidth")
    int pyundlekit$imageWidth();
}

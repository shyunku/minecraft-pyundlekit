package dev.shyunku.pyundlekit.client.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Moves chest slots for screens that draw a chest menu in another layout (the cooking pot). */
@Mixin(Slot.class)
public interface SlotPosAccessor {
    @Mutable
    @Accessor("x")
    void pyundlekit$setX(int x);

    @Mutable
    @Accessor("y")
    void pyundlekit$setY(int y);
}

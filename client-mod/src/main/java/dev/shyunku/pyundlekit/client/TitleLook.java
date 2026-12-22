package dev.shyunku.pyundlekit.client;

import net.minecraft.network.chat.Component;

/** Added to entity render states by TitleRenderStateMixin: the title line above the name tag, or null. */
public interface TitleLook {
    Component pyundlekit$title();

    void pyundlekit$setTitle(Component title);
}

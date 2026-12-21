package com.tweakswitch.mixin;

import net.minecraft.client.gui.components.tabs.GridLayoutTab;
import net.minecraft.client.gui.layouts.GridLayout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The grid a tab lays its buttons out in, so {@link CreateWorldMoreTabMixin} can add one. */
@Mixin(GridLayoutTab.class)
public interface GridLayoutTabAccessor {
	@Accessor("layout")
	GridLayout tweakswitch$layout();
}

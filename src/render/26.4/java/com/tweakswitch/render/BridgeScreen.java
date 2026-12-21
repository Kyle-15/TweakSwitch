package com.tweakswitch.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen that draws its own background and an overlay above its widgets, through {@link Gfx}. 26.4 version: the game hands the mouse position over through the graphics object, not as arguments. */
public abstract class BridgeScreen extends Screen {
	protected BridgeScreen(final Component title) {
		super(title);
	}

	@Override
	public final void extractBackground(final GuiGraphicsExtractor graphics) {
		this.drawBackground(new Gfx(graphics), graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
	}

	@Override
	public final void extractRenderState(final GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		this.drawOverlay(new Gfx(graphics), graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
	}

	/** Everything behind the widgets. */
	protected abstract void drawBackground(Gfx graphics, int mouseX, int mouseY, float partialTick);

	/** Anything on top of the widgets, like the preview panel. */
	protected void drawOverlay(final Gfx graphics, final int mouseX, final int mouseY, final float partialTick) {
	}
}

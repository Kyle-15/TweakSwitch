package com.tweakswitch.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** A vanilla {@link Button} (click handler, narration) that draws itself through {@link Gfx}. 26.4 version: the game hands the mouse position over through the graphics object, not as arguments. */
public abstract class BridgePlainButton extends Button {
	protected BridgePlainButton(final int x, final int y, final int width, final int height, final Component message, final OnPress onPress) {
		super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
	}

	@Override
	protected final void extractContents(final GuiGraphicsExtractor graphics) {
		this.drawContents(new Gfx(graphics), graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
	}

	protected abstract void drawContents(Gfx graphics, int mouseX, int mouseY, float partialTick);
}

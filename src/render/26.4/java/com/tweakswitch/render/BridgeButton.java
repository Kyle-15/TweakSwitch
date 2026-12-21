package com.tweakswitch.render;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.network.chat.Component;

/** A clickable widget that draws itself entirely through {@link Gfx}. 26.4 version: the game hands the mouse position over through the graphics object, not as arguments. */
public abstract class BridgeButton extends AbstractButton {
	protected BridgeButton(final int x, final int y, final int width, final int height, final Component message) {
		super(x, y, width, height, message);
	}

	@Override
	protected final void extractContents(final GuiGraphicsExtractor graphics) {
		this.drawContents(new Gfx(graphics), graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
	}

	protected abstract void drawContents(Gfx graphics, int mouseX, int mouseY, float partialTick);
}

package com.tweakswitch.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;

/** A scrolling list whose background, separators, scrollbar and rows draw through {@link Gfx}. 26.4 version: the game hands the mouse position over through the graphics object, not as arguments. */
public abstract class BridgeList<E extends BridgeList.Entry<E>> extends ContainerObjectSelectionList<E> {
	protected BridgeList(final Minecraft minecraft, final int width, final int height, final int y, final int itemHeight) {
		super(minecraft, width, height, y, itemHeight);
	}

	@Override
	protected final void extractListBackground(final GuiGraphicsExtractor graphics) {
		this.drawListBackground(new Gfx(graphics));
	}

	@Override
	protected final void extractListSeparators(final GuiGraphicsExtractor graphics) {
		this.drawListSeparators(new Gfx(graphics));
	}

	@Override
	protected final void extractScrollbar(final GuiGraphicsExtractor graphics) {
		this.drawScrollbar(new Gfx(graphics), graphics.mouseX(), graphics.mouseY());
	}

	protected abstract void drawListBackground(Gfx graphics);

	protected abstract void drawListSeparators(Gfx graphics);

	protected abstract void drawScrollbar(Gfx graphics, int mouseX, int mouseY);

	/** Whether there's more content than fits, so the scrollbar matters. */
	protected boolean canScroll() {
		return this.scrollable();
	}

	public abstract static class Entry<E extends Entry<E>> extends ContainerObjectSelectionList.Entry<E> {
		@Override
		public final void extractContent(final GuiGraphicsExtractor graphics, final boolean hovered) {
			this.drawContent(new Gfx(graphics), graphics.mouseX(), graphics.mouseY(), hovered, graphics.partialTicks());
		}

		public abstract void drawContent(Gfx graphics, int mouseX, int mouseY, boolean hovered, float partialTick);
	}
}

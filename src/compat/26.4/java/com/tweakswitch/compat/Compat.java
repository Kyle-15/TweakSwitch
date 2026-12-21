package com.tweakswitch.compat;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jspecify.annotations.Nullable;

/**
 * The few game calls whose names differ between Minecraft versions, for Minecraft 26.4. The rest of TweakSwitch calls these, and
 * the build picks this file or another version's (see build.gradle and versions/).
 */
public final class Compat {
	private Compat() {
	}

	public static void setScreen(final Minecraft minecraft, final @Nullable Screen screen) {
		minecraft.gui.setScreen(screen);
	}

	public static @Nullable Screen screen(final Minecraft minecraft) {
		return minecraft.gui.screen();
	}

	public static ToastManager toasts(final Minecraft minecraft) {
		return minecraft.gui.toastManager();
	}

	/** Whether a loading overlay (like the resource reload screen) is up. */
	public static boolean loading(final Minecraft minecraft) {
		return minecraft.gui.overlay() != null;
	}

	/** Opens a folder in the system file manager. */
	public static void openFolder(final Path folder) {
		Blaze3D.openPath(folder);
	}

	/** The input type keybinds use for keyboard keys. */
	public static InputConstants.Type keyboard() {
		return InputConstants.Type.KEYBOARD;
	}

	/** The GPU textures made by {@link #registerImage}. 26.4's texture manager doesn't free them on release, so this does. */
	private static final Map<Identifier, TextureResources> IMAGES = new HashMap<>();

	/**
	 * Shows an image as a texture under {@code id}, and closes the image once it's on the GPU. Smooth textures scale smoothly
	 * when drawn bigger or smaller, for photo-like previews; the others stay crisp, for pixel art.
	 */
	public static void registerImage(final Identifier id, final NativeImage image, final boolean smooth) {
		try (image) {
			TextureResources texture = smooth
				? TextureResources.from2dImage(id::toString, image, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
				: TextureResources.from2dImage(id::toString, image);
			Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(texture));
			TextureResources replaced = IMAGES.put(id, texture);
			if (replaced != null) {
				replaced.close();
			}
		}
	}

	/** Frees a texture made by {@link #registerImage}. */
	public static void releaseImage(final Identifier id) {
		Minecraft.getInstance().getTextureManager().release(id);
		TextureResources texture = IMAGES.remove(id);
		if (texture != null) {
			texture.close();
		}
	}

	/** A file at the root of a pack (like pack.png), or null if it has none. */
	public static byte @Nullable [] readPackRoot(final Pack pack, final String file) throws Exception {
		try (var resources = pack.openMetadata()) {
			IoSupplier<InputStream> resource = resources.getRootResource(file);
			if (resource == null) {
				return null;
			}
			try (InputStream stream = resource.get()) {
				return stream.readAllBytes();
			}
		}
	}

	/** Registers a keybind with Fabric API so it shows in Controls. */
	public static KeyMapping registerKey(final KeyMapping mapping) {
		return KeyMappingHelper.registerKeyMapping(mapping);
	}

	/** A screen's widget list, to add a button to a vanilla screen after it opens. */
	public static List<AbstractWidget> screenWidgets(final Screen screen) {
		return Screens.getWidgets(screen);
	}

	/** Re-lays out the screen after the GUI scale or window size changes. */
	public static void resizeGui(final Minecraft minecraft) {
		minecraft.resizeGui();
	}

	/** Whether a widget should look highlighted: hovered by the mouse, or focused from the keyboard. */
	public static boolean highlighted(final AbstractWidget widget) {
		return widget.isHighlighted();
	}

	/** Whether a widget is shown. */
	public static boolean visible(final AbstractWidget widget) {
		return widget.isVisible();
	}

	/** Vanilla's button click. */
	public static SoundInstance clickSound() {
		return SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK);
	}
}

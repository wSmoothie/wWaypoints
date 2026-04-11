package com.wwaypoints.client;

import com.mojang.blaze3d.opengl.GlSampler;
import com.wwaypoints.client.mixin.GuiGraphicsAccessor;
import com.wwaypoints.wWaypointsClient;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.gui.render.state.GuiItemRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2f;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;

public final class WaypointIcons {
	private WaypointIcons() {
	}

	public static final String AUTOPICK_ICON_ID = "wwaypoints:autopick";
	public static final Identifier AUTOPICK_ICON_TEX = Identifier.fromNamespaceAndPath("wwaypoints", "textures/gui/icons/autopick.png");
	private static Boolean autopickIconPresent;
	private static volatile GpuSampler NEAREST_SAMPLER;

	private static final int STACK_CACHE_MAX = 256;
	private static final Map<String, ItemStack> STACK_CACHE = new LinkedHashMap<>(STACK_CACHE_MAX, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, ItemStack> eldest) {
			return size() > STACK_CACHE_MAX;
		}
	};

	private static String lastFallbackCacheKey;

	public static String fallbackIconId() {
		WwConfig cfg = wWaypointsClient.getConfig();
		if (cfg != null && cfg.labelIconFallbackId != null && !cfg.labelIconFallbackId.isBlank()) {
			return cfg.labelIconFallbackId;
		}
		return "minecraft:grass_block";
	}

	private static void refreshFallbackCacheKey(String fallbackIconId) {
		if (!Objects.equals(lastFallbackCacheKey, fallbackIconId)) {
			lastFallbackCacheKey = fallbackIconId;
			STACK_CACHE.clear();
		}
	}

	private static Item resolveItemStrict(String iconId) {
		if (iconId == null || iconId.isBlank()) {
			return Items.GRASS_BLOCK;
		}
		if (AUTOPICK_ICON_ID.equals(iconId)) {
			// Fallback for render paths that only support ItemStack icons.
			return Items.WOODEN_PICKAXE;
		}
		Identifier id = Identifier.tryParse(iconId);
		if (id == null) {
			return Items.GRASS_BLOCK;
		}
		Item item = BuiltInRegistries.ITEM.getValue(id);
		return item != null && item != Items.AIR ? item : Items.GRASS_BLOCK;
	}

	private static Item resolveItemWithFallback(String iconId, String fallbackIconId) {
		if (iconId == null || iconId.isBlank()) {
			return resolveItemStrict(fallbackIconId);
		}
		if (AUTOPICK_ICON_ID.equals(iconId)) {
			return Items.WOODEN_PICKAXE;
		}
		Identifier id = Identifier.tryParse(iconId);
		if (id == null) {
			return resolveItemStrict(fallbackIconId);
		}
		Item item = BuiltInRegistries.ITEM.getValue(id);
		return item != null && item != Items.AIR ? item : resolveItemStrict(fallbackIconId);
	}

	public static Item resolveItem(String iconId) {
		String fallback = fallbackIconId();
		refreshFallbackCacheKey(fallback);
		return resolveItemWithFallback(iconId, fallback);
	}

	public static ItemStack stack(String iconId) {
		String fallback = fallbackIconId();
		refreshFallbackCacheKey(fallback);
		String key = iconId != null ? iconId : "";
		ItemStack cached = STACK_CACHE.get(key);
		if (cached != null) {
			return cached;
		}
		ItemStack stack = new ItemStack(resolveItemWithFallback(iconId, fallback));
		STACK_CACHE.put(key, stack);
		return stack;
	}

	public static String displayName(String iconId) {
		if (AUTOPICK_ICON_ID.equals(iconId)) {
			return "AutoPick";
		}
		try {
			return stack(iconId).getHoverName().getString();
		} catch (Exception e) {
			return iconId != null ? iconId : "Unknown";
		}
	}

	public static boolean isCustomTexture(String iconId) {
		return AUTOPICK_ICON_ID.equals(iconId);
	}

	public static Identifier texture(String iconId) {
		if (AUTOPICK_ICON_ID.equals(iconId)) {
			return AUTOPICK_ICON_TEX;
		}
		return null;
	}

	public static void renderIcon(GuiGraphics guiGraphics, String iconId, int x, int y) {
		renderIcon(guiGraphics, iconId, x, y, 16);
	}

	public static void renderIcon(GuiGraphics guiGraphics, String iconId, int x, int y, int size) {
		renderIcon(guiGraphics, iconId, x, y, size, 0xFFFFFFFF);
	}

	public static void renderIcon(GuiGraphics guiGraphics, String iconId, int x, int y, int size, int argb) {
		if (guiGraphics == null) {
			return;
		}
		int alpha = (argb >>> 24) & 0xFF;
		if (alpha <= 0) {
			return;
		}
		Identifier tex = texture(iconId);
		if (tex != null) {
			if (AUTOPICK_ICON_TEX.equals(tex)) {
				if (autopickIconPresent == null) {
					Minecraft mc = Minecraft.getInstance();
					boolean present = true;
					if (mc != null) {
						try {
							present = mc.getResourceManager().getResource(tex).isPresent();
						} catch (Throwable ignored) {
							present = true;
						}
					}
					autopickIconPresent = present;
				}
				if (!autopickIconPresent) {
					guiGraphics.renderItem(stack(iconId), x, y);
					return;
				}
			}
			// Ensure pixel-art textures remain crisp (no blurred scaling).
			blitNearest(guiGraphics, Minecraft.getInstance(), tex, x, y, size, size, argb);
			return;
		}
		ItemStack stack = stack(iconId);
		if (alpha < 255) {
			// GUI item renders do not expose a stable alpha pipeline in this runtime.
			// Row fade masking is applied by the caller to keep transitions visually in sync.
			guiGraphics.renderItem(stack, x, y);
			return;
		}
		// Prefer the GUI item render context so block icons consistently render as the 3D/isometric GUI model
		// (instead of occasionally falling back to a flat sprite).
		Minecraft mc = Minecraft.getInstance();
		if (mc != null && mc.level != null && mc.player != null) {
			try {
				GuiRenderState renderState = ((GuiGraphicsAccessor) (Object) guiGraphics).wwaypoints$getGuiRenderState();
				if (renderState != null) {
					TrackingItemStackRenderState itemState = new TrackingItemStackRenderState();
					mc.getItemModelResolver().updateForTopItem(itemState, stack, ItemDisplayContext.GUI, mc.level, mc.player, 0);
					String name = "wwaypoints_icon:" + (iconId != null ? iconId : "");
					renderState.submitItem(new GuiItemRenderState(name, new Matrix3x2f(guiGraphics.pose()), itemState, x, y, null));
					return;
				}
			} catch (Throwable ignored) {
			}
		}
		guiGraphics.renderItem(stack, x, y);
	}

	private static GpuSampler nearestSampler() {
		GpuSampler existing = NEAREST_SAMPLER;
		if (existing != null) {
			return existing;
		}
		synchronized (WaypointIcons.class) {
			existing = NEAREST_SAMPLER;
			if (existing != null) {
				return existing;
			}
			NEAREST_SAMPLER = new GlSampler(
				AddressMode.CLAMP_TO_EDGE,
				AddressMode.CLAMP_TO_EDGE,
				FilterMode.NEAREST,
				FilterMode.NEAREST,
				1,
				OptionalDouble.empty()
			);
			return NEAREST_SAMPLER;
		}
	}

	private static void blitNearest(GuiGraphics g, Minecraft mc, Identifier tex, int x, int y, int w, int h, int argb) {
		if (g == null || tex == null) {
			return;
		}
		if (mc == null) {
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0f, 0.0f, w, h, w, h, argb);
			return;
		}
		GuiRenderState renderState;
		try {
			renderState = ((GuiGraphicsAccessor) (Object) g).wwaypoints$getGuiRenderState();
		} catch (Throwable t) {
			renderState = null;
		}
		if (renderState == null) {
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0f, 0.0f, w, h, w, h, argb);
			return;
		}
		AbstractTexture texture;
		try {
			texture = mc.getTextureManager().getTexture(tex);
		} catch (Throwable t) {
			texture = null;
		}
		if (texture == null || texture.getTextureView() == null) {
			g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0f, 0.0f, w, h, w, h, argb);
			return;
		}

		TextureSetup setup = TextureSetup.singleTexture(texture.getTextureView(), nearestSampler());
		renderState.submitBlitToCurrentLayer(new BlitRenderState(
			RenderPipelines.GUI_TEXTURED,
			setup,
			new Matrix3x2f(g.pose()),
			x,
			y,
			x + w,
			y + h,
			0.0f,
			1.0f,
			0.0f,
			1.0f,
			argb,
			null,
			null
		));
	}
}

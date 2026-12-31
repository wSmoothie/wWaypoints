package com.wwaypoints.client;

import com.wwaypoints.WaypointsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class WaypointIcons {
	private WaypointIcons() {
	}

	public static final String AUTOPICK_ICON_ID = "wwaypoints:autopick";
	public static final String DEFAULT_BLOCK_ICON_ID = "wwaypoints:default_block";
	public static final Identifier AUTOPICK_ICON_TEX = com.wwaypoints.client.compat.CompatId.of("wwaypoints", "textures/gui/icons/autopick.png");
	private static final String[] DEFAULT_BLOCK_PREVIEW_IDS = {
		"minecraft:grass_block",
		"minecraft:stone",
		"minecraft:dirt",
		"minecraft:oak_log",
		"minecraft:sand",
		"minecraft:cobblestone",
		"minecraft:deepslate",
		"minecraft:water_bucket"
	};
	private static Boolean autopickIconPresent;
	private static final int STACK_CACHE_MAX = 256;
	private static final Map<String, ItemStack> STACK_CACHE = new LinkedHashMap<>(STACK_CACHE_MAX, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, ItemStack> eldest) {
			return size() > STACK_CACHE_MAX;
		}
	};

	private static String lastFallbackCacheKey;

	public static String fallbackIconId() {
		ModConfig cfg = WaypointsClient.getConfig();
		if (cfg != null && cfg.labelIconFallbackId != null && !cfg.labelIconFallbackId.isBlank()) {
			return cfg.labelIconFallbackId;
		}
		return "minecraft:grass_block";
	}

	public static boolean isDefaultBlockIcon(String iconId) {
		return iconId == null || iconId.isBlank() || DEFAULT_BLOCK_ICON_ID.equals(iconId);
	}

	public static String defaultBlockPreviewIconId() {
		long bucket = System.currentTimeMillis() / 1000L;
		int index = Math.floorMod((int) bucket, DEFAULT_BLOCK_PREVIEW_IDS.length);
		return DEFAULT_BLOCK_PREVIEW_IDS[index];
	}

	private static void refreshFallbackCacheKey(String fallbackIconId) {
		if (!Objects.equals(lastFallbackCacheKey, fallbackIconId)) {
			lastFallbackCacheKey = fallbackIconId;
			STACK_CACHE.clear();
		}
	}

	public static boolean isUsableIconItem(Item item) {
		if (item == null || item == Items.AIR) return false;
		//? if >=26.2 {
		/*return item.builtInRegistryHolder().areComponentsBound();
		*///?} else if ornithe {
		/*return item.hasPicture();
		*///?} else {
		return true;
		//?}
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
		//? if >=1.21.2
		Item item = BuiltInRegistries.ITEM.getValue(id);
		//? if <1.21.2
		//Item item = BuiltInRegistries.ITEM.get(id);
		return isUsableIconItem(item) ? item : Items.GRASS_BLOCK;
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
		//? if >=1.21.2
		Item item = BuiltInRegistries.ITEM.getValue(id);
		//? if <1.21.2
		//Item item = BuiltInRegistries.ITEM.get(id);
		return isUsableIconItem(item) ? item : resolveItemStrict(fallbackIconId);
	}

	public static ItemStack stack(String iconId) {
		if (DEFAULT_BLOCK_ICON_ID.equals(iconId)) {
			iconId = defaultBlockPreviewIconId();
		}
		String fallback = fallbackIconId();
		refreshFallbackCacheKey(fallback);
		String key = iconId != null ? iconId : "";
		ItemStack cached = STACK_CACHE.get(key);
		if (cached != null) {
			return cached;
		}
		Item item = resolveItemWithFallback(iconId, fallback);
		if (!isUsableIconItem(item)) return ItemStack.EMPTY;
		ItemStack stack = new ItemStack(item);
		STACK_CACHE.put(key, stack);
		return stack;
	}

	public static String displayName(String iconId) {
		if (DEFAULT_BLOCK_ICON_ID.equals(iconId)) {
			return "Default Block";
		}
		if (AUTOPICK_ICON_ID.equals(iconId)) {
			return "AutoPick";
		}
		try {
			return stack(iconId).getHoverName().getString();
		} catch (Exception e) {
			return iconId != null ? iconId : "Unknown";
		}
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
			blitNearest(guiGraphics, tex, x, y, size, size, argb);
			return;
		}
		ItemStack stack = stack(iconId);
		if (alpha < 255) {
			// GUI item renders do not expose a stable alpha pipeline in this runtime.
			// Row fade masking is applied by the caller to keep transitions visually in sync.
			guiGraphics.renderItem(stack, x, y);
			return;
		}
		guiGraphics.renderItem(stack, x, y);
	}

	private static void blitNearest(GuiGraphics g, Identifier tex, int x, int y, int w, int h, int argb) {
		if (g == null || tex == null) {
			return;
		}
		com.wwaypoints.client.compat.GuiCompat.blit(g, tex, x, y, 0.0f, 0.0f, w, h, w, h, argb);
	}
}

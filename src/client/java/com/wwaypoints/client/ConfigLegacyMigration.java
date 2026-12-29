package com.wwaypoints.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Applies compatibility migrations for settings written by older wWaypoints releases. */
final class ConfigLegacyMigration {
	private ConfigLegacyMigration() {
	}

	static boolean apply(JsonElement root, ModConfig cfg) {
		if (cfg == null || root == null || !root.isJsonObject()) {
			return false;
		}
		JsonObject obj = root.getAsJsonObject();
		boolean shouldSave = applyLegacyGeneralDefaults(obj, cfg);
		shouldSave |= applyLegacyEditorPreferences(obj, cfg);
		shouldSave |= applyLegacyHideWaypointCycle(obj, cfg);
		shouldSave |= ConfigStorage.sanitizeColorRules(cfg);
		ConfigStorage.sanitizeNewFields(cfg);
		shouldSave |= captureLegacyFovBaseline(obj, cfg);
		migrateLegacyLabelLayout(obj, cfg);
		migrateLegacyWorldMarkerMode(obj, cfg);
		return shouldSave;
	}

	private static boolean applyLegacyGeneralDefaults(JsonObject obj, ModConfig cfg) {
		boolean shouldSave = false;
		// Migration: Random Colors boolean -> RandomColorsMode enum.
		if (!obj.has("randomColorsMode")) {
			if (obj.has("randomColors")) {
				try {
					boolean enabled = obj.get("randomColors").getAsBoolean();
					cfg.randomColorsMode = enabled ? ModConfig.RandomColorsMode.ON : ModConfig.RandomColorsMode.OFF;
				} catch (Exception ignored) {
				}
			} else if (cfg.randomColorsMode == null) {
				cfg.randomColorsMode = ModConfig.RandomColorsMode.ON;
			}
		}

		// Default: showDistance should be ON for new installs, but preserve explicit user choice.
		if (!obj.has("showDistance")) {
			cfg.showDistance = true;
		}
		if (!obj.has("alwaysShowDistance")) {
			cfg.alwaysShowDistance = true;
			shouldSave = true;
		}

		// New UI settings: if missing, apply defaults.
		if (!obj.has("menuBackgroundDarknessPercent")) {
			cfg.menuBackgroundDarknessPercent = 50;
			shouldSave = true;
		}
		// menuBackgroundBlur removed in 0.3.0-dev; ignore if present.

		if (!obj.has("hopliteEnabled")) {
			cfg.hopliteEnabled = true;
			shouldSave = true;
		}
		if (!obj.has("fillOpacityPercent") || cfg.fillOpacityPercent == 25) {
			cfg.fillOpacityPercent = 10;
			shouldSave = true;
		}
		if (!obj.has("useBlockModel")) {
			cfg.useBlockModel = true;
			shouldSave = true;
		}

		// Migration: Hoplite auto-pick icon switched from wooden pickaxe to a custom icon.
		if (cfg.hopliteAutoPickAppearance != null && "minecraft:wooden_pickaxe".equals(cfg.hopliteAutoPickAppearance.iconId)) {
			cfg.hopliteAutoPickAppearance.iconId = WaypointIcons.AUTOPICK_ICON_ID;
			shouldSave = true;
		}
		return shouldSave;
	}

	private static boolean applyLegacyEditorPreferences(JsonObject obj, ModConfig cfg) {
		boolean shouldSave = false;
		if (!obj.has("perWaypointEditor") || cfg.perWaypointEditor == null) {
			cfg.perWaypointEditor = new ModConfig.PerWaypointEditorCustomization();
			shouldSave = true;
		} else if (cfg.perWaypointEditor.quickLabelFadeRange == null) {
			cfg.perWaypointEditor.quickLabelFadeRange = false;
			shouldSave = true;
		}
		return shouldSave;
	}

	private static boolean applyLegacyHideWaypointCycle(JsonObject obj, ModConfig cfg) {
		if (cfg == null) {
			return false;
		}
		if (!obj.has("hideWaypointCycleThresholds")) {
			cfg.hideWaypointCycleThresholds = HideWaypointCycle.fromLegacyThreshold(cfg.hideWaypointsDistanceThreshold);
			return true;
		}
		return false;
	}

	private static boolean captureLegacyFovBaseline(JsonObject obj, ModConfig cfg) {
		// Zoom With FOV baseline: if Zoom With FOV is already ON but baseline is missing (older configs),
		// capture the user's normal FOV setting once and persist it.
		if (cfg.ignoreFov && !obj.has("ignoreFovBaselineDeg")) {
			try {
				net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
				if (mc != null && mc.options != null) {
					float v = (float) mc.options.fov().get();
					if (Float.isFinite(v)) {
						cfg.ignoreFovBaselineDeg = v;
						return true;
					}
				}
			} catch (Throwable ignored) {
			}
		}
		return false;
	}

	private static void migrateLegacyLabelLayout(JsonObject obj, ModConfig cfg) {
		// Migration: older configs stored label sizing in debugLabel fields. If the new field is missing, carry it over.
		// Migration: older configs used a "labelSizePixels" scalar. Map it into iconScale if iconScale is missing.
		if (!obj.has("iconScale")) {
			Float sizePx = null;
			if (obj.has("labelSizePixels")) {
				try {
					sizePx = obj.get("labelSizePixels").getAsFloat();
				} catch (Exception ignored) {
				}
			}
			if (sizePx == null && obj.has("debugLabelIconSizePixels")) {
				try {
					sizePx = obj.get("debugLabelIconSizePixels").getAsFloat();
				} catch (Exception ignored) {
				}
			}
			if (sizePx != null && sizePx > 0.0f) {
				cfg.iconScale = Math.max(0.5f, Math.min(5.0f, sizePx / 31.0f));
			}
		}
		if (!obj.has("labelBgPad") && obj.has("debugLabelBgPad")) {
			try {
				cfg.labelBgPad = Math.max(0.0f, obj.get("debugLabelBgPad").getAsFloat());
			} catch (Exception ignored) {
			}
		}
		if (!obj.has("labelEyeOffset") && obj.has("debugLabelEyeOffset")) {
			try {
				cfg.labelEyeOffset = obj.get("debugLabelEyeOffset").getAsFloat();
			} catch (Exception ignored) {
			}
		}
		if (!obj.has("labelOpacityPercent") && obj.has("debugLabelBgOpacity")) {
			try {
				cfg.labelOpacityPercent = ConfigStorage.alphaToPercent(obj.get("debugLabelBgOpacity").getAsInt());
			} catch (Exception ignored) {
			}
		}

		// 0.0.5+: label layout changed to dynamic rectangles. If upgrading from older configs, tighten padding defaults
		// (users can still increase it in Stylist).
		boolean upgradingToDynamicLabelLayout = !obj.has("labelContentScale") && !obj.has("distanceContentScale");
		if (upgradingToDynamicLabelLayout) {
			try {
				if (obj.has("labelBgPad")) {
					float pad = obj.get("labelBgPad").getAsFloat();
					if (pad >= 6.0f) {
						cfg.labelBgPad = 1.0f;
					}
				}
			} catch (Exception ignored) {
			}
		}
	}

	private static void migrateLegacyWorldMarkerMode(JsonObject obj, ModConfig cfg) {
		// Legacy: worldMarkersEnabled boolean (replaced by waypointRenderMode).
		if (cfg.waypointRenderMode == null && obj.has("worldMarkersEnabled")) {
			try {
				boolean enabled = obj.get("worldMarkersEnabled").getAsBoolean();
				cfg.waypointRenderMode = enabled ? ModConfig.WaypointRenderMode.ALL : ModConfig.WaypointRenderMode.NONE;
			} catch (Exception ignored) {
			}
		}
	}

}

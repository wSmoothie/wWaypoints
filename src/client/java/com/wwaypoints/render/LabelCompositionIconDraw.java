package com.wwaypoints.render;

import com.wwaypoints.WaypointsClient;
import com.wwaypoints.client.ClumpData;
import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointIcons;
import com.wwaypoints.client.label.compose.IconElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;

/** Resolves and draws block/custom icons used by composition elements. */
final class LabelCompositionIconDraw {
	private LabelCompositionIconDraw() {
	}

	static void draw(
		GuiGraphics graphics, Minecraft minecraft, LabelCompositionRenderer.CompositionElementLayout layout,
		Waypoint waypoint, int textArgb, boolean composerPreview
	) {
		if (layout == null || !(layout.element instanceof IconElement icon)) return;
		if (icon.source == IconElement.Source.CUSTOM) {
			Identifier texture = com.wwaypoints.client.label.CustomIcons.resolve(icon.customIconFile);
			if (texture == null) {
				drawUnknownImage(graphics, minecraft, layout, textArgb);
				return;
			}
			int[] dimensions = com.wwaypoints.client.label.CustomIcons.pixelSize(icon.customIconFile);
			int textureW = dimensions != null ? Math.max(1, dimensions[0]) : LabelCompositionLayoutEngine.BASE_ICON_PX;
			int textureH = dimensions != null ? Math.max(1, dimensions[1]) : LabelCompositionLayoutEngine.BASE_ICON_PX;
			float fit = Math.min(LabelCompositionLayoutEngine.BASE_ICON_PX / (float) textureW,
				LabelCompositionLayoutEngine.BASE_ICON_PX / (float) textureH);
			int drawW = Math.max(1, Math.round(textureW * fit));
			int drawH = Math.max(1, Math.round(textureH * fit));
			int offsetX = Math.round((LabelCompositionLayoutEngine.BASE_ICON_PX - drawW) * 0.5F);
			int offsetY = Math.round((LabelCompositionLayoutEngine.BASE_ICON_PX - drawH) * 0.5F);
			com.wwaypoints.client.compat.GuiCompat.pose(graphics).pushMatrix();
			com.wwaypoints.client.compat.GuiCompat.pose(graphics).translate(layout.drawX, layout.drawY);
			com.wwaypoints.client.compat.GuiCompat.pose(graphics).scale(layout.contentScale, layout.contentScale);
			com.wwaypoints.client.compat.GuiCompat.blit(graphics, texture, offsetX, offsetY, 0.0F, 0.0F,
				drawW, drawH, textureW, textureH, textureW, textureH, textArgb);
			com.wwaypoints.client.compat.GuiCompat.pose(graphics).popMatrix();
			return;
		}

		String iconId = resolveIconId(icon, waypoint, minecraft, composerPreview);
		ItemStack item = WaypointIcons.stack(iconId);
		Identifier texture = item == null ? WaypointIcons.texture(iconId) : null;
		if (texture == null && item == null) {
			item = WaypointIcons.stack("minecraft:grass_block");
			if (item == null) texture = WaypointIcons.texture("minecraft:grass_block");
		}
		if (item == null && texture == null) return;

		com.wwaypoints.client.compat.GuiCompat.pose(graphics).pushMatrix();
		com.wwaypoints.client.compat.GuiCompat.pose(graphics).translate(layout.drawX, layout.drawY);
		com.wwaypoints.client.compat.GuiCompat.pose(graphics).scale(layout.contentScale, layout.contentScale);
		if (item != null) {
			WaypointLabelGraphics.renderItemWithAlpha(graphics, minecraft, item, 0, 0, (textArgb >>> 24) & 0xFF);
		} else {
			WaypointLabelGraphics.blitNearest(graphics, minecraft, texture, 0, 0,
				LabelCompositionLayoutEngine.BASE_ICON_PX, LabelCompositionLayoutEngine.BASE_ICON_PX, textArgb);
		}
		com.wwaypoints.client.compat.GuiCompat.pose(graphics).popMatrix();
	}

	private static void drawUnknownImage(GuiGraphics graphics, Minecraft minecraft,
		LabelCompositionRenderer.CompositionElementLayout layout, int textArgb) {
		var pose = com.wwaypoints.client.compat.GuiCompat.pose(graphics);
		int size = LabelCompositionLayoutEngine.BASE_ICON_PX;
		pose.pushMatrix();
		pose.translate(layout.drawX, layout.drawY);
		pose.scale(layout.contentScale, layout.contentScale);
		WaypointLabelGraphics.drawString(graphics, minecraft.font, "?",
			(size - minecraft.font.width("?")) / 2, (size - minecraft.font.lineHeight) / 2, textArgb, 0);
		pose.popMatrix();
	}

	static String resolveIconId(IconElement icon, Waypoint waypoint, Minecraft minecraft, boolean composerPreview) {
		String iconId = icon != null ? icon.iconId : null;
		if (!WaypointIcons.isDefaultBlockIcon(iconId)) {
			return iconId != null && !iconId.isBlank() ? iconId : "minecraft:grass_block";
		}
		if (composerPreview) return WaypointIcons.defaultBlockPreviewIconId();
		String clumpMajority = defaultClumpIconId(waypoint, minecraft);
		if (clumpMajority != null && !clumpMajority.isBlank()) return clumpMajority;
		String rememberedIconId = waypoint != null ? waypoint.getIconId() : null;
		if (!WaypointIcons.isDefaultBlockIcon(rememberedIconId)) return rememberedIconId;
		if (waypoint != null && waypoint.getPosition() != null && minecraft != null && minecraft.level != null) {
			try {
				if (!minecraft.level.hasChunkAt(waypoint.getPosition())) return WaypointIcons.DEFAULT_BLOCK_ICON_ID;
				Item item = com.wwaypoints.client.compat.BlockItemCompat.item(minecraft.level.getBlockState(waypoint.getPosition()));
				if (item != null && item != Items.AIR) {
					Identifier id = BuiltInRegistries.ITEM.getKey(item);
					if (id != null) return id.toString();
				}
			} catch (Exception ignored) {
			}
		}
		return WaypointIcons.DEFAULT_BLOCK_ICON_ID;
	}

	private static String defaultClumpIconId(Waypoint waypoint, Minecraft minecraft) {
		if (waypoint == null || waypoint.getType() != Waypoint.Type.CLUMP || minecraft == null
			|| minecraft.level == null || WaypointsClient.waypointManager == null) return null;
		ClumpData data = WaypointsClient.waypointManager.getClumpData(waypoint.getId());
		if (data == null || data.getMembersByPos().isEmpty()) return null;

		Map<String, Integer> counts = new HashMap<>();
		for (ClumpData.Member member : data.getMembersByPos().values()) {
			if (member == null || member.pos() == null) continue;
			try {
				Item item = com.wwaypoints.client.compat.BlockItemCompat.item(minecraft.level.getBlockState(member.pos()));
				if (item == null || item == Items.AIR) continue;
				Identifier itemId = BuiltInRegistries.ITEM.getKey(item);
				if (itemId != null) counts.merge(itemId.toString(), 1, Integer::sum);
			} catch (Exception ignored) {
			}
		}
		String best = null;
		int bestCount = -1;
		for (Map.Entry<String, Integer> entry : counts.entrySet()) {
			if (entry.getValue() > bestCount) {
				best = entry.getKey();
				bestCount = entry.getValue();
			}
		}
		return best;
	}
}

package com.wwaypoints.client;

import com.wwaypoints.client.label.compose.IconElement;
import com.wwaypoints.client.label.compose.LabelCompositions;
import com.wwaypoints.client.util.ClientDimensionUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluids;

import java.lang.ref.WeakReference;
import java.util.function.Function;

public final class WorldBlockIconService {
	private static final int REMEMBERED_ICON_REFRESH_INTERVAL_TICKS = 10;
	// Weak so a world the player already left can be freed.
	private static WeakReference<Object> rememberedIconLevel = new WeakReference<>(null);
	private static long nextRememberedIconRefreshTick;

	private WorldBlockIconService() {
	}

	public static String iconIdForWorldBlock(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (pos == null || mc == null || mc.level == null) {
			return null;
		}
		if (!mc.level.hasChunkAt(pos)) {
			return null;
		}
		net.minecraft.world.level.block.state.BlockState state = mc.level.getBlockState(pos);
		var fluid = state.getFluidState();
		if (fluid != null && !fluid.isEmpty()) {
			if (fluid.is(Fluids.WATER) || fluid.is(Fluids.FLOWING_WATER)) {
				var id = BuiltInRegistries.ITEM.getKey(net.minecraft.world.item.Items.WATER_BUCKET);
				return id != null ? id.toString() : "minecraft:water_bucket";
			}
			if (fluid.is(Fluids.LAVA) || fluid.is(Fluids.FLOWING_LAVA)) {
				var id = BuiltInRegistries.ITEM.getKey(net.minecraft.world.item.Items.LAVA_BUCKET);
				return id != null ? id.toString() : "minecraft:lava_bucket";
			}
		}
		net.minecraft.world.item.Item item = com.wwaypoints.client.compat.BlockItemCompat.item(state);
		if (item == null || item == net.minecraft.world.item.Items.AIR) {
			return null;
		}
		var id = BuiltInRegistries.ITEM.getKey(item);
		return id != null ? id.toString() : null;
	}

	public static String iconIdForWorldBlockIgnoringAir(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (pos == null || mc == null || mc.level == null) {
			return null;
		}
		net.minecraft.world.level.block.state.BlockState state = mc.level.getBlockState(pos);
		var fluid = state.getFluidState();
		if (fluid != null && !fluid.isEmpty()) {
			if (fluid.is(Fluids.WATER) || fluid.is(Fluids.FLOWING_WATER)) {
				var id = BuiltInRegistries.ITEM.getKey(net.minecraft.world.item.Items.WATER_BUCKET);
				return id != null ? id.toString() : "minecraft:water_bucket";
			}
			if (fluid.is(Fluids.LAVA) || fluid.is(Fluids.FLOWING_LAVA)) {
				var id = BuiltInRegistries.ITEM.getKey(net.minecraft.world.item.Items.LAVA_BUCKET);
				return id != null ? id.toString() : "minecraft:lava_bucket";
			}
		}
		net.minecraft.world.item.Item item = com.wwaypoints.client.compat.BlockItemCompat.item(state);
		if (item == null || item == net.minecraft.world.item.Items.AIR) {
			return null;
		}
		var id = BuiltInRegistries.ITEM.getKey(item);
		return id != null ? id.toString() : null;
	}

	public static boolean resolvePendingBlockIconImports(WaypointManager waypointManager, String dimensionId) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null) {
			return false;
		}
		return resolvePendingBlockIconImports(
			waypointManager,
			dimensionId,
			ClientDimensionUtils.resolve(mc),
			WorldBlockIconService::iconIdForWorldBlock
		);
	}

	static boolean resolvePendingBlockIconImports(
		WaypointManager waypointManager,
		String dimensionId,
		String loadedDimensionId,
		Function<BlockPos, String> loadedBlockIconResolver
	) {
		// The list can show another dimension, whose blocks are not the ones loaded around the player.
		if (waypointManager == null || !loadedDimensionId.equals(dimensionId)) {
			return false;
		}
		boolean changed = false;
		for (Waypoint waypoint : waypointManager.getInternal()) {
			if (waypoint == null || !waypoint.hasPendingBlockIconResolution() || waypoint.getPosition() == null) {
				continue;
			}
			String iconId = loadedBlockIconResolver.apply(waypoint.getPosition());
			if (iconId == null || iconId.isBlank()) {
				continue;
			}
			waypoint.setIconId(iconId);
			waypoint.clearPendingBlockIconResolution();
			com.wwaypoints.client.label.compose.LabelComposition composition = waypoint.getLabelComposition();
			if (composition == null && waypoint.getSourcePresetId() != null && !waypoint.getSourcePresetId().isBlank()) {
				composition = LabelCompositions.deepCopy(
					com.wwaypoints.client.label.preset.LabelPresetStore.getCompositionForPresetId(waypoint.getSourcePresetId())
				);
			}
			if (composition != null) {
				if (composition.icon == null) {
					composition.icon = new IconElement();
				}
				composition.icon.visible = true;
				composition.icon.source = IconElement.Source.BLOCK;
				composition.icon.iconId = iconId;
				composition.icon.customIconFile = "";
				waypoint.setLabelComposition(composition);
			}
			changed = true;
		}
		return changed;
	}

	public static boolean refreshRememberedDefaultBlockIcons(WaypointManager waypointManager, ModConfig config) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null) {
			return false;
		}
		long gameTime = mc.level.getGameTime();
		if (rememberedIconLevel.get() != mc.level) {
			rememberedIconLevel = new WeakReference<>(mc.level);
			nextRememberedIconRefreshTick = gameTime;
		}
		if (gameTime < nextRememberedIconRefreshTick) {
			return false;
		}
		nextRememberedIconRefreshTick = gameTime + REMEMBERED_ICON_REFRESH_INTERVAL_TICKS;
		return refreshRememberedDefaultBlockIcons(
			waypointManager,
			config,
			waypoint -> resolvedDefaultBlockIconId(waypoint, waypointManager)
		);
	}

	static boolean refreshRememberedDefaultBlockIcons(
		WaypointManager waypointManager,
		ModConfig config,
		Function<Waypoint, String> currentDefaultBlockIconResolver
	) {
		if (waypointManager == null || currentDefaultBlockIconResolver == null) {
			return false;
		}
		boolean changed = false;
		for (Waypoint waypoint : waypointManager.getInternal()) {
			if (!usesDefaultBlockIcon(waypoint, config)) {
				continue;
			}
			String iconId = currentDefaultBlockIconResolver.apply(waypoint);
			if (iconId == null || iconId.isBlank() || WaypointIcons.isDefaultBlockIcon(iconId)) {
				continue;
			}
			if (!iconId.equals(waypoint.getIconId()) || waypoint.hasPendingBlockIconResolution()) {
				waypoint.setIconId(iconId);
				waypoint.clearPendingBlockIconResolution();
				changed = true;
			}
		}
		return changed;
	}

	private static boolean usesDefaultBlockIcon(Waypoint waypoint, ModConfig config) {
		if (waypoint == null || waypoint.getType() == Waypoint.Type.FOLDER) {
			return false;
		}
		IconElement icon = WaypointLabelPresetService.effectiveIconElement(waypoint, config);
		return icon != null
			&& icon.visible
			&& icon.source == IconElement.Source.BLOCK
			&& WaypointIcons.isDefaultBlockIcon(icon.iconId);
	}

	private static String resolvedDefaultBlockIconId(Waypoint waypoint, WaypointManager waypointManager) {
		if (waypoint == null) {
			return null;
		}
		if (waypoint.getType() == Waypoint.Type.CLUMP) {
			return majorityClumpBlockIconId(waypoint, waypointManager);
		}
		return iconIdForWorldBlock(waypoint.getPosition());
	}

	private static String majorityClumpBlockIconId(Waypoint waypoint, WaypointManager waypointManager) {
		if (waypoint == null || waypoint.getType() != Waypoint.Type.CLUMP || waypointManager == null) {
			return null;
		}
		ClumpData data = waypointManager.getClumpData(waypoint.getId());
		if (data == null || data.getMembersByPos().isEmpty()) {
			return null;
		}
		java.util.HashMap<String, Integer> counts = new java.util.HashMap<>();
		String best = null;
		int bestCount = -1;
		for (ClumpData.Member member : data.getMembersByPos().values()) {
			if (member == null || member.pos() == null) {
				continue;
			}
			String iconId = iconIdForWorldBlockIgnoringAir(member.pos());
			if (iconId == null || iconId.isBlank()) {
				continue;
			}
			int count = counts.getOrDefault(iconId, 0) + 1;
			counts.put(iconId, count);
			if (count > bestCount) {
				best = iconId;
				bestCount = count;
			}
		}
		return best;
	}
}

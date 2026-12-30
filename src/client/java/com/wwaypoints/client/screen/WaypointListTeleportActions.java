package com.wwaypoints.client.screen;

import com.wwaypoints.client.Waypoint;
import com.wwaypoints.client.WaypointManager;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

final class WaypointListTeleportActions {
	private WaypointListTeleportActions() {
	}

	static boolean canTeleport(Minecraft minecraft) {
		if (minecraft == null || minecraft.player == null || minecraft.player.connection == null) {
			return false;
		}
		return WaypointListRules.canTeleportWithCurrentPlayer(minecraft.player);
	}

	static void teleport(Minecraft minecraft, Waypoint waypoint, DimensionOption targetDimension, WaypointManager manager) {
		if (waypoint == null || minecraft == null || minecraft.player == null || minecraft.player.connection == null) {
			return;
		}
		BlockPos pos = waypoint.getPosition();
		if (pos == null) return;
		String dimensionId = targetDimension != null ? targetDimension.dimensionId : null;

		if (waypoint.getType() == Waypoint.Type.CLUMP) {
			double[] avg = manager != null ? manager.clumpAverage(waypoint.getId()) : null;
			double x = avg != null ? (avg[0] + 0.5) : (pos.getX() + 0.5);
			double y = avg != null ? avg[1] : pos.getY();
			double z = avg != null ? (avg[2] + 0.5) : (pos.getZ() + 0.5);
			// Bump Y by +1 so the player doesn't end up inside the clump blocks.
			sendTeleport(minecraft, dimensionId, String.format(Locale.US, "tp %.3f %.3f %.3f", x, y + 1.0, z));
			return;
		}

		int x = pos.getX();
		int y = pos.getY() + 1;
		int z = pos.getZ();
		sendTeleport(minecraft, dimensionId, "tp " + x + " " + y + " " + z);
	}

	private static void sendTeleport(Minecraft minecraft, String dimensionId, String command) {
		//? if ornithe {
		/*// 1.8.9's /execute runs as an entity and no command crosses dimensions, so only same-dimension teleports work
		if (dimensionId != null && !dimensionId.isBlank() && !dimensionId.equals(com.wwaypoints.WaypointsClient.getActiveDimensionId())) {
			com.wwaypoints.client.compat.ClientMessageCompat.overlay(minecraft,
				net.minecraft.network.chat.Component.literal("Teleporting to another dimension isn't possible on this Minecraft version."));
			return;
		}
		minecraft.player.connection.sendCommand(command);
		*///?} else {
		if (dimensionId != null && !dimensionId.isBlank()) {
			command = "execute in " + dimensionId + " run " + command;
		}
		minecraft.player.connection.sendCommand(command);
		//?}
	}
}








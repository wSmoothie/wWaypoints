package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.core.BlockPos;
import com.wwaypoints.legacy.core.GlobalPos;
import net.minecraft.entity.living.player.PlayerEntity;

import java.util.Optional;

/**
 * The player's last death location on 1.8.9, which servers there don't send. Newer servers send it with the respawn,
 * so it is published the same way: noted when the player dies, and handed out once the respawned player exists. The
 * shared death-waypoint code relies on that order, because a waypoint placed where the dead player still stands is
 * removed as "arrived" straight away.
 */
public final class LegacyDeathTracker {
	private static PlayerEntity deadPlayer;
	private static GlobalPos pending;
	private static GlobalPos published;

	private LegacyDeathTracker() {
	}

	public static void tick(net.minecraft.client.Minecraft minecraft, ClientLevel level) {
		PlayerEntity player = minecraft.player;
		if (minecraft.world == null || level == null) {
			reset();
			return;
		}
		if (player == null) return;
		if (player.getHealth() <= 0.0F) {
			if (deadPlayer != player) {
				deadPlayer = player;
				pending = GlobalPos.of(level.dimension(), BlockPos.containing(player.x, player.y, player.z));
			}
		} else if (pending != null && player != deadPlayer) {
			published = pending;
			pending = null;
			deadPlayer = null;
		}
	}

	public static void reset() {
		deadPlayer = null;
		pending = null;
		published = null;
	}

	public static Optional<GlobalPos> lastDeathLocation() {
		return Optional.ofNullable(published);
	}
}

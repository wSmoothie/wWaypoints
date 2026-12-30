package com.wwaypoints.legacy.client;

import com.mojang.authlib.GameProfile;
import com.wwaypoints.legacy.core.BlockPos;
import com.wwaypoints.legacy.core.Direction;
import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.world.phys.Vec3;
import net.minecraft.entity.living.player.PlayerEntity;

import java.util.UUID;

/** 1.8.9 stand-in for Mojang's {@code Player}, over a 1.8.9 player entity. */
public class Player {
	protected final PlayerEntity player;

	public Player(PlayerEntity player) {
		this.player = player;
	}

	public PlayerEntity unwrap() {
		return player;
	}

	public double getX() {
		return player.x;
	}

	public double getY() {
		return player.y;
	}

	public double getZ() {
		return player.z;
	}

	public Vec3 position() {
		return new Vec3(player.x, player.y, player.z);
	}

	public BlockPos blockPosition() {
		return BlockPos.containing(player.x, player.y, player.z);
	}

	public double getEyeY() {
		return player.y + player.getEyeHeight();
	}

	public Vec3 getEyePosition() {
		return new Vec3(player.x, getEyeY(), player.z);
	}

	public Vec3 getEyePosition(float partialTick) {
		return Vec3.of(player.getEyePosition(partialTick));
	}

	public Vec3 getViewVector(float partialTick) {
		return Vec3.of(player.getRotationVector(partialTick));
	}

	public Vec3 getLookAngle() {
		return getViewVector(1.0F);
	}

	public float getYRot() {
		return player.yaw;
	}

	public float getXRot() {
		return player.pitch;
	}

	public Direction getDirection() {
		return switch (player.getHorizontalFacing()) {
			case NORTH -> Direction.NORTH;
			case SOUTH -> Direction.SOUTH;
			case WEST -> Direction.WEST;
			case EAST -> Direction.EAST;
			case UP -> Direction.UP;
			case DOWN -> Direction.DOWN;
		};
	}

	public UUID getUUID() {
		return player.getUuid();
	}

	public GameProfile getGameProfile() {
		return player.getGameProfile();
	}

	public Component getName() {
		return Component.literal(player.getName());
	}

	public com.wwaypoints.legacy.world.entity.Pose getPose() {
		return player.isSneaking() ? com.wwaypoints.legacy.world.entity.Pose.CROUCHING : com.wwaypoints.legacy.world.entity.Pose.STANDING;
	}

	/** 1.8.9 doesn't track where the player last died. */
	public java.util.Optional<com.wwaypoints.legacy.core.GlobalPos> getLastDeathLocation() {
		return LegacyDeathTracker.lastDeathLocation();
	}

	public boolean isDeadOrDying() {
		return player.getHealth() <= 0.0F;
	}

	public float getHealth() {
		return player.getHealth();
	}

	public boolean isAlive() {
		return player.isAlive();
	}

	public boolean onGround() {
		return player.onGround;
	}

	public com.wwaypoints.legacy.world.level.Level level() {
		return com.wwaypoints.legacy.client.Minecraft.getInstance().level;
	}

	public com.wwaypoints.legacy.world.item.ItemStack getMainHandItem() {
		return com.wwaypoints.legacy.world.item.ItemStack.of(player.getItemInHand());
	}

	/** No off hand before 1.9. */
	public com.wwaypoints.legacy.world.item.ItemStack getOffhandItem() {
		return com.wwaypoints.legacy.world.item.ItemStack.EMPTY;
	}

	public boolean isCreative() {
		return player.abilities.creativeMode;
	}

	public boolean isSpectator() {
		return player.isSpectator();
	}

	/** Command blocks and the like: creative players with op permission. */
	public boolean canUseGameMasterBlocks() {
		return isCreative() && hasPermissions(2);
	}

	/** 1.8.9 clients only know whether the player may use commands at all. */
	/**
	 * 1.8.9 servers don't tell the client its permission level (the client player only answers yes for level 0). With
	 * the integrated server the answer is asked of it; elsewhere creative or spectator mode stands in, which only ops can
	 * usually switch to, and a server that disagrees just refuses the command.
	 */
	public boolean hasPermissions(int level) {
		if (level <= 0) return true;
		net.minecraft.server.integrated.IntegratedServer server = net.minecraft.client.Minecraft.getInstance().getServer();
		if (server != null && server.getPlayerManager() != null) {
			try {
				// read from the client thread while the server thread may be changing its lists; a clash just falls through
				net.minecraft.server.entity.living.player.ServerPlayerEntity self = server.getPlayerManager().get(player.getUuid());
				if (self != null) return self.canUseCommand(level, "");
			} catch (RuntimeException ignored) {
			}
		}
		return isCreative() || isSpectator();
	}

	public boolean isInWater() {
		return player.isInWater();
	}

	public com.wwaypoints.legacy.world.phys.AABB getBoundingBox() {
		net.minecraft.util.math.Box box = player.getShape();
		return new com.wwaypoints.legacy.world.phys.AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
	}

	public boolean isShiftKeyDown() {
		return player.isSneaking();
	}

	public boolean isCrouching() {
		return player.isSneaking();
	}

	/** Shows a message in chat, or above the hotbar when {@code actionBar} is set. */
	public void displayClientMessage(Component message, boolean actionBar) {
		if (actionBar) {
			net.minecraft.client.Minecraft.getInstance().gui.setOverlayMessage(message.toLegacyString(), false);
		} else {
			player.addMessage(LegacyText.toLegacy(message));
		}
	}

	public void sendSystemMessage(Component message) {
		displayClientMessage(message, false);
	}

	public void playSound(com.wwaypoints.legacy.sounds.SoundEvent sound, float volume, float pitch) {
		playSound(sound.name(), volume, pitch);
	}

	public void playSound(String sound, float volume, float pitch) {
		player.playSound(sound, volume, pitch);
	}
}

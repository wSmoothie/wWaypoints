package com.wwaypoints.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class WaypointTargetingService {
	private static final double SNEAK_TARGET_RANGE_BLOCKS = 16.0;

	private WaypointTargetingService() {
	}

	public record InteractionPosition(BlockPos pos, boolean targeted) {
	}

	public static BlockPos standingWaypointPos(Player player) {
		if (player == null) {
			return BlockPos.ZERO;
		}
		if (!player.onGround()) {
			return player.blockPosition().below();
		}
		double y = player.getY();
		if (!Double.isFinite(y)) {
			return player.blockPosition().below();
		}
		ModConfig config = com.wwaypoints.WaypointsClient.getConfig();
		if (!player.isShiftKeyDown() && config != null && config.useBlockModel) {
			BlockPos support = StandingWaypointSupport.resolve(player);
			if (support != null) return support;
		}
		int yFloor = Mth.floor(y);
		double frac = y - (double) yFloor;
		int placeY = frac >= 0.5 ? yFloor : (yFloor - 1);
		return new BlockPos(Mth.floor(player.getX()), placeY, Mth.floor(player.getZ()));
	}

	public static InteractionPosition resolveInteractionPos(Minecraft client) {
		if (client == null || client.player == null) {
			return new InteractionPosition(null, false);
		}
		if (client.player.isShiftKeyDown()) {
			HitResult hit = raycastBlockOutline(client, SNEAK_TARGET_RANGE_BLOCKS);
			if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
				BlockPos target = ((BlockHitResult) hit).getBlockPos();
				BlockPos resolved = resolveQuickWaypointTargetPos(client, target, SNEAK_TARGET_RANGE_BLOCKS);
				if (resolved != null) {
					return new InteractionPosition(resolved, true);
				}
			}
		}
		return new InteractionPosition(standingWaypointPos(client.player), false);
	}

	public static long resolveQuickWaypointHoverPosLong(Minecraft client, boolean requireTargetWhenSneaking) {
		if (client == null || client.player == null || client.level == null) {
			return Long.MIN_VALUE;
		}

		boolean sneaking = client.player.isShiftKeyDown();
		if (sneaking) {
			HitResult hit = raycastBlockOutline(client, SNEAK_TARGET_RANGE_BLOCKS);
			if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
				BlockPos target = ((BlockHitResult) hit).getBlockPos();
				BlockPos resolved = resolveQuickWaypointTargetPos(client, target, SNEAK_TARGET_RANGE_BLOCKS);
				if (resolved != null) {
					return resolved.asLong();
				}
			}
			if (requireTargetWhenSneaking) {
				return Long.MIN_VALUE;
			}
		}

		return standingWaypointPos(client.player).asLong();
	}

	static BlockPos resolveFloatingRemovalPos(Minecraft client, WaypointManager manager,
		java.util.function.Predicate<Waypoint> inScope) {
		if (client == null || client.player == null || client.level == null || manager == null
			|| !client.player.isShiftKeyDown()) return null;
		Vec3 from = client.player.getEyePosition(1.0f);
		Vec3 to = from.add(client.player.getViewVector(1.0f).scale(SNEAK_TARGET_RANGE_BLOCKS));
		BlockHitResult hit = raycastBlockOutline(client, SNEAK_TARGET_RANGE_BLOCKS);
		if (hit.getType() == HitResult.Type.BLOCK && isFoliageBlock(client.level, hit.getBlockPos())) {
			hit = raycastBlockCollider(client, SNEAK_TARGET_RANGE_BLOCKS);
		}
		// Real blocks occlude floating targets, even if those blocks have no waypoint.
		if (hit.getType() == HitResult.Type.BLOCK) to = hit.getLocation();
		return FloatingWaypointRemoval.find(manager, from, to,
			pos -> client.level.getBlockState(pos).isAir(), inScope);
	}

	private static BlockPos resolveQuickWaypointTargetPos(Minecraft client, BlockPos targetedPos, double reach) {
		if (client == null || client.level == null || targetedPos == null) {
			return null;
		}
		if (!isFoliageBlock(client.level, targetedPos)) {
			return targetedPos;
		}

		BlockHitResult reclip = raycastBlockCollider(client, reach);
		if (reclip == null || reclip.getType() != HitResult.Type.BLOCK) {
			return null;
		}
		BlockPos pos = reclip.getBlockPos();
		if (pos == null) {
			return null;
		}
		if (isFoliageBlock(client.level, pos)) {
			return null;
		}
		return pos;
	}

	public static boolean isFoliageBlock(Level level, BlockPos pos) {
		if (level == null || pos == null) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		if (state == null || state.isAir()) {
			return false;
		}
		if (state.getFluidState() != null && !state.getFluidState().isEmpty()) {
			return false;
		}
		if (state.is(Blocks.SNOW)) {
			return false;
		}
		if (state.is(BlockTags.FLOWERS) || state.is(BlockTags.SMALL_FLOWERS)) {
			return true;
		}
		if (!state.canBeReplaced()) {
			return false;
		}
		return state.getCollisionShape(level, pos).isEmpty();
	}

	private static BlockHitResult raycastBlockOutline(Minecraft client, double reach) {
		if (client == null || client.player == null || client.level == null) {
			return null;
		}
		return raycastBlock(client, reach, ClipContext.Block.OUTLINE);
	}

	private static BlockHitResult raycastBlockCollider(Minecraft client, double reach) {
		if (client == null || client.player == null || client.level == null) {
			return null;
		}
		return raycastBlock(client, reach, ClipContext.Block.COLLIDER);
	}

	private static BlockHitResult raycastBlock(Minecraft client, double reach, ClipContext.Block blockMode) {
		Vec3 from = client.player.getEyePosition(1.0f);
		Vec3 dir = client.player.getViewVector(1.0f);
		Vec3 to = from.add(dir.x * reach, dir.y * reach, dir.z * reach);
		ClipContext ctx = new ClipContext(from, to, blockMode, ClipContext.Fluid.NONE, client.player);
		return client.level.clip(ctx);
	}
}

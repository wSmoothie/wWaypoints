package com.wwaypoints.legacy.world.phys;

import com.wwaypoints.legacy.core.BlockPos;
import com.wwaypoints.legacy.core.Direction;

/** 1.8.9 stand-in for Mojang's {@code BlockHitResult}. */
public class BlockHitResult extends HitResult {
	private final Direction direction;
	private final BlockPos blockPos;
	private final boolean inside;

	public BlockHitResult(Vec3 location, Direction direction, BlockPos blockPos, boolean inside) {
		super(location, Type.BLOCK);
		this.direction = direction;
		this.blockPos = blockPos;
		this.inside = inside;
	}

	public BlockPos getBlockPos() {
		return blockPos;
	}

	public Direction getDirection() {
		return direction;
	}

	public boolean isInside() {
		return inside;
	}
}

package com.wwaypoints.legacy.core;

import com.wwaypoints.legacy.world.level.Level;

/** 1.8.9 stand-in for Mojang's {@code GlobalPos}: a block position in a dimension. */
public record GlobalPos(Level.DimensionKey dimension, BlockPos pos) {
	public static GlobalPos of(Level.DimensionKey dimension, BlockPos pos) {
		return new GlobalPos(dimension, pos);
	}
}

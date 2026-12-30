package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code StainedGlassBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class StainedGlassBlock extends HalfTransparentBlock {
	StainedGlassBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

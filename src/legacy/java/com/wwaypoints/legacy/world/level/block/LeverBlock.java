package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code LeverBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class LeverBlock extends FaceAttachedHorizontalDirectionalBlock {
	LeverBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code FenceGateBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class FenceGateBlock extends Block {
	FenceGateBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

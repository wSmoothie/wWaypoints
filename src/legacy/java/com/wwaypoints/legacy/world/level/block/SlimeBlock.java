package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code SlimeBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class SlimeBlock extends HalfTransparentBlock {
	SlimeBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

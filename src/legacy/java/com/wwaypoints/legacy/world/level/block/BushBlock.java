package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code BushBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class BushBlock extends Block {
	BushBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

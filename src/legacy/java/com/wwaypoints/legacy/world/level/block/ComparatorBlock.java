package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code ComparatorBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class ComparatorBlock extends Block {
	ComparatorBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

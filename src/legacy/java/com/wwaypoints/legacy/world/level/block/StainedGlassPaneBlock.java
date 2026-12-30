package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code StainedGlassPaneBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class StainedGlassPaneBlock extends Block {
	StainedGlassPaneBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

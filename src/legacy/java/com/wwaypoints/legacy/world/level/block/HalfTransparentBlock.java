package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code HalfTransparentBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class HalfTransparentBlock extends Block {
	protected HalfTransparentBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code RepeaterBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class RepeaterBlock extends Block {
	RepeaterBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

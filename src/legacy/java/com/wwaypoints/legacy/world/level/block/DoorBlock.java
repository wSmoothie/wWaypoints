package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code DoorBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class DoorBlock extends Block {
	DoorBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

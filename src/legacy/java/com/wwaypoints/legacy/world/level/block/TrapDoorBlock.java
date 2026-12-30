package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code TrapDoorBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class TrapDoorBlock extends Block {
	TrapDoorBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

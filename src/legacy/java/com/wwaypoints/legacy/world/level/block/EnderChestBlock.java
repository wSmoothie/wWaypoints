package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code EnderChestBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class EnderChestBlock extends Block {
	EnderChestBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

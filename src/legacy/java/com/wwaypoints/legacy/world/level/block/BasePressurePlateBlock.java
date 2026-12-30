package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code BasePressurePlateBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class BasePressurePlateBlock extends Block {
	BasePressurePlateBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

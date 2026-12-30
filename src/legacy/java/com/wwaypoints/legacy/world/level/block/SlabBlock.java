package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code SlabBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class SlabBlock extends Block {
	/** 1.8.9 has no waterlogging; always false. */
	public static final com.wwaypoints.legacy.world.level.block.state.properties.Property<Boolean> WATERLOGGED =
		com.wwaypoints.legacy.world.level.block.state.properties.Property.WATERLOGGED;

	SlabBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

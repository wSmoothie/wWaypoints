package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code SnowLayerBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class SnowLayerBlock extends Block {
	public static final com.wwaypoints.legacy.world.level.block.state.properties.Property<Integer> LAYERS =
		com.wwaypoints.legacy.world.level.block.state.properties.Property.LAYERS;

	SnowLayerBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

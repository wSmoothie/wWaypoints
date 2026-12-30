package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code FaceAttachedHorizontalDirectionalBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class FaceAttachedHorizontalDirectionalBlock extends Block {
	public static final com.wwaypoints.legacy.world.level.block.state.properties.Property<com.wwaypoints.legacy.world.level.block.state.properties.AttachFace> FACE =
		com.wwaypoints.legacy.world.level.block.state.properties.Property.FACE;

	protected FaceAttachedHorizontalDirectionalBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

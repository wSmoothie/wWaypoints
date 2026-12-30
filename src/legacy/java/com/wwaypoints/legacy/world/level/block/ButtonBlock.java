package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code ButtonBlock}, so {@code instanceof} checks on wrapped blocks work. */
public class ButtonBlock extends FaceAttachedHorizontalDirectionalBlock {
	ButtonBlock(net.minecraft.block.Block block) {
		super(block);
	}
}

package com.wwaypoints.legacy.world.level.block;

/** 1.8.9 stand-in for Mojang's {@code Blocks}: the ones wWaypoints names. Mojang's {@code SNOW} is the snow layer. */
public final class Blocks {
	public static final Block AIR = Block.of(net.minecraft.block.Blocks.AIR);
	public static final Block SNOW = Block.of(net.minecraft.block.Blocks.SNOW_LAYER);
	public static final Block SNOW_BLOCK = Block.of(net.minecraft.block.Blocks.SNOW);
	public static final Block WATER = Block.of(net.minecraft.block.Blocks.WATER);
	public static final Block LAVA = Block.of(net.minecraft.block.Blocks.LAVA);

	private Blocks() {
	}
}

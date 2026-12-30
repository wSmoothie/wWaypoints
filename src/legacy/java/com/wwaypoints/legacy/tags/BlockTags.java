package com.wwaypoints.legacy.tags;

/** 1.8.9 stand-in for Mojang's {@code BlockTags}: tags are tests on 1.8.9 block classes. */
public final class BlockTags {
	/** 1.8.9 flowers: the yellow and red flower blocks (and double plants such as sunflowers). */
	public static final TagKey FLOWERS = new TagKey("flowers", block -> block instanceof net.minecraft.block.FlowerBlock
		|| block instanceof net.minecraft.block.DoublePlantBlock);
	public static final TagKey SMALL_FLOWERS = new TagKey("small_flowers", block -> block instanceof net.minecraft.block.FlowerBlock);

	private BlockTags() {
	}
}

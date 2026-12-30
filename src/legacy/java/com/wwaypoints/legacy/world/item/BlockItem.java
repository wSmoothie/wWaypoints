package com.wwaypoints.legacy.world.item;

/** 1.8.9 stand-in for Mojang's {@code BlockItem}: an item that places a block. */
public class BlockItem extends Item {
	BlockItem(net.minecraft.item.BlockItem item, int meta) {
		super(item, meta);
	}

	public net.minecraft.block.Block getLegacyBlock() {
		return ((net.minecraft.item.BlockItem) unwrap()).getBlock();
	}
}

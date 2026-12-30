package com.wwaypoints.legacy.tags;

import java.util.function.Predicate;

/** 1.8.9 stand-in for Mojang's block {@code TagKey}: a named test on 1.8.9 blocks. */
public final class TagKey {
	private final String name;
	private final Predicate<net.minecraft.block.Block> test;

	TagKey(String name, Predicate<net.minecraft.block.Block> test) {
		this.name = name;
		this.test = test;
	}

	public boolean contains(net.minecraft.block.Block block) {
		return block != null && test.test(block);
	}

	@Override
	public String toString() {
		return "#minecraft:" + name;
	}
}

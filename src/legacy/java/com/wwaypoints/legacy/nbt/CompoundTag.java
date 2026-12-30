package com.wwaypoints.legacy.nbt;

import net.minecraft.nbt.NbtCompound;

/** 1.8.9 stand-in for Mojang's {@code CompoundTag}, over 1.8.9's compound tag (same type ids). */
public final class CompoundTag {
	private final NbtCompound tag;

	public CompoundTag() {
		this(new NbtCompound());
	}

	public CompoundTag(NbtCompound tag) {
		this.tag = tag;
	}

	public NbtCompound unwrap() {
		return tag;
	}

	public boolean isEmpty() {
		return tag.isEmpty();
	}

	public boolean contains(String key) {
		return tag.contains(key);
	}

	public boolean contains(String key, int type) {
		return tag.contains(key, type);
	}

	public CompoundTag getCompound(String key) {
		return new CompoundTag(tag.getCompound(key));
	}

	public String getString(String key) {
		return tag.getString(key);
	}

	public int getInt(String key) {
		return tag.getInt(key);
	}

	public void putString(String key, String value) {
		tag.putString(key, value);
	}

	public void putInt(String key, int value) {
		tag.putInt(key, value);
	}

	public java.util.Set<String> getAllKeys() {
		return tag.getKeys();
	}
}

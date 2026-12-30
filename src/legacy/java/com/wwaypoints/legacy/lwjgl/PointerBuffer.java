package com.wwaypoints.legacy.lwjgl;

import com.wwaypoints.legacy.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.List;

/** Stand-in for LWJGL 3's {@code PointerBuffer} on 1.8.9: a list of strings put in by handle. */
public final class PointerBuffer {
	private final List<String> values = new ArrayList<>();
	private final int capacity;

	public PointerBuffer(int capacity) {
		this.capacity = capacity;
	}

	public PointerBuffer put(long address) {
		if (values.size() < capacity) {
			String value = MemoryUtil.take(address);
			if (value != null) values.add(value);
		}
		return this;
	}

	public PointerBuffer flip() {
		return this;
	}

	public int remaining() {
		return values.size();
	}

	public List<String> strings() {
		return values;
	}
}

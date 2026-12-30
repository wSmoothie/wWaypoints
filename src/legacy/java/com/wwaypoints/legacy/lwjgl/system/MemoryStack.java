package com.wwaypoints.legacy.lwjgl.system;

import com.wwaypoints.legacy.lwjgl.PointerBuffer;

/**
 * Stand-in for LWJGL 3's {@code MemoryStack} on 1.8.9 (LWJGL 2): just enough to build the filter list the file
 * dialogs take. "Native strings" are Java strings registered under a handle ({@link MemoryUtil#memAddress}).
 */
public final class MemoryStack implements AutoCloseable {
	private MemoryStack() {
	}

	public static MemoryStack stackPush() {
		return new MemoryStack();
	}

	public PointerBuffer mallocPointer(int size) {
		return new PointerBuffer(size);
	}

	public MemoryUtil.NativeString UTF8(CharSequence text) {
		return new MemoryUtil.NativeString(text.toString());
	}

	public MemoryUtil.NativeString UTF8(CharSequence text, boolean nullTerminated) {
		return UTF8(text);
	}

	public void pop() {
	}

	@Override
	public void close() {
	}
}

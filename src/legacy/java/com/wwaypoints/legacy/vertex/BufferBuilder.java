package com.wwaypoints.legacy.vertex;

/**
 * 1.8.9 stand-in for Mojang's {@code BufferBuilder} as wWaypoints uses it: the backing store handed to
 * {@link MultiBufferSource#immediate}. Vertices live in the buffer source itself, so this only carries a size hint.
 */
public final class BufferBuilder {
	private final int capacity;

	public BufferBuilder(int capacity) {
		this.capacity = capacity;
	}

	public int capacity() {
		return capacity;
	}

	public void clear() {
	}

	public void discard() {
	}
}

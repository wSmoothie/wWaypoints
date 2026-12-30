package com.wwaypoints.legacy.lwjgl.system;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Stand-in for LWJGL 3's {@code MemoryUtil} on 1.8.9: "addresses" are handles to Java strings. */
public final class MemoryUtil {
	private static final AtomicLong NEXT = new AtomicLong(1);
	private static final Map<Long, String> STRINGS = new ConcurrentHashMap<>();

	private MemoryUtil() {
	}

	public static long memAddress(NativeString text) {
		return text.address;
	}

	/** The string behind a handle; forgets it, since each is read once. */
	public static String take(long address) {
		return STRINGS.remove(address);
	}

	/** A string "in native memory". */
	public static final class NativeString {
		final long address;

		NativeString(String text) {
			this.address = NEXT.getAndIncrement();
			STRINGS.put(address, text);
		}
	}
}

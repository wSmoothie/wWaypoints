package com.wwaypoints.legacy.util;

import com.wwaypoints.legacy.network.chat.Style;

/** 1.8.9 stand-in for Mojang's {@code FormattedCharSink}. */
@FunctionalInterface
public interface FormattedCharSink {
	boolean accept(int index, Style style, int codePoint);
}

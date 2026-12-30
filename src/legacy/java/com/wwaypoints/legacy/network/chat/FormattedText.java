package com.wwaypoints.legacy.network.chat;

/** 1.8.9 stand-in for Mojang's {@code FormattedText}: plain text that may contain {@code §} codes. */
public interface FormattedText {
	String getString();

	static FormattedText of(String text) {
		return () -> text;
	}
}

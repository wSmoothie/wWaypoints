package com.wwaypoints.legacy.network.chat;

import com.wwaypoints.legacy.util.FormattedCharSequence;

import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * 1.8.9 stand-in for Mojang's {@code net.minecraft.network.chat.Component}: a tree of literal or translated text with
 * styles. {@link #forEachRun} walks it as styled runs, which is how the 1.8.9 drawing code turns it into font-renderer calls.
 */
public interface Component {
	ComponentContents getContents();

	Style getStyle();

	List<Component> getSiblings();

	static MutableComponent literal(String text) {
		return MutableComponent.create(new ComponentContents.Literal(text == null ? "" : text));
	}

	static MutableComponent empty() {
		return literal("");
	}

	static MutableComponent translatable(String key, Object... args) {
		return MutableComponent.create(new com.wwaypoints.legacy.network.chat.contents.TranslatableContents(key, null, args));
	}

	static MutableComponent translatableWithFallback(String key, String fallback, Object... args) {
		return MutableComponent.create(new com.wwaypoints.legacy.network.chat.contents.TranslatableContents(key, fallback, args));
	}

	static Component nullToEmpty(String text) {
		return text == null ? empty() : literal(text);
	}

	/** The plain text, without styles. */
	default String getString() {
		StringBuilder out = new StringBuilder();
		forEachRun((style, text) -> out.append(text), Style.EMPTY);
		return out.toString();
	}

	default String getString(int maxLength) {
		String text = getString();
		return text.length() <= maxLength ? text : text.substring(0, maxLength);
	}

	/** Walks the text as runs, each with its style resolved against the parents'. */
	default void forEachRun(BiConsumer<Style, String> visitor, Style parent) {
		Style style = getStyle().applyTo(parent);
		getContents().visit(visitor, style);
		for (Component sibling : getSiblings()) sibling.forEachRun(visitor, style);
	}

	/** Same as {@link #visit}, stopping when the visitor returns a value. */
	default <T> Optional<T> visit(StyledVisitor<T> visitor, Style parent) {
		Object[] found = new Object[1];
		forEachRun((style, text) -> {
			if (found[0] == null) found[0] = visitor.accept(style, text).orElse(null);
		}, parent);
		@SuppressWarnings("unchecked")
		T result = (T) found[0];
		return Optional.ofNullable(result);
	}

	/** The text with {@code §} codes, for the 1.8.9 font renderer. Colours outside the 16 named ones are approximated. */
	default String toLegacyString() {
		StringBuilder out = new StringBuilder();
		forEachRun((style, text) -> {
			if (text.isEmpty()) return;
			out.append(com.wwaypoints.legacy.ChatFormatting.RESET).append(style.legacyCodes()).append(text);
		}, Style.EMPTY);
		return out.toString();
	}

	default MutableComponent copy() {
		MutableComponent copy = MutableComponent.create(getContents()).setStyle(getStyle());
		for (Component sibling : getSiblings()) copy.append(sibling.copy());
		return copy;
	}

	default MutableComponent plainCopy() {
		return MutableComponent.create(getContents());
	}

	default FormattedCharSequence getVisualOrderText() {
		return FormattedCharSequence.of(this);
	}

	@FunctionalInterface
	interface StyledVisitor<T> {
		Optional<T> accept(Style style, String text);
	}
}

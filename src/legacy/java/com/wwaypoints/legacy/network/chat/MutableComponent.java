package com.wwaypoints.legacy.network.chat;

import com.wwaypoints.legacy.ChatFormatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

/** 1.8.9 stand-in for Mojang's {@code MutableComponent}. */
public final class MutableComponent implements Component {
	private final ComponentContents contents;
	private final List<Component> siblings = new ArrayList<>();
	private Style style = Style.EMPTY;

	private MutableComponent(ComponentContents contents) {
		this.contents = contents;
	}

	public static MutableComponent create(ComponentContents contents) {
		return new MutableComponent(contents);
	}

	@Override
	public ComponentContents getContents() {
		return contents;
	}

	@Override
	public Style getStyle() {
		return style;
	}

	@Override
	public List<Component> getSiblings() {
		return siblings;
	}

	public MutableComponent setStyle(Style style) {
		this.style = style;
		return this;
	}

	public MutableComponent append(Component component) {
		siblings.add(component);
		return this;
	}

	public MutableComponent append(String text) {
		return append(Component.literal(text));
	}

	public MutableComponent withStyle(Style style) {
		this.style = style.applyTo(this.style);
		return this;
	}

	public MutableComponent withStyle(UnaryOperator<Style> change) {
		this.style = change.apply(this.style);
		return this;
	}

	public MutableComponent withStyle(ChatFormatting... formattings) {
		this.style = this.style.applyFormats(formattings);
		return this;
	}

	public MutableComponent withStyle(ChatFormatting formatting) {
		this.style = this.style.applyFormat(formatting);
		return this;
	}

	public MutableComponent withColor(int rgb) {
		this.style = this.style.withColor(rgb);
		return this;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof MutableComponent component)) return false;
		return contents.equals(component.contents) && style.equals(component.style) && siblings.equals(component.siblings);
	}

	@Override
	public int hashCode() {
		return Objects.hash(contents, style, siblings);
	}

	@Override
	public String toString() {
		return getString();
	}
}

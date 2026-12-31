package com.wwaypoints.legacy.network.chat;

import com.wwaypoints.legacy.ChatFormatting;

import java.util.Objects;

/** 1.8.9 stand-in for Mojang's immutable text {@code Style}. Null fields mean "inherit". */
public final class Style {
	public static final Style EMPTY = new Style(null, null, null, null, null, null, null, null, null);

	private final TextColor color;
	private final Boolean bold;
	private final Boolean italic;
	private final Boolean underlined;
	private final Boolean strikethrough;
	private final Boolean obfuscated;
	private final ClickEvent clickEvent;
	private final HoverEvent hoverEvent;
	/** What shift-clicking the text types into the chat box. */
	private final String insertion;

	private Style(TextColor color, Boolean bold, Boolean italic, Boolean underlined, Boolean strikethrough, Boolean obfuscated,
		ClickEvent clickEvent, HoverEvent hoverEvent, String insertion) {
		this.color = color;
		this.bold = bold;
		this.italic = italic;
		this.underlined = underlined;
		this.strikethrough = strikethrough;
		this.obfuscated = obfuscated;
		this.clickEvent = clickEvent;
		this.hoverEvent = hoverEvent;
		this.insertion = insertion;
	}

	public TextColor getColor() {
		return color;
	}

	public boolean isBold() {
		return bold == Boolean.TRUE;
	}

	public boolean isItalic() {
		return italic == Boolean.TRUE;
	}

	public boolean isUnderlined() {
		return underlined == Boolean.TRUE;
	}

	public boolean isStrikethrough() {
		return strikethrough == Boolean.TRUE;
	}

	public boolean isObfuscated() {
		return obfuscated == Boolean.TRUE;
	}

	public ClickEvent getClickEvent() {
		return clickEvent;
	}

	public HoverEvent getHoverEvent() {
		return hoverEvent;
	}

	public boolean isEmpty() {
		return this.equals(EMPTY);
	}

	public Style withColor(TextColor color) {
		return new Style(color, bold, italic, underlined, strikethrough, obfuscated, clickEvent, hoverEvent, insertion);
	}

	public Style withColor(ChatFormatting formatting) {
		return withColor(formatting == null ? null : TextColor.fromLegacyFormat(formatting));
	}

	public Style withColor(int rgb) {
		return withColor(TextColor.fromRgb(rgb));
	}

	public Style withBold(Boolean value) {
		return new Style(color, value, italic, underlined, strikethrough, obfuscated, clickEvent, hoverEvent, insertion);
	}

	public Style withItalic(Boolean value) {
		return new Style(color, bold, value, underlined, strikethrough, obfuscated, clickEvent, hoverEvent, insertion);
	}

	public Style withUnderlined(Boolean value) {
		return new Style(color, bold, italic, value, strikethrough, obfuscated, clickEvent, hoverEvent, insertion);
	}

	public Style withStrikethrough(Boolean value) {
		return new Style(color, bold, italic, underlined, value, obfuscated, clickEvent, hoverEvent, insertion);
	}

	public Style withObfuscated(Boolean value) {
		return new Style(color, bold, italic, underlined, strikethrough, value, clickEvent, hoverEvent, insertion);
	}

	public Style withClickEvent(ClickEvent event) {
		return new Style(color, bold, italic, underlined, strikethrough, obfuscated, event, hoverEvent, insertion);
	}

	public Style withHoverEvent(HoverEvent event) {
		return new Style(color, bold, italic, underlined, strikethrough, obfuscated, clickEvent, event, insertion);
	}

	public String getInsertion() {
		return insertion;
	}

	public Style withInsertion(String text) {
		return new Style(color, bold, italic, underlined, strikethrough, obfuscated, clickEvent, hoverEvent, text);
	}

	public Style applyFormat(ChatFormatting formatting) {
		return switch (formatting) {
			case BOLD -> withBold(true);
			case ITALIC -> withItalic(true);
			case UNDERLINE -> withUnderlined(true);
			case STRIKETHROUGH -> withStrikethrough(true);
			case OBFUSCATED -> withObfuscated(true);
			case RESET -> EMPTY;
			default -> withColor(formatting);
		};
	}

	public Style applyFormats(ChatFormatting... formattings) {
		Style style = this;
		for (ChatFormatting formatting : formattings) style = style.applyFormat(formatting);
		return style;
	}

	/** This style with anything it leaves unset taken from {@code parent}. */
	public Style applyTo(Style parent) {
		if (this == EMPTY) return parent;
		if (parent == EMPTY) return this;
		return new Style(color != null ? color : parent.color, bold != null ? bold : parent.bold, italic != null ? italic : parent.italic,
			underlined != null ? underlined : parent.underlined, strikethrough != null ? strikethrough : parent.strikethrough,
			obfuscated != null ? obfuscated : parent.obfuscated, clickEvent != null ? clickEvent : parent.clickEvent,
			hoverEvent != null ? hoverEvent : parent.hoverEvent, insertion != null ? insertion : parent.insertion);
	}

	/** The {@code §} codes that select this style after a reset, for the 1.8.9 font renderer. */
	public String legacyCodes() {
		StringBuilder codes = new StringBuilder();
		if (color != null) codes.append(nearestFormatting(color.getValue()));
		if (isObfuscated()) codes.append(ChatFormatting.OBFUSCATED);
		if (isBold()) codes.append(ChatFormatting.BOLD);
		if (isStrikethrough()) codes.append(ChatFormatting.STRIKETHROUGH);
		if (isUnderlined()) codes.append(ChatFormatting.UNDERLINE);
		if (isItalic()) codes.append(ChatFormatting.ITALIC);
		return codes.toString();
	}

	/** The named colour closest to {@code rgb}; 1.8.9 text has no other colours. */
	public static ChatFormatting nearestFormatting(int rgb) {
		ChatFormatting best = ChatFormatting.WHITE;
		long bestDistance = Long.MAX_VALUE;
		for (ChatFormatting formatting : ChatFormatting.values()) {
			Integer candidate = formatting.getColor();
			if (candidate == null) continue;
			long dr = ((rgb >> 16) & 0xFF) - ((candidate >> 16) & 0xFF);
			long dg = ((rgb >> 8) & 0xFF) - ((candidate >> 8) & 0xFF);
			long db = (rgb & 0xFF) - (candidate & 0xFF);
			long distance = dr * dr + dg * dg + db * db;
			if (distance < bestDistance) {
				bestDistance = distance;
				best = formatting;
			}
		}
		return best;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof Style style)) return false;
		return Objects.equals(color, style.color) && Objects.equals(bold, style.bold) && Objects.equals(italic, style.italic)
			&& Objects.equals(underlined, style.underlined) && Objects.equals(strikethrough, style.strikethrough)
			&& Objects.equals(obfuscated, style.obfuscated) && Objects.equals(clickEvent, style.clickEvent)
			&& Objects.equals(hoverEvent, style.hoverEvent) && Objects.equals(insertion, style.insertion);
	}

	@Override
	public int hashCode() {
		return Objects.hash(color, bold, italic, underlined, strikethrough, obfuscated, clickEvent, hoverEvent, insertion);
	}
}

package com.wwaypoints.legacy.gui;

import com.wwaypoints.legacy.ChatFormatting;
import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.network.chat.Style;
import com.wwaypoints.legacy.util.FormattedCharSequence;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.platform.GlStateManager;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.8.9 stand-in for Mojang's {@code Font}, over the game's {@link TextRenderer}. Styled text is drawn as runs: each run
 * passes its colour as the draw colour (so any RGB works, not only the 16 named ones) and its bold/italic/underline as
 * {@code §} codes.
 */
public final class Font {
	public final int lineHeight;
	private final TextRenderer renderer;

	public Font(TextRenderer renderer) {
		this.renderer = renderer;
		this.lineHeight = renderer.fontHeight;
	}

	public TextRenderer unwrap() {
		return renderer;
	}

	public int width(String text) {
		return text == null ? 0 : measure(text);
	}

	public int width(Component text) {
		return text == null ? 0 : width(text.getVisualOrderText());
	}

	public int width(FormattedCharSequence text) {
		int[] width = {0};
		forEachRun(text, (style, run) -> width[0] += measure(formatCodes(style) + run));
		return width[0];
	}

	/** The longest start of {@code text} that fits in {@code maxWidth}. */
	public String plainSubstrByWidth(String text, int maxWidth) {
		return text == null ? "" : trim(text, maxWidth, false);
	}

	public String plainSubstrByWidth(String text, int maxWidth, boolean fromEnd) {
		return text == null ? "" : trim(text, maxWidth, fromEnd);
	}

	/** Word-wraps styled text to lines no wider than {@code maxWidth}. */
	public List<FormattedCharSequence> split(Component text, int maxWidth) {
		List<FormattedCharSequence> lines = new ArrayList<>();
		List<FormattedCharSequence> line = new ArrayList<>();
		int[] lineWidth = {0};
		text.forEachRun((style, run) -> {
			String rest = run;
			while (!rest.isEmpty()) {
				int newline = rest.indexOf('\n');
				String piece = newline >= 0 ? rest.substring(0, newline) : rest;
				String codes = formatCodes(style);
				while (!piece.isEmpty()) {
					int room = Math.max(0, maxWidth - lineWidth[0]);
					String trimmed = trim(codes + piece, room, false);
					String fits = trimmed.length() > codes.length() ? trimmed.substring(codes.length()) : "";
					// a line may end right before a space
					if (fits.length() < piece.length() && (fits.isEmpty() || piece.charAt(fits.length()) != ' ')) {
						int space = fits.lastIndexOf(' ');
						if (space > 0) fits = fits.substring(0, space + 1);
						else if (lineWidth[0] > 0) fits = "";
						else if (fits.isEmpty()) fits = piece.substring(0, 1);
					}
					if (!fits.isEmpty()) {
						line.add(FormattedCharSequence.forward(fits, style));
						lineWidth[0] += measure(codes + fits);
						piece = piece.substring(fits.length());
					}
					if (!piece.isEmpty()) {
						lines.add(FormattedCharSequence.composite(new ArrayList<>(line)));
						line.clear();
						lineWidth[0] = 0;
						piece = piece.stripLeading();
					}
				}
				if (newline < 0) break;
				lines.add(FormattedCharSequence.composite(new ArrayList<>(line)));
				line.clear();
				lineWidth[0] = 0;
				rest = rest.substring(newline + 1);
			}
		}, Style.EMPTY);
		lines.add(FormattedCharSequence.composite(new ArrayList<>(line)));
		return lines;
	}

	public Splitter getSplitter() {
		return new Splitter();
	}

	/** Mojang's {@code StringSplitter}, over {@link #split}. */
	public final class Splitter {
		public List<com.wwaypoints.legacy.network.chat.FormattedText> splitLines(Component text, int maxWidth, Style style) {
			List<com.wwaypoints.legacy.network.chat.FormattedText> lines = new ArrayList<>();
			for (FormattedCharSequence line : split(text, maxWidth)) {
				String plain = line.plainText();
				lines.add(() -> plain);
			}
			return lines;
		}
	}

	/** Draws and returns the x after the text, like Mojang's. */
	int draw(String text, float x, float y, int argb, boolean shadow) {
		if (text == null || text.isEmpty() || invisible(argb)) return (int) x;
		boolean translucent = beginTranslucent(argb);
		try {
			return drawPieces(text, x, y, opaque(argb), shadow);
		} finally {
			if (translucent) GlStateManager.disableBlend();
		}
	}

	int draw(FormattedCharSequence text, float x, float y, int argb, boolean shadow) {
		if (invisible(argb)) return (int) x;
		float[] cursor = {x};
		boolean translucent = beginTranslucent(argb);
		try {
			forEachRun(text, (style, run) -> {
				int color = style.getColor() != null ? (argb & 0xFF000000) | style.getColor().getValue() : argb;
				String drawn = formatCodes(style) + run;
				drawPieces(drawn, cursor[0], y, opaque(color), shadow);
				cursor[0] += measure(drawn);
			});
		} finally {
			if (translucent) GlStateManager.disableBlend();
		}
		return (int) cursor[0];
	}

	private interface Piece {
		/** {@code symbol} is 0 for ordinary text. */
		void accept(String text, char symbol);
	}

	/** Splits off the symbols {@link SymbolGlyphs} draws; the {@code §} codes before one still apply after it. */
	private static void forEachPiece(String text, Piece piece) {
		StringBuilder plain = new StringBuilder();
		StringBuilder codes = new StringBuilder();
		for (int i = 0; i < text.length(); i++) {
			char character = text.charAt(i);
			if (SymbolGlyphs.isSymbol(character)) {
				if (plain.length() > codes.length()) piece.accept(plain.toString(), (char) 0);
				piece.accept(null, character);
				plain.setLength(0);
				plain.append(codes);
			} else {
				plain.append(SymbolGlyphs.plain(character));
				if (character == '\u00A7' && i + 1 < text.length()) {
					plain.append(text.charAt(i + 1));
					codes.append(character).append(text.charAt(++i));
				}
			}
		}
		if (plain.length() > 0) piece.accept(plain.toString(), (char) 0);
	}

	private int measure(String text) {
		if (!SymbolGlyphs.needsHelp(text)) return renderer.getWidth(text);
		int[] width = {0};
		forEachPiece(text, (plain, symbol) -> width[0] += symbol == 0 ? renderer.getWidth(plain) : SymbolGlyphs.advance(symbol));
		return width[0];
	}

	private String trim(String text, int maxWidth, boolean fromEnd) {
		if (!SymbolGlyphs.needsHelp(text)) return renderer.trim(text, maxWidth, fromEnd);
		int length = text.length();
		while (length > 0 && measure(fromEnd ? text.substring(text.length() - length) : text.substring(0, length)) > maxWidth) length--;
		return fromEnd ? text.substring(text.length() - length) : text.substring(0, length);
	}

	private int drawPieces(String text, float x, float y, int argb, boolean shadow) {
		if (!SymbolGlyphs.needsHelp(text)) return renderer.draw(text, x, y, argb, shadow);
		float[] cursor = {x};
		forEachPiece(text, (plain, symbol) -> {
			if (symbol == 0) {
				renderer.draw(plain, cursor[0], y, argb, shadow);
				cursor[0] += renderer.getWidth(plain);
			} else {
				SymbolGlyphs.draw(symbol, cursor[0], y, argb, shadow);
				cursor[0] += SymbolGlyphs.advance(symbol);
			}
		});
		return (int) cursor[0];
	}

	// 1.8.9's renderer passes the colour's alpha to GL but leaves blending to the caller, so translucent text drew
	// opaque wherever blending happened to be off; newer versions always blend text. It leaves the same state as a GUI
	// fill, since asking GL for the old state on every string stalls the driver.
	private static boolean beginTranslucent(int argb) {
		if ((opaque(argb) >>> 24) >= 0xFF) return false;
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		return true;
	}

	/** 1.8.9 draws nearly invisible text solid, which would flash at the start of a fade; newer versions draw nothing. */
	private static boolean invisible(int argb) {
		return (argb & 0xFC000000) == 0;
	}

	private static int opaque(int argb) {
		return (argb & 0xFC000000) == 0 ? argb | 0xFF000000 : argb;
	}

	private static String formatCodes(Style style) {
		StringBuilder codes = new StringBuilder();
		if (style.isObfuscated()) codes.append(ChatFormatting.OBFUSCATED);
		if (style.isBold()) codes.append(ChatFormatting.BOLD);
		if (style.isStrikethrough()) codes.append(ChatFormatting.STRIKETHROUGH);
		if (style.isUnderlined()) codes.append(ChatFormatting.UNDERLINE);
		if (style.isItalic()) codes.append(ChatFormatting.ITALIC);
		return codes.toString();
	}

	/** Groups a character sequence into runs of the same style. */
	private static void forEachRun(FormattedCharSequence text, java.util.function.BiConsumer<Style, String> consumer) {
		StringBuilder run = new StringBuilder();
		Style[] current = {null};
		text.accept((index, style, codePoint) -> {
			if (current[0] != null && !current[0].equals(style)) {
				consumer.accept(current[0], run.toString());
				run.setLength(0);
			}
			current[0] = style;
			run.appendCodePoint(codePoint);
			return true;
		});
		if (current[0] != null) consumer.accept(current[0], run.toString());
	}
}

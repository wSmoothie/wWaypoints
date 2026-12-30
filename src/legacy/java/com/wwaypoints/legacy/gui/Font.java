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
		return text == null ? 0 : renderer.getWidth(text);
	}

	public int width(Component text) {
		return text == null ? 0 : width(text.getVisualOrderText());
	}

	public int width(FormattedCharSequence text) {
		int[] width = {0};
		forEachRun(text, (style, run) -> width[0] += renderer.getWidth(formatCodes(style) + run));
		return width[0];
	}

	/** The longest start of {@code text} that fits in {@code maxWidth}. */
	public String plainSubstrByWidth(String text, int maxWidth) {
		return text == null ? "" : renderer.trim(text, maxWidth);
	}

	public String plainSubstrByWidth(String text, int maxWidth, boolean fromEnd) {
		return text == null ? "" : renderer.trim(text, maxWidth, fromEnd);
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
					String trimmed = renderer.trim(codes + piece, room);
					String fits = trimmed.length() > codes.length() ? trimmed.substring(codes.length()) : "";
					if (fits.length() < piece.length()) {
						int space = fits.lastIndexOf(' ');
						if (space > 0) fits = fits.substring(0, space + 1);
						else if (lineWidth[0] > 0) fits = "";
						else if (fits.isEmpty()) fits = piece.substring(0, 1);
					}
					if (!fits.isEmpty()) {
						line.add(FormattedCharSequence.forward(fits, style));
						lineWidth[0] += renderer.getWidth(codes + fits);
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
		if (text == null || text.isEmpty()) return (int) x;
		boolean translucent = beginTranslucent(argb);
		try {
			return renderer.draw(text, x, y, opaque(argb), shadow);
		} finally {
			if (translucent) GlStateManager.disableBlend();
		}
	}

	int draw(FormattedCharSequence text, float x, float y, int argb, boolean shadow) {
		float[] cursor = {x};
		boolean translucent = beginTranslucent(argb);
		try {
			forEachRun(text, (style, run) -> {
				int color = style.getColor() != null ? (argb & 0xFF000000) | style.getColor().getValue() : argb;
				String drawn = formatCodes(style) + run;
				renderer.draw(drawn, cursor[0], y, opaque(color), shadow);
				cursor[0] += renderer.getWidth(drawn);
			});
		} finally {
			if (translucent) GlStateManager.disableBlend();
		}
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

	/** Like the older Mojang font, alpha 0-3 means "no alpha given" and draws opaque; callers skip invisible text. */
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

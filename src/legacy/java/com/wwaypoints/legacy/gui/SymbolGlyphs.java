package com.wwaypoints.legacy.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.resource.Identifier;
import org.lwjgl.opengl.GL11;

/**
 * The symbols wWaypoints' own text uses that 1.8.9's pixel font lacks or draws at another width. The game draws them from its half-size Unicode
 * font, which loses most of its pixels at the menus' scale, so an arrow showed as a dash or not at all. Newer versions
 * have them in the pixel font. {@code legacy_symbols.png} holds one 9x8 cell per entry of {@link #SYMBOLS}.
 */
final class SymbolGlyphs {
	static final String SYMBOLS = "\u2190\u2192\u2026\u2013\u2014\u2022\u25B6\u00B7\u00D7\u00B0\u2620";
	/** Below this every character is plain text, which most strings are. */
	private static final char FIRST = '\u00B0';
	/** The widths newer versions give them. */
	private static final int[] ADVANCES = {8, 8, 8, 7, 9, 3, 7, 2, 6, 5, 8};
	private static final int CELL = 9;
	private static final int SHEET = 128;
	private static final Identifier TEXTURE = new Identifier("wwaypoints", "textures/gui/legacy_symbols.png");

	private SymbolGlyphs() {
	}

	/** Curly quotes read the same as the straight ones the pixel font has. */
	static char plain(char character) {
		return switch (character) {
			case '\u2018', '\u2019' -> '\'';
			case '\u201C', '\u201D' -> '"';
			default -> character;
		};
	}

	static boolean isSymbol(char character) {
		return character >= FIRST && SYMBOLS.indexOf(character) >= 0;
	}

	/** Whether the game's renderer can't be handed this text as it is. */
	static boolean needsHelp(String text) {
		for (int i = 0; i < text.length(); i++) {
			char character = text.charAt(i);
			if (character >= FIRST && (isSymbol(character) || plain(character) != character)) return true;
		}
		return false;
	}

	static int advance(char symbol) {
		return ADVANCES[SYMBOLS.indexOf(symbol)];
	}

	static void draw(char symbol, float x, float y, int argb, boolean shadow) {
		Minecraft.getInstance().getTextureManager().bind(TEXTURE);
		GlStateManager.enableAlphaTest();
		if (shadow) quad(symbol, x + 1, y + 1, (argb & 0xFCFCFC) >> 2 | argb & 0xFF000000);
		quad(symbol, x, y, argb);
	}

	private static void quad(char symbol, float x, float y, int argb) {
		float u = SYMBOLS.indexOf(symbol) * CELL / (float) SHEET;
		float right = u + CELL / (float) SHEET;
		GlStateManager.color4f((argb >> 16 & 255) / 255.0F, (argb >> 8 & 255) / 255.0F, (argb & 255) / 255.0F, (argb >>> 24) / 255.0F);
		GL11.glBegin(GL11.GL_QUADS);
		GL11.glTexCoord2f(u, 0);
		GL11.glVertex3f(x, y, 0);
		GL11.glTexCoord2f(u, 1);
		GL11.glVertex3f(x, y + 8, 0);
		GL11.glTexCoord2f(right, 1);
		GL11.glVertex3f(x + CELL, y + 8, 0);
		GL11.glTexCoord2f(right, 0);
		GL11.glVertex3f(x + CELL, y, 0);
		GL11.glEnd();
	}
}

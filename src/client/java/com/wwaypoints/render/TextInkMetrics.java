//? if !ornithe {
package com.wwaypoints.render;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.UnbakedGlyph;
import com.mojang.blaze3d.platform.NativeImage;
import com.wwaypoints.client.mixin.BitmapProviderGlyphAccessor;
import com.wwaypoints.client.mixin.FontManagerAccessor;
import com.wwaypoints.client.mixin.FontSetAccessor;
import com.wwaypoints.client.mixin.MinecraftFontManagerAccessor;
//? if <1.20.5
//import com.wwaypoints.client.mixin.LegacyFontAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.EmptyGlyph;
import net.minecraft.client.gui.navigation.ScreenRectangle;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class TextInkMetrics {
	private static final float GLYPH_BASELINE = 7.0F;
	private static final String REFERENCE_GLYPHS = "Ag[]09";
	private static final Map<Object, BitmapInkBounds> BITMAP_GLYPH_CACHE = Collections.synchronizedMap(new WeakHashMap<>());
	private static final Map<List<GlyphProvider>, Integer> REFERENCE_HEIGHT_CACHE = Collections.synchronizedMap(new WeakHashMap<>());

	private TextInkMetrics() {
	}

	static TextInkBounds measureTextInkBounds(Font font, String text, boolean includeShadow) {
		if (font == null || text == null || text.isEmpty()) {
			return new TextInkBounds(0, 0, 1, 1);
		}
		List<GlyphProvider> providers = activeDefaultProviders(font);
		TextInkBounds bitmapBounds = measureActiveBitmapTextInkBounds(providers, text, includeShadow);
		if (bitmapBounds != null) {
			return bitmapBounds;
		}
		return measurePreparedTextBounds(font, text, includeShadow);
	}

	static TextInkBounds fallbackTextInkBounds(int advance, int lineHeight, boolean includeShadow) {
		int width = Math.max(1, advance);
		int height = Math.max(1, lineHeight);
		int shadowExtra = includeShadow ? 1 : 0;
		return new TextInkBounds(0, 0, width + shadowExtra, height + shadowExtra);
	}

	static float normalizeToHeight(float targetHeight, int lineHeight) {
		return Math.max(0.001F, targetHeight) / Math.max(1, lineHeight);
	}

	static int referenceLineHeight(Font font) {
		if (font == null) {
			return 9;
		}
		List<GlyphProvider> providers = activeDefaultProviders(font);
		if (providers == null) {
			return Math.max(1, font.lineHeight);
		}
		Integer cached = REFERENCE_HEIGHT_CACHE.get(providers);
		if (cached != null) {
			return cached;
		}
		TextInkBounds prepared = measurePreparedTextBounds(font, REFERENCE_GLYPHS, false);
		int measured = Math.max(Math.max(1, font.lineHeight), prepared.height());
		REFERENCE_HEIGHT_CACHE.put(providers, measured);
		return measured;
	}

	private static TextInkBounds measureActiveBitmapTextInkBounds(List<GlyphProvider> providers, String text, boolean includeShadow) {
		if (providers == null || providers.isEmpty() || !isAsciiOnly(text)) {
			return null;
		}

		float penX = 0.0F;
		float left = Float.POSITIVE_INFINITY;
		float top = Float.POSITIVE_INFINITY;
		float right = Float.NEGATIVE_INFINITY;
		float bottom = Float.NEGATIVE_INFINITY;
		boolean anyVisible = false;

		for (int offset = 0; offset < text.length();) {
			int codepoint = text.codePointAt(offset);
			UnbakedGlyph glyph = selectedGlyph(providers, codepoint);
			if (glyph == null) {
				return null;
			}
			if (glyph instanceof BitmapProviderGlyphAccessor bitmapGlyph) {
				BitmapInkBounds ink = bitmapInkBounds(bitmapGlyph);
				if (ink.visible()) {
					float scale = Math.max(0.0001F, bitmapGlyph.wwaypoints$getScale());
					float glyphTop = GLYPH_BASELINE - bitmapGlyph.wwaypoints$getAscent();
					left = Math.min(left, penX + ink.left() * scale);
					top = Math.min(top, glyphTop + ink.top() * scale);
					right = Math.max(right, penX + ink.right() * scale);
					bottom = Math.max(bottom, glyphTop + ink.bottom() * scale);
					anyVisible = true;
				}
			} else if (!(glyph instanceof EmptyGlyph)) {
				return null;
			}
			penX += glyph.info().getAdvance();
			offset += Character.charCount(codepoint);
		}

		if (!anyVisible) {
			return new TextInkBounds(0, 0, 1, 1);
		}
		if (includeShadow) {
			right += 1.0F;
			bottom += 1.0F;
		}
		return floatBounds(left, top, right, bottom);
	}

	private static TextInkBounds measurePreparedTextBounds(Font font, String text, boolean includeShadow) {
		//? if >=1.21.6 {
		ScreenRectangle rawBounds;
		try {
			Font.PreparedText prepared = font.prepareText(text, 0.0F, 0.0F, 0xFFFFFFFF, false, 0);
			rawBounds = prepared != null ? prepared.bounds() : null;
		} catch (Throwable ignored) {
			rawBounds = null;
		}
		if (rawBounds == null) {
			return fallbackTextInkBounds(font.width(text), font.lineHeight, includeShadow);
		}
		int right = rawBounds.right() + (includeShadow ? 1 : 0);
		int bottom = rawBounds.bottom() + (includeShadow ? 1 : 0);
		return new TextInkBounds(rawBounds.left(), rawBounds.top(), right, bottom);
		//?} else
		//return fallbackTextInkBounds(font.width(text), font.lineHeight, includeShadow);
	}

	private static BitmapInkBounds bitmapInkBounds(BitmapProviderGlyphAccessor glyph) {
		Object cacheKey = glyph;
		BitmapInkBounds cached = BITMAP_GLYPH_CACHE.get(cacheKey);
		if (cached != null) {
			return cached;
		}

		int width = Math.max(0, glyph.wwaypoints$getWidth());
		int height = Math.max(0, glyph.wwaypoints$getHeight());
        //? if >=26.2 {
        /*NativeImage image = BitmapGlyphImage26.image(glyph);
        *///?} else {
        NativeImage image = glyph.wwaypoints$getImage();
        //?}
		int originX = glyph.wwaypoints$getOffsetX();
		int originY = glyph.wwaypoints$getOffsetY();
        TextInkBounds bounds;
        try {
            bounds = scanBitmapInkBounds(width, height,
                (x, y) -> Byte.toUnsignedInt(image.getLuminanceOrAlpha(originX + x, originY + y)));
        } catch (Throwable ignored) {
            return BitmapInkBounds.INVISIBLE;
        }
        BitmapInkBounds measured = bounds != null
            ? new BitmapInkBounds(bounds.left, bounds.top, bounds.right, bounds.bottom, true)
            : BitmapInkBounds.INVISIBLE;
		BITMAP_GLYPH_CACHE.put(cacheKey, measured);
		return measured;
	}

    static TextInkBounds scanBitmapInkBounds(int width, int height, java.util.function.IntBinaryOperator alpha) {
        int left = width, top = height, right = 0, bottom = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (alpha.applyAsInt(x, y) > 0) {
                    left = Math.min(left, x);
                    top = Math.min(top, y);
                    right = Math.max(right, x + 1);
                    bottom = Math.max(bottom, y + 1);
                }
            }
        }
        return right > left && bottom > top ? new TextInkBounds(left, top, right, bottom) : null;
    }

	private static UnbakedGlyph selectedGlyph(List<GlyphProvider> providers, int codepoint) {
		for (GlyphProvider provider : providers) {
			try {
				UnbakedGlyph glyph = provider.getGlyph(codepoint);
				if (glyph != null) {
					return glyph;
				}
			} catch (Throwable ignored) {
				return null;
			}
		}
		return null;
	}

	private static List<GlyphProvider> activeDefaultProviders(Font font) {
		try {
			//? if >=1.20.5 {
			Minecraft minecraft = Minecraft.getInstance();
			FontManager fontManager = ((MinecraftFontManagerAccessor) minecraft).wwaypoints$getFontManager();
			FontSet fontSet = ((FontManagerAccessor) fontManager).wwaypoints$invokeGetFontSetRaw(Minecraft.DEFAULT_FONT);
			//?} else {
			//FontSet fontSet = ((LegacyFontAccessor) font).wwaypoints$getFontSet(Minecraft.DEFAULT_FONT);
			//?}
			return ((FontSetAccessor) fontSet).wwaypoints$getActiveProviders();
		} catch (Throwable ignored) {
			return null;
		}
	}

	private static boolean isAsciiOnly(String text) {
		for (int offset = 0; offset < text.length();) {
			int codepoint = text.codePointAt(offset);
			if (codepoint < 0 || codepoint >= 128) {
				return false;
			}
			offset += Character.charCount(codepoint);
		}
		return true;
	}

	private static TextInkBounds floatBounds(float left, float top, float right, float bottom) {
		return new TextInkBounds((int) Math.floor(left), (int) Math.floor(top), (int) Math.ceil(right), (int) Math.ceil(bottom));
	}

	private record BitmapInkBounds(int left, int top, int right, int bottom, boolean visible) {
		private static final BitmapInkBounds INVISIBLE = new BitmapInkBounds(0, 0, 0, 0, false);
	}
}
//?} else {
/*package com.wwaypoints.render;

import net.minecraft.client.gui.Font;

// 1.8.9: there are no glyph providers, so plain letters are read from the font's own picture. Anything else counts as a
// full 8-pixel cell.
final class TextInkMetrics {
	private static final int GLYPH_CELL = 8;

	private TextInkMetrics() {
	}

	static TextInkBounds measureTextInkBounds(Font font, String text, boolean includeShadow) {
		if (font == null || text == null || text.isEmpty()) {
			return new TextInkBounds(0, 0, 1, 1);
		}
		TextInkBounds letters = font.unwrap().getUnicode() ? null : letterBounds(font, text, includeShadow);
		return letters != null ? letters : fallbackTextInkBounds(Math.max(1, font.width(text) - 1), GLYPH_CELL, includeShadow);
	}

	private static TextInkBounds letterBounds(Font font, String text, boolean includeShadow) {
		float penX = 0.0F, left = Float.MAX_VALUE, top = Float.MAX_VALUE, right = 0.0F, bottom = 0.0F;
		for (int i = 0; i < text.length(); i++) {
			float[] ink = com.wwaypoints.legacy.gui.GlyphInk.of(text.charAt(i));
			if (ink == null) return null;
			if (ink.length > 0) {
				left = Math.min(left, penX + ink[0]);
				top = Math.min(top, ink[1]);
				right = Math.max(right, penX + ink[2]);
				bottom = Math.max(bottom, ink[3]);
			}
			penX += font.width(text.substring(i, i + 1));
		}
		if (right <= 0.0F) return new TextInkBounds(0, 0, 1, 1);
		int shadow = includeShadow ? 1 : 0;
		return new TextInkBounds((int) Math.floor(left), (int) Math.floor(top), (int) Math.ceil(right) + shadow, (int) Math.ceil(bottom) + shadow);
	}

	static TextInkBounds fallbackTextInkBounds(int advance, int lineHeight, boolean includeShadow) {
		int width = Math.max(1, advance);
		int height = Math.max(1, lineHeight);
		int shadowExtra = includeShadow ? 1 : 0;
		return new TextInkBounds(0, 0, width + shadowExtra, height + shadowExtra);
	}

	static float normalizeToHeight(float targetHeight, int lineHeight) {
		return Math.max(0.001F, targetHeight) / Math.max(1, lineHeight);
	}

	static int referenceLineHeight(Font font) {
		return font == null ? 9 : Math.max(1, font.lineHeight);
	}

	static TextInkBounds scanBitmapInkBounds(int width, int height, java.util.function.IntBinaryOperator alpha) {
		int left = width, top = height, right = 0, bottom = 0;
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				if (alpha.applyAsInt(x, y) > 0) {
					left = Math.min(left, x);
					top = Math.min(top, y);
					right = Math.max(right, x + 1);
					bottom = Math.max(bottom, y + 1);
				}
			}
		}
		return right > left && bottom > top ? new TextInkBounds(left, top, right, bottom) : null;
	}
}
*///?}

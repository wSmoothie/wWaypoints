package com.wwaypoints.legacy.gui;

//? if ornithe {
/*import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

// Label icons size their letter by the pixels it fills, not by its whole cell.
class GlyphInkTest {
	@Test
	void measuresTheFilledPixelsOfALetter() {
		BufferedImage sheet = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 7; y++) for (int x = 0; x < 5; x++) sheet.setRGB('H' % 16 * 8 + x, 'H' / 16 * 8 + y, -1);
		assertArrayEquals(new float[] {0, 0, 5, 7}, GlyphInk.scan(sheet, 'H'));
		assertArrayEquals(new float[0], GlyphInk.scan(sheet, ' '));
	}

	@Test
	void scalesSharperResourcePacksToTheSameUnits() {
		BufferedImage sheet = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		for (int y = 2; y < 14; y++) for (int x = 1; x < 10; x++) sheet.setRGB('A' % 16 * 16 + x, 'A' / 16 * 16 + y, -1);
		assertArrayEquals(new float[] {0.5F, 1, 5, 7}, GlyphInk.scan(sheet, 'A'));
	}
}
*///?}

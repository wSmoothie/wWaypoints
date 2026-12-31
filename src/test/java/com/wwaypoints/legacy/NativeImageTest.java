package com.wwaypoints.legacy;

//? if ornithe {
/*import com.wwaypoints.legacy.texture.NativeImage;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Point;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ComponentColorModel;
import java.awt.image.DataBuffer;
import java.awt.image.Raster;
import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Custom icons saved as greyscale with transparency keep their brightness.
class NativeImageTest {
	@Test
	void greyWithTransparencyIsReadAsStored() throws Exception {
		var model = new ComponentColorModel(ColorSpace.getInstance(ColorSpace.CS_GRAY), true, false, java.awt.Transparency.TRANSLUCENT, DataBuffer.TYPE_BYTE);
		var raster = Raster.createInterleavedRaster(DataBuffer.TYPE_BYTE, 1, 1, 2, new Point());
		raster.setSample(0, 0, 0, 128);
		raster.setSample(0, 0, 1, 200);
		var png = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(model, raster, false, null), "png", png);
		assertEquals(200 << 24 | 0x808080, NativeImage.read(png.toByteArray()).getPixel(0, 0));
	}
}
*///?}

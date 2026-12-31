package com.wwaypoints.legacy.vertex;

//? if ornithe {
/*import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Outlines are as thick as in newer versions, whichever way they run.
class ScreenLinesTest {
	private static final double SCREEN_WIDTH = 1280, SCREEN_HEIGHT = 720, LINE = 3;

	@Test
	void everyDirectionIsEquallyThick() {
		for (double[] end : new double[][] {{0.5, 0, 0, 1}, {0, 0.5, 0, 1}, {0.5, 0.5, 0, 1}, {-0.3, 0.7, 0, 1}}) {
			double[] corners = new double[12];
			assertTrue(ScreenLines.corners(new double[] {0, 0, 0, 1}, end, LINE / SCREEN_WIDTH, LINE / SCREEN_HEIGHT, corners));
			double x = (corners[0] - corners[3]) * SCREEN_WIDTH / 2;
			double y = (corners[1] - corners[4]) * SCREEN_HEIGHT / 2;
			assertEquals(LINE, Math.hypot(x, y), 1.0E-6);
		}
	}

	@Test
	void aLineFromBehindTheCameraIsCutInsteadOfMirrored() {
		double[] corners = new double[12];
		assertTrue(ScreenLines.corners(new double[] {0.2, 0, 0.5, 1}, new double[] {0.2, 0, -3, -1}, 0.001, 0.001, corners));
		assertTrue(corners[6] > 0, "the far end stays on its own side of the screen");
		assertFalse(ScreenLines.corners(new double[] {0, 0, -3, -1}, new double[] {1, 0, -3, -1}, 0.001, 0.001, corners));
	}
}
*///?}

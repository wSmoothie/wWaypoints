package net.minecraft.client.gui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Lightweight 1.21.11-style wrapper over the 26.1 GuiGraphicsExtractor API.
 * This keeps the existing client UI code portable without rewriting every screen.
 */
public final class GuiGraphics {
	private final GuiGraphicsExtractor extractor;
	private static volatile Field GUI_RENDER_STATE_FIELD;

	public GuiGraphics(GuiGraphicsExtractor extractor) {
		this.extractor = extractor;
	}

	public GuiGraphicsExtractor extractor() {
		return extractor;
	}

	public GuiRenderState guiRenderState() {
		try {
			Field field = GUI_RENDER_STATE_FIELD;
			if (field == null) {
				field = GuiGraphicsExtractor.class.getDeclaredField("guiRenderState");
				field.setAccessible(true);
				GUI_RENDER_STATE_FIELD = field;
			}
			Object value = field.get(extractor);
			return value instanceof GuiRenderState renderState ? renderState : null;
		} catch (Throwable ignored) {
			return null;
		}
	}

	public Matrix3x2fStack pose() {
		return extractor.pose();
	}

	public void fill(int x0, int y0, int x1, int y1, int color) {
		extractor.fill(x0, y0, x1, y1, color);
	}

	public void fillGradient(int x0, int y0, int x1, int y1, int topColor, int bottomColor) {
		extractor.fillGradient(x0, y0, x1, y1, topColor, bottomColor);
	}

	public void renderOutline(int x, int y, int width, int height, int color) {
		extractor.outline(x, y, width, height, color);
	}

	public void enableScissor(int x0, int y0, int x1, int y1) {
		extractor.enableScissor(x0, y0, x1, y1);
	}

	public void disableScissor() {
		extractor.disableScissor();
	}

	public void hLine(int x0, int x1, int y, int color) {
		extractor.horizontalLine(x0, x1, y, color);
	}

	public void vLine(int x, int y0, int y1, int color) {
		extractor.verticalLine(x, y0, y1, color);
	}

	public int drawString(Font font, Component text, int x, int y, int color, boolean shadow) {
		extractor.text(font, text, x, y, color, shadow);
		return x + font.width(text);
	}

	public int drawString(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
		extractor.text(font, text, x, y, color, shadow);
		return x + font.width(text);
	}

	public int drawString(Font font, String text, int x, int y, int color, boolean shadow) {
		extractor.text(font, text, x, y, color, shadow);
		return x + font.width(text);
	}

	public int drawCenteredString(Font font, Component text, int centerX, int y, int color) {
		extractor.centeredText(font, text, centerX, y, color);
		return centerX;
	}

	public int drawCenteredString(Font font, FormattedCharSequence text, int centerX, int y, int color) {
		extractor.centeredText(font, text, centerX, y, color);
		return centerX;
	}

	public int drawCenteredString(Font font, String text, int centerX, int y, int color) {
		extractor.centeredText(font, text, centerX, y, color);
		return centerX;
	}

	public void setTooltipForNextFrame(Component tooltip, int x, int y) {
		extractor.setTooltipForNextFrame(tooltip, x, y);
	}

	public void setComponentTooltipForNextFrame(Font font, List<Component> lines, int x, int y) {
		extractor.setComponentTooltipForNextFrame(font, lines, x, y);
	}

	public void renderItem(ItemStack stack, int x, int y) {
		extractor.item(stack, x, y);
	}

	public void blit(
		RenderPipeline pipeline,
		Identifier texture,
		int x,
		int y,
		float u,
		float v,
		int width,
		int height,
		int textureWidth,
		int textureHeight,
		int tintArgb
	) {
		extractor.blit(pipeline, texture, x, y, u, v, width, height, textureWidth, textureHeight, tintArgb);
	}
}

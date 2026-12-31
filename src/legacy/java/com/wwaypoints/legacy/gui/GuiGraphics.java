package com.wwaypoints.legacy.gui;

import com.wwaypoints.legacy.client.Window;
import com.wwaypoints.legacy.network.chat.Component;
import com.wwaypoints.legacy.resources.ResourceLocation;
import com.wwaypoints.legacy.util.FormattedCharSequence;
import com.wwaypoints.legacy.vertex.PoseStack;
import com.wwaypoints.legacy.world.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.resource.Identifier;
import org.lwjgl.opengl.GL11;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * 1.8.9 stand-in for Mojang's {@code GuiGraphics}: rectangles, text, items and textures drawn immediately with the
 * Tesselator and fixed-function GL, in GUI-scaled coordinates. Scissor regions nest like Mojang's.
 */
public final class GuiGraphics {
	private final Minecraft minecraft;
	// 1.8.9 draws through shared fixed-function state; finish() hands it back as found, like Mojang's GuiGraphics
	private final boolean blendOnStart;
	private final boolean depthOnStart;
	private final boolean hud;
	private final Window window;
	private final PoseStack pose = new PoseStack(true);
	private final Deque<int[]> scissors = new ArrayDeque<>();
	private List<FormattedCharSequence> pendingTooltip;
	private int tooltipX;
	private int tooltipY;

	/** Dev only: when set, the next frame's large fills and scissors are logged (see com.wwaypoints.legacy.dev.LegacyDevProbe "trace"). */
	public static volatile boolean trace;
	/** Dev only: the smallest fill area that trace logs. */
	public static volatile int traceMinArea = 2000;

	private static void traceLog(String what) {
		if (!trace) return;
		java.nio.FloatBuffer matrix = org.lwjgl.BufferUtils.createFloatBuffer(16);
		GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
		System.out.println("[wwaypoints-trace] " + what + " tx=" + matrix.get(12) + " ty=" + matrix.get(13) + " tz=" + matrix.get(14) + " sx=" + matrix.get(0) + " sy=" + matrix.get(5)
			+ " depthTest=" + GL11.glIsEnabled(GL11.GL_DEPTH_TEST) + " scissor=" + GL11.glIsEnabled(GL11.GL_SCISSOR_TEST));
	}

	public GuiGraphics(Minecraft minecraft) {
		this(minecraft, false);
	}

	/** {@code hud} for labels and other things drawn over the game, which can overlap each other. */
	public GuiGraphics(Minecraft minecraft, boolean hud) {
		this.minecraft = minecraft;
		this.hud = hud;
		this.window = com.wwaypoints.legacy.client.Minecraft.getInstance().getWindow();
		this.blendOnStart = GL11.glIsEnabled(GL11.GL_BLEND);
		// Later drawing covers earlier drawing, as in newer versions; only items need depth, for their own faces
		this.depthOnStart = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
		GlStateManager.disableDepthTest();
	}

	public PoseStack pose() {
		return pose;
	}

	/** Screen pixels per GUI unit. */
	int guiScale() {
		return (int) window.getGuiScale();
	}

	public int guiWidth() {
		return window.getGuiScaledWidth();
	}

	public int guiHeight() {
		return window.getGuiScaledHeight();
	}

	// ---- rectangles ----

	public void fill(int x1, int y1, int x2, int y2, int argb) {
		fillGradient(x1, y1, x2, y2, argb, argb);
	}

	public void fillGradient(int x1, int y1, int x2, int y2, int topArgb, int bottomArgb) {
		fill(x1, y1, x2, y2, topArgb, bottomArgb, GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
	}

	/** Newer versions' text selection: inverts what is there, then adds blue, so white on black turns blue on white. */
	public void textHighlight(int x1, int y1, int x2, int y2) {
		fill(x1, y1, x2, y2, -1, -1, GL11.GL_ONE_MINUS_DST_COLOR, GL11.GL_ONE_MINUS_SRC_COLOR);
		fill(x1, y1, x2, y2, 0xFF0000FF, 0xFF0000FF, GL11.GL_ONE, GL11.GL_ONE);
		GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
	}

	private void fill(int x1, int y1, int x2, int y2, int topArgb, int bottomArgb, int sourceBlend, int targetBlend) {
		if (x1 > x2) { int t = x1; x1 = x2; x2 = t; }
		if (y1 > y2) { int t = y1; y1 = y2; y2 = t; }
		if (x1 == x2 || y1 == y2) return;
		if (trace && (x2 - x1) * (y2 - y1) >= traceMinArea) traceLog("fill " + x1 + "," + y1 + " " + x2 + "," + y2 + " " + Integer.toHexString(topArgb));
		GlStateManager.disableTexture();
		GlStateManager.enableBlend();
		GlStateManager.disableAlphaTest();
		GlStateManager.blendFuncSeparate(sourceBlend, targetBlend, GL11.GL_ONE, GL11.GL_ZERO);
		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.getBuffer();
		buffer.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_COLOR);
		color(buffer.vertex(x2, y1, 0.0), topArgb);
		color(buffer.vertex(x1, y1, 0.0), topArgb);
		color(buffer.vertex(x1, y2, 0.0), bottomArgb);
		color(buffer.vertex(x2, y2, 0.0), bottomArgb);
		tesselator.end();
		GlStateManager.shadeModel(GL11.GL_FLAT);
		GlStateManager.disableBlend();
		GlStateManager.enableAlphaTest();
		GlStateManager.enableTexture();
	}

	private static void color(BufferBuilder vertex, int argb) {
		vertex.color((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, (argb >>> 24) & 0xFF).nextVertex();
	}

	public void hLine(int x1, int x2, int y, int argb) {
		if (x2 < x1) { int t = x1; x1 = x2; x2 = t; }
		fill(x1, y, x2 + 1, y + 1, argb);
	}

	public void vLine(int x, int y1, int y2, int argb) {
		if (y2 < y1) { int t = y1; y1 = y2; y2 = t; }
		fill(x, y1 + 1, x + 1, y2, argb);
	}

	public void renderOutline(int x, int y, int width, int height, int argb) {
		fill(x, y, x + width, y + 1, argb);
		fill(x, y + height - 1, x + width, y + height, argb);
		fill(x, y + 1, x + 1, y + height - 1, argb);
		fill(x + width - 1, y + 1, x + width, y + height - 1, argb);
	}

	// ---- scissor ----

	/** Like Mojang's since 1.21.4 (which the shared code is written for), the rectangle is in the current pose. */
	public void enableScissor(int x1, int y1, int x2, int y2) {
		int[] area = transformed(x1, y1, x2, y2);
		int[] outer = scissors.peek();
		if (outer != null) {
			area = new int[] {Math.max(area[0], outer[0]), Math.max(area[1], outer[1]), Math.min(area[2], outer[2]), Math.min(area[3], outer[3])};
		}
		scissors.push(area);
		if (trace) traceLog("scissor " + java.util.Arrays.toString(area));
		applyScissor(area);
	}

	public void disableScissor() {
		scissors.poll();
		int[] outer = scissors.peek();
		if (outer == null) {
			GL11.glDisable(GL11.GL_SCISSOR_TEST);
		} else {
			applyScissor(outer);
		}
	}

	/** Whether a point in the current pose lies inside the clipped area. */
	public boolean showsPoint(int x, int y) {
		int[] area = scissors.peek();
		if (area == null) return true;
		double[] point = pose.last().pose().apply(x, y, 0.0);
		return point[0] >= area[0] && point[0] < area[2] && point[1] >= area[1] && point[1] < area[3];
	}

	/** The screen-space bounds of a pose-space rectangle. */
	private int[] transformed(int x1, int y1, int x2, int y2) {
		PoseStack.Matrix matrix = pose.last().pose();
		double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY;
		double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
		for (int[] corner : new int[][] {{x1, y1}, {x2, y1}, {x1, y2}, {x2, y2}}) {
			double[] point = matrix.apply(corner[0], corner[1], 0.0);
			minX = Math.min(minX, point[0]);
			minY = Math.min(minY, point[1]);
			maxX = Math.max(maxX, point[0]);
			maxY = Math.max(maxY, point[1]);
		}
		return new int[] {(int) Math.floor(minX), (int) Math.floor(minY), (int) Math.ceil(maxX), (int) Math.ceil(maxY)};
	}

	private void applyScissor(int[] area) {
		int scale = guiScale();
		int width = Math.max(0, area[2] - area[0]);
		int height = Math.max(0, area[3] - area[1]);
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(area[0] * scale, minecraft.height - area[3] * scale, width * scale, height * scale);
	}

	// ---- text ----

	public int drawString(Font font, String text, int x, int y, int argb) {
		return drawString(font, text, x, y, argb, true);
	}

	public int drawString(Font font, String text, int x, int y, int argb, boolean shadow) {
		if (trace && text != null) traceLog("texts '" + text + "' " + x + "," + y + " " + Integer.toHexString(argb));
		return font.draw(text, x, y, argb, shadow);
	}

	public int drawString(Font font, Component text, int x, int y, int argb) {
		return drawString(font, text, x, y, argb, true);
	}

	public int drawString(Font font, Component text, int x, int y, int argb, boolean shadow) {
		return text == null ? x : font.draw(text.getVisualOrderText(), x, y, argb, shadow);
	}

	public int drawString(Font font, FormattedCharSequence text, int x, int y, int argb) {
		return drawString(font, text, x, y, argb, true);
	}

	public int drawString(Font font, FormattedCharSequence text, int x, int y, int argb, boolean shadow) {
		if (trace && text != null) traceLog("text " + x + "," + y + " " + Integer.toHexString(argb));
		return text == null ? x : font.draw(text, x, y, argb, shadow);
	}

	public int drawString(Font font, FormattedCharSequence text, float x, float y, int argb, boolean shadow) {
		if (trace && text != null) traceLog("textf " + x + "," + y + " " + Integer.toHexString(argb));
		return text == null ? (int) x : font.draw(text, x, y, argb, shadow);
	}

	public void drawCenteredString(Font font, String text, int x, int y, int argb) {
		drawString(font, text, x - font.width(text) / 2, y, argb);
	}

	public void drawCenteredString(Font font, Component text, int x, int y, int argb) {
		FormattedCharSequence sequence = text.getVisualOrderText();
		drawString(font, sequence, x - font.width(sequence) / 2, y, argb);
	}

	public void drawCenteredString(Font font, FormattedCharSequence text, int x, int y, int argb) {
		drawString(font, text, x - font.width(text) / 2, y, argb);
	}

	public void drawWordWrap(Font font, Component text, int x, int y, int width, int argb) {
		for (FormattedCharSequence line : font.split(text, width)) {
			drawString(font, line, x, y, argb, false);
			y += font.lineHeight;
		}
	}

	// ---- items and textures ----

	public void renderItem(ItemStack stack, int x, int y) {
		if (stack == null || stack.isEmpty()) return;
		net.minecraft.client.render.platform.Lighting.turnOnGui();
		GlStateManager.enableRescaleNormal();
		GlStateManager.enableDepthTest();
		minecraft.getItemRenderer().renderGuiItem(stack.unwrap(), x, y);
		GlStateManager.disableDepthTest();
		GlStateManager.disableRescaleNormal();
		net.minecraft.client.render.platform.Lighting.turnOff();
		// Icons on overlapping labels must not mix; menus never overlap icons, and clearing for each would slow them
		if (hud) GlStateManager.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT);
	}

	public void renderFakeItem(ItemStack stack, int x, int y) {
		renderItem(stack, x, y);
	}

	/** {@code blit(texture, x, y, u, v, width, height)} on a 256x256 texture. */
	public void blit(ResourceLocation texture, int x, int y, int u, int v, int width, int height) {
		blit(texture, x, y, width, height, (float) u, (float) v, width, height, 256, 256);
	}

	/** Draws {@code width x height} at (x, y) from a {@code regionWidth x regionHeight} area of the texture at (u, v). */
	public void blit(ResourceLocation texture, int x, int y, int width, int height, float u, float v, int regionWidth, int regionHeight,
		int textureWidth, int textureHeight) {
		bind(texture);
		GlStateManager.enableBlend();
		// Mojang's untinted blit multiplies by the shader colour (RenderSystem.setShaderColor), which tinted draws set first
		float[] shader = com.wwaypoints.legacy.render.RenderSystem.getShaderColor();
		GlStateManager.color4f(shader[0], shader[1], shader[2], shader[3]);
		net.minecraft.client.gui.GuiElement.drawTexture(x, y, u, v, regionWidth, regionHeight, width, height, textureWidth, textureHeight);
	}

	public void blit(ResourceLocation texture, int x, int y, float u, float v, int width, int height, int textureWidth, int textureHeight) {
		blit(texture, x, y, width, height, u, v, width, height, textureWidth, textureHeight);
	}

	/** Mojang's tinted blit: the colour multiplies the texture. */
	public void blit(ResourceLocation texture, int x, int y, float u, float v, int width, int height, int regionWidth, int regionHeight,
		int textureWidth, int textureHeight, int tintArgb) {
		bind(texture);
		GlStateManager.enableBlend();
		GlStateManager.color4f(((tintArgb >> 16) & 0xFF) / 255.0F, ((tintArgb >> 8) & 0xFF) / 255.0F, (tintArgb & 0xFF) / 255.0F,
			((tintArgb >>> 24) & 0xFF) / 255.0F);
		net.minecraft.client.gui.GuiElement.drawTexture(x, y, u, v, regionWidth, regionHeight, width, height, textureWidth, textureHeight);
		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private void bind(ResourceLocation texture) {
		minecraft.getTextureManager().bind(new Identifier(texture.getNamespace(), texture.getPath()));
	}

	// ---- tooltips ----

	public void setTooltipForNextFrame(List<FormattedCharSequence> lines, int x, int y) {
		pendingTooltip = lines;
		tooltipX = x;
		tooltipY = y;
	}

	public void setTooltipForNextFrame(Component text, int x, int y) {
		setTooltipForNextFrame(List.of(text.getVisualOrderText()), x, y);
	}

	public void setComponentTooltipForNextFrame(Font font, List<Component> lines, int x, int y) {
		setTooltipForNextFrame(lines.stream().map(Component::getVisualOrderText).toList(), x, y);
	}

	public void renderTooltip(Font font, List<FormattedCharSequence> lines, int x, int y) {
		setTooltipForNextFrame(lines, x, y);
	}

	public void renderTooltip(Font font, Component text, int x, int y) {
		setTooltipForNextFrame(text, x, y);
	}

	public void renderComponentTooltip(Font font, List<Component> lines, int x, int y) {
		setComponentTooltipForNextFrame(font, lines, x, y);
	}

	/** Draws the tooltip asked for this frame, last, over everything; the screen adapter calls this. */
	public void renderDeferredTooltip(Font font) {
		List<FormattedCharSequence> lines = pendingTooltip;
		pendingTooltip = null;
		if (lines == null || lines.isEmpty()) return;
		int width = 0;
		for (FormattedCharSequence line : lines) width = Math.max(width, font.width(line));
		int height = lines.size() == 1 ? 8 : 10 + (lines.size() - 1) * 10;
		int x = tooltipX + 12;
		int y = tooltipY - 12;
		if (x + width + 4 > guiWidth()) x = Math.max(4, tooltipX - 16 - width);
		if (y + height + 6 > guiHeight()) y = guiHeight() - height - 6;
		pose.pushPose();
		pose.translate(0.0F, 0.0F, 400.0F);
		int background = 0xF0100010;
		fill(x - 3, y - 4, x + width + 3, y - 3, background);
		fill(x - 3, y + height + 3, x + width + 3, y + height + 4, background);
		fill(x - 3, y - 3, x + width + 3, y + height + 3, background);
		fill(x - 4, y - 3, x - 3, y + height + 3, background);
		fill(x + width + 3, y - 3, x + width + 4, y + height + 3, background);
		fillGradient(x - 3, y - 2, x - 2, y + height + 2, 0x505000FF, 0x5028007F);
		fillGradient(x + width + 2, y - 2, x + width + 3, y + height + 2, 0x505000FF, 0x5028007F);
		fill(x - 3, y - 3, x + width + 3, y - 2, 0x505000FF);
		fill(x - 3, y + height + 2, x + width + 3, y + height + 3, 0x5028007F);
		for (int i = 0; i < lines.size(); i++) {
			drawString(font, lines.get(i), x, y, -1, true);
			y += i == 0 ? 12 : 10;
		}
		pose.popPose();
	}

	/** Immediate-mode drawing has nothing to flush. */
	public void flush() {
	}

	/** Ends the frame: drops scissors and matrices a caller forgot to undo. */
	public void finish() {
		if (!scissors.isEmpty()) {
			scissors.clear();
			GL11.glDisable(GL11.GL_SCISSOR_TEST);
		}
		pose.restore();
		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
		if (blendOnStart) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
		if (depthOnStart) GlStateManager.enableDepthTest(); else GlStateManager.disableDepthTest();
	}
}

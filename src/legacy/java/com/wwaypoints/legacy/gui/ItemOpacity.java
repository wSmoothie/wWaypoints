package com.wwaypoints.legacy.gui;

import com.wwaypoints.legacy.vertex.PoseStack;
import com.wwaypoints.legacy.world.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.pipeline.RenderTarget;
import net.minecraft.client.render.platform.GLX;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.client.render.vertex.BufferBuilder;
import net.minecraft.client.render.vertex.DefaultVertexFormat;
import net.minecraft.client.render.vertex.Tesselator;
import org.lwjgl.opengl.GL11;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 1.8.9: draws a GUI item at an opacity. The item renderer resets the colour to opaque white and gives every quad an
 * opaque vertex colour, so the GL colour can't fade it. Each icon is drawn into a small picture of its own and that
 * picture is drawn at the requested alpha, which also keeps the hidden faces of block items from showing through.
 */
public final class ItemOpacity {
	private static final int MAX_PICTURES = 256;
	private static final int MAX_ITEM_PIXELS = 256;
	// Item textures animate once per tick, and a pack switch shows up as soon as the picture is redrawn
	private static final long REDRAW_NANOS = 50_000_000L;
	// A picture covers this many GUI units around the 16x16 item, since pack models can stick out of their slot
	private static final int MARGIN = 8;

	private static final Map<Key, Picture> PICTURES = new LinkedHashMap<>(16, 0.75F, true);
	private static boolean drawing;

	private record Key(ItemStack stack, int itemPixels) {
	}

	private static final class Picture {
		private final RenderTarget target;
		private long drawnAt;

		private Picture(RenderTarget target) {
			this.target = target;
		}
	}

	private ItemOpacity() {
	}

	public static void render(GuiGraphics graphics, ItemStack stack, int x, int y, int alpha) {
		if (stack == null || stack.isEmpty() || alpha <= 0) return;
		Minecraft minecraft = Minecraft.getInstance();
		RenderTarget main = minecraft.getRenderTarget();
		if (alpha >= 255 || drawing || main == null || !GLX.useFbo()) {
			graphics.renderItem(stack, x, y);
			return;
		}
		PoseStack.Matrix pose = graphics.pose().last().pose();
		double scale = Math.hypot(pose.m00(), pose.m01()) * graphics.guiScale();
		Key key = new Key(stack, itemPixels(scale));
		Picture picture = PICTURES.get(key);
		long now = System.nanoTime();
		if (picture == null || now - picture.drawnAt >= REDRAW_NANOS) {
			if (picture == null) picture = create(key);
			draw(graphics, stack, picture.target, main);
			picture.drawnAt = now;
		}
		blit(picture.target, x, y, alpha / 255.0F);
	}

	public static void close() {
		for (Picture picture : PICTURES.values()) picture.target.destroyBuffers();
		PICTURES.clear();
	}

	/** The item's size in the picture: a power of two, so a label that scales with distance keeps its picture. */
	static int itemPixels(double scale) {
		int needed = (int) Math.ceil(16.0 * scale - 0.01);
		int pixels = 16;
		while (pixels < needed && pixels < MAX_ITEM_PIXELS) pixels *= 2;
		return pixels;
	}

	private static Picture create(Key key) {
		if (PICTURES.size() >= MAX_PICTURES) {
			Iterator<Picture> oldest = PICTURES.values().iterator();
			oldest.next().target.destroyBuffers();
			oldest.remove();
		}
		int size = key.itemPixels() * (16 + 2 * MARGIN) / 16;
		RenderTarget target = new RenderTarget(size, size, true);
		target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
		target.setFilterMode(GL11.GL_LINEAR);
		Picture picture = new Picture(target);
		PICTURES.put(key, picture);
		return picture;
	}

	private static void draw(GuiGraphics graphics, ItemStack stack, RenderTarget target, RenderTarget main) {
		boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		if (scissor) GL11.glDisable(GL11.GL_SCISSOR_TEST);
		GlStateManager.matrixMode(GL11.GL_PROJECTION);
		GlStateManager.pushMatrix();
		GlStateManager.loadIdentity();
		GlStateManager.ortho(-MARGIN, 16.0 + MARGIN, 16.0 + MARGIN, -MARGIN, 1000.0, 3000.0);
		GlStateManager.matrixMode(GL11.GL_MODELVIEW);
		GlStateManager.pushMatrix();
		GlStateManager.loadIdentity();
		GlStateManager.translatef(0.0F, 0.0F, -2000.0F);
		drawing = true;
		try {
			target.clear();
			target.bindWrite(true);
			graphics.renderItem(stack, 0, 0);
		} finally {
			drawing = false;
			main.bindWrite(true);
			GlStateManager.matrixMode(GL11.GL_PROJECTION);
			GlStateManager.popMatrix();
			GlStateManager.matrixMode(GL11.GL_MODELVIEW);
			GlStateManager.popMatrix();
			if (scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);
		}
	}

	// The picture is premultiplied (cleared to transparent black, drawn with normal blending), so it is laid over the
	// screen with ONE, ONE_MINUS_SRC_ALPHA and every channel scaled by the fade. It leaves the same state as a GUI fill.
	private static void blit(RenderTarget target, int x, int y, float fade) {
		double left = x - MARGIN;
		double top = y - MARGIN;
		double right = x + 16 + MARGIN;
		double bottom = y + 16 + MARGIN;
		GlStateManager.depthMask(false);
		GlStateManager.disableAlphaTest();
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
		GlStateManager.enableTexture();
		GlStateManager.bindTexture(target.colorTextureId);
		GlStateManager.color4f(fade, fade, fade, fade);
		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder buffer = tesselator.getBuffer();
		buffer.begin(GL11.GL_QUADS, DefaultVertexFormat.POSITION_TEX);
		// Over anything an opaque item left in the depth buffer
		buffer.vertex(left, bottom, 200.0).texture(0.0, 0.0).nextVertex();
		buffer.vertex(right, bottom, 200.0).texture(1.0, 0.0).nextVertex();
		buffer.vertex(right, top, 200.0).texture(1.0, 1.0).nextVertex();
		buffer.vertex(left, top, 200.0).texture(0.0, 1.0).nextVertex();
		tesselator.end();
		GlStateManager.color4f(1.0F, 1.0F, 1.0F, 1.0F);
		GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		GlStateManager.disableBlend();
		GlStateManager.enableAlphaTest();
		GlStateManager.depthMask(true);
	}
}

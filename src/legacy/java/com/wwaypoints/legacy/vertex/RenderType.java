package com.wwaypoints.legacy.vertex;

import net.minecraft.client.render.platform.GlStateManager;
import org.lwjgl.opengl.GL11;

/**
 * 1.8.9 stand-in for Mojang's {@code RenderType}: how a batch of untextured vertices is drawn (lines or quads, with or
 * without the depth test, line width), as fixed-function GL state.
 */
public final class RenderType {
	public static final int TRANSIENT_BUFFER_SIZE = 1536;

	private final String name;
	private final int glMode;
	private final boolean depthTest;
	private final float lineWidth;

	private RenderType(String name, int glMode, boolean depthTest, float lineWidth) {
		this.name = name;
		this.glMode = glMode;
		this.depthTest = depthTest;
		this.lineWidth = lineWidth;
	}

	/** Translucent coloured lines, drawn through walls when {@code throughWalls}. */
	public static RenderType lines(String name, boolean throughWalls, float lineWidth) {
		return new RenderType(name, GL11.GL_LINES, !throughWalls, lineWidth);
	}

	/** Translucent coloured quads, double-sided, drawn through walls when {@code throughWalls}. */
	public static RenderType filled(String name, boolean throughWalls) {
		return new RenderType(name, GL11.GL_QUADS, !throughWalls, 1.0F);
	}

	public String name() {
		return name;
	}

	int glMode() {
		return glMode;
	}

	boolean isDepthTested() {
		return depthTest;
	}

	boolean isLines() {
		return glMode == GL11.GL_LINES;
	}

	/** GL state for drawing this batch; {@link #clearRenderState} undoes it. */
	void setupRenderState() {
		GlStateManager.disableTexture();
		GlStateManager.disableLighting();
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
		GlStateManager.disableCull();
		GlStateManager.disableAlphaTest();
		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		if (depthTest) {
			GlStateManager.enableDepthTest();
			GlStateManager.depthFunc(GL11.GL_LEQUAL);
		} else {
			GlStateManager.disableDepthTest();
		}
		GlStateManager.depthMask(false);
		if (isLines()) GL11.glLineWidth(lineWidth);
		// pull lines and faces slightly towards the camera so they don't fight with the block surface
		GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
		GL11.glPolygonOffset(-1.0F, -10.0F);
	}

	void clearRenderState() {
		GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
		if (isLines()) GL11.glLineWidth(1.0F);
		GlStateManager.depthMask(true);
		GlStateManager.enableDepthTest();
		GlStateManager.depthFunc(GL11.GL_LEQUAL);
		GlStateManager.shadeModel(GL11.GL_FLAT);
		GlStateManager.enableAlphaTest();
		GlStateManager.enableCull();
		GlStateManager.disableBlend();
		GlStateManager.enableTexture();
	}

	@Override
	public String toString() {
		return "RenderType[" + name + "]";
	}

	/** Mojang's outline property, kept for source compatibility. */
	public enum OutlineProperty {
		NONE,
		IS_OUTLINE,
		AFFECTS_OUTLINE
	}
}

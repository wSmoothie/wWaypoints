package com.wwaypoints.legacy.render;

import com.wwaypoints.legacy.resources.ResourceLocation;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.resource.Identifier;
import org.lwjgl.opengl.GL11;

/**
 * 1.8.9 stand-in for Mojang's 1.20 {@code RenderSystem}: the calls wWaypoints makes, on fixed-function GL. Shaders
 * don't exist there, so "shader colour" is the GL colour and shader selection is ignored.
 */
public final class RenderSystem {
	private static final float[] SHADER_COLOR = {1.0F, 1.0F, 1.0F, 1.0F};
	private static ResourceLocation shaderTexture;

	private RenderSystem() {
	}

	public static void setShaderColor(float r, float g, float b, float a) {
		SHADER_COLOR[0] = r;
		SHADER_COLOR[1] = g;
		SHADER_COLOR[2] = b;
		SHADER_COLOR[3] = a;
		GlStateManager.color4f(r, g, b, a);
	}

	public static float[] getShaderColor() {
		return SHADER_COLOR.clone();
	}

	public static void setShaderTexture(int unit, ResourceLocation texture) {
		shaderTexture = texture;
		net.minecraft.client.Minecraft.getInstance().getTextureManager().bind(new Identifier(texture.getNamespace(), texture.getPath()));
	}

	public static ResourceLocation getShaderTexture(int unit) {
		return shaderTexture;
	}

	/** Fixed-function GL has no shaders; kept so callers compile. */
	public static void setShader(Object shader) {
	}

	public static Object getShader() {
		return null;
	}

	public static void enableBlend() {
		GlStateManager.enableBlend();
	}

	public static void disableBlend() {
		GlStateManager.disableBlend();
	}

	public static void defaultBlendFunc() {
		GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
	}

	public static void blendFuncSeparate(int srcColor, int dstColor, int srcAlpha, int dstAlpha) {
		GlStateManager.blendFuncSeparate(srcColor, dstColor, srcAlpha, dstAlpha);
	}

	public static void depthMask(boolean mask) {
		GlStateManager.depthMask(mask);
	}

	public static void enableDepthTest() {
		GlStateManager.enableDepthTest();
	}

	public static void disableDepthTest() {
		GlStateManager.disableDepthTest();
	}

	public static void enableScissor(int x, int y, int width, int height) {
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(x, y, width, height);
	}

	public static void disableScissor() {
		GL11.glDisable(GL11.GL_SCISSOR_TEST);
	}

	public static void clear(int mask, boolean ignoredOnMac) {
		GL11.glClear(mask);
	}
}

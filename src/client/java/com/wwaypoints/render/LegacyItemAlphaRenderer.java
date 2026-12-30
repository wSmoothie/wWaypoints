//? if <1.21.6 && !ornithe {
/*package com.wwaypoints.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

// Composites the finished native item, so hidden faces do not accumulate opacity.
// One reusable framebuffer preserves the caller's pose, clipping, lighting and pixel resolution.
public final class LegacyItemAlphaRenderer {
    private static RenderTarget scratch;
    private static RenderTarget drawingTarget;

    private LegacyItemAlphaRenderer() {}

    public static RenderTarget drawingTarget() { return drawingTarget; }

    public static void close() {
        if (scratch != null) scratch.destroyBuffers();
        scratch = null;
        drawingTarget = null;
    }

    static void render(GuiGraphics graphics, Minecraft minecraft, ItemStack item, int x, int y, int alpha) {
        if (alpha >= 255 || minecraft == null || drawingTarget != null) {
            graphics.renderItem(item, x, y);
            return;
        }
        graphics.flush();
        RenderTarget main = minecraft.getMainRenderTarget();
        try {
            if (scratch == null || scratch.width != main.width || scratch.height != main.height) {
                close();
                //? if >=1.21.5 {
                scratch = new TextureTarget("wWaypoints item opacity", main.width, main.height, true);
                //?} else if >=1.21.2 {
                scratch = new TextureTarget(main.width, main.height, true);
                //?} else {
                scratch = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
                //?}
            }
            clear();
            drawingTarget = scratch;
            //? if <1.21.5
            scratch.bindWrite(false);
            graphics.renderItem(item, x, y);
            graphics.flush();
        } finally {
            drawingTarget = null;
            //? if <1.21.5
            main.bindWrite(false);
        }
        LegacyItemAlphaComposite.draw(scratch, main, graphics.guiWidth(), graphics.guiHeight(), alpha);
    }

    private static void clear() {
        //? if >=1.21.5 {
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
            scratch.getColorTexture(), 0, scratch.getDepthTexture(), 1.0);
        //?} else {
        boolean scissor = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
        int[] box = new int[4];
        if (scissor) {
            org.lwjgl.opengl.GL11.glGetIntegerv(org.lwjgl.opengl.GL11.GL_SCISSOR_BOX, box);
            RenderSystem.disableScissor();
        }
        try {
            scratch.setClearColor(0, 0, 0, 0);
            //? if >=1.21.2
            scratch.clear();
            //? if <1.21.2
            scratch.clear(Minecraft.ON_OSX);
        } finally {
            if (scissor) RenderSystem.enableScissor(box[0], box[1], box[2], box[3]);
        }
        //?}
    }
}
*///?} elif ornithe {
/*package com.wwaypoints.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

// 1.8.9: the same scratch-framebuffer composite, in the stand-in layer since it drives 1.8.9's own render targets
public final class LegacyItemAlphaRenderer {
	private LegacyItemAlphaRenderer() {
	}

	public static void close() {
		com.wwaypoints.legacy.gui.ItemOpacity.close();
	}

	static void render(GuiGraphics graphics, Minecraft minecraft, ItemStack item, int x, int y, int alpha) {
		com.wwaypoints.legacy.gui.ItemOpacity.render(graphics, item, x, y, alpha);
	}
}
*///?}

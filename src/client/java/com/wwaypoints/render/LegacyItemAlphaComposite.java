//? if <1.21.6 && !ornithe {
/*package com.wwaypoints.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

final class LegacyItemAlphaComposite {
    private LegacyItemAlphaComposite() {}

    static void draw(RenderTarget source, RenderTarget destination, int width, int height, int alpha) {
        //? if >=1.21 {
        BufferBuilder vertices = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        //?} else {
        BufferBuilder vertices = Tesselator.getInstance().getBuilder();
        vertices.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        //?}
        vertex(vertices, 0, height, 0, 0, alpha);
        vertex(vertices, width, height, 1, 0, alpha);
        vertex(vertices, width, 0, 1, 1, alpha);
        vertex(vertices, 0, 0, 0, 1, alpha);
        //? if >=1.21.5 {
        gpuDraw(vertices, source, destination, alpha);
        //?} else {
        glDraw(vertices, source, alpha);
        //?}
    }

    private static void vertex(BufferBuilder vertices, float x, float y, float u, float v, int alpha) {
        // Fade in ColorModulator, after old vanilla shaders apply their intrinsic alpha cutoff.
        // The framebuffer already contains premultiplied colors.
        //? if >=1.21 {
        vertices.addVertex(x, y, 0).setUv(u, v).setColor(255, 255, 255, 255);
        //?} else {
        vertices.vertex(x, y, 0).uv(u, v).color(255, 255, 255, 255).endVertex();
        //?}
    }

    //? if >=1.21.5 {
    private static final com.mojang.blaze3d.pipeline.RenderPipeline PIPELINE = com.mojang.blaze3d.pipeline.RenderPipeline.builder()
        .withLocation(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("wwaypoints", "pipeline/legacy_item_alpha"))
        .withVertexShader("core/position_tex_color").withFragmentShader("core/position_tex_color")
        .withSampler("Sampler0")
        .withUniform("ModelViewMat", com.mojang.blaze3d.shaders.UniformType.MATRIX4X4)
        .withUniform("ProjMat", com.mojang.blaze3d.shaders.UniformType.MATRIX4X4)
        .withUniform("ColorModulator", com.mojang.blaze3d.shaders.UniformType.VEC4)
        .withBlend(new com.mojang.blaze3d.pipeline.BlendFunction(
            com.mojang.blaze3d.platform.SourceFactor.ONE, com.mojang.blaze3d.platform.DestFactor.ONE_MINUS_SRC_ALPHA))
        .withDepthTestFunction(com.mojang.blaze3d.platform.DepthTestFunction.NO_DEPTH_TEST)
        .withDepthWrite(false).withCull(false)
        .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS).build();

    private static void gpuDraw(BufferBuilder vertices, RenderTarget source, RenderTarget destination, int alpha) {
        float[] previousColor = RenderSystem.getShaderColor().clone();
        float fade = alpha / 255F;
        // 1.21.5 reapplies built-in uniforms from RenderSystem after pass uniforms.
        RenderSystem.setShaderColor(fade, fade, fade, fade);
        try (var mesh = vertices.buildOrThrow()) {
            var vertexBuffer = DefaultVertexFormat.POSITION_TEX_COLOR.uploadImmediateVertexBuffer(mesh.vertexBuffer());
            var indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
            try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                destination.getColorTexture(), java.util.OptionalInt.empty())) {
                pass.setPipeline(PIPELINE);
                pass.setVertexBuffer(0, vertexBuffer);
                pass.setIndexBuffer(indices.getBuffer(6), indices.type());
                pass.bindSampler("Sampler0", source.getColorTexture());
                pass.setUniform("ModelViewMat", RenderSystem.getModelViewMatrix());
                pass.setUniform("ProjMat", RenderSystem.getProjectionMatrix());
                pass.enableScissor(RenderSystem.SCISSOR_STATE);
                pass.drawIndexed(0, 6);
            }
        } finally {
            RenderSystem.setShaderColor(previousColor[0], previousColor[1], previousColor[2], previousColor[3]);
        }
    }
    //?} else {
    private static void glDraw(BufferBuilder vertices, RenderTarget source, int alpha) {
        boolean depth = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_DEPTH_TEST);
        boolean blend = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
        boolean depthWrite = org.lwjgl.opengl.GL11.glGetBoolean(org.lwjgl.opengl.GL11.GL_DEPTH_WRITEMASK);
        int sourceRgb = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL14.GL_BLEND_SRC_RGB);
        int destRgb = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL14.GL_BLEND_DST_RGB);
        int sourceAlpha = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL14.GL_BLEND_SRC_ALPHA);
        int destAlpha = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL14.GL_BLEND_DST_ALPHA);
        float[] color = RenderSystem.getShaderColor().clone();
        int texture = RenderSystem.getShaderTexture(0);
        var shader = RenderSystem.getShader();
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(org.lwjgl.opengl.GL11.GL_ONE, org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA,
                org.lwjgl.opengl.GL11.GL_ONE, org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA);
            float fade = alpha / 255F;
            RenderSystem.setShaderColor(fade, fade, fade, fade);
            RenderSystem.setShaderTexture(0, source.getColorTextureId());
            //? if >=1.21.2
            RenderSystem.setShader(net.minecraft.client.renderer.CoreShaders.POSITION_TEX_COLOR);
            //? if <1.21.2
            RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);
            //? if >=1.21
            com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(vertices.buildOrThrow());
            //? if <1.21
            com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(vertices.end());
        } finally {
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            //? if >=1.21.2
            RenderSystem.setShader(shader);
            //? if <1.21.2
            RenderSystem.setShader(() -> shader);
            RenderSystem.blendFuncSeparate(sourceRgb, destRgb, sourceAlpha, destAlpha);
            if (!blend) RenderSystem.disableBlend();
            RenderSystem.depthMask(depthWrite);
            if (depth) RenderSystem.enableDepthTest();
        }
    }
    //?}
}
*///?}

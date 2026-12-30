//? if (neoforge && >=1.20.2 && <1.20.4) || (forge && <1.21) {
/*package com.wwaypoints.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.wwaypoints.client.compat.PoseScissorScreens;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Avoids legacy loader module boundaries that cannot resolve Mixin's generated Args subclass.
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsScissorRedirectMixin {
	@Shadow @Final private PoseStack pose;

	@Redirect(
		method = "enableScissor",
		at = @At(value = "NEW", target = "Lnet/minecraft/client/gui/navigation/ScreenRectangle;")
	)
	private ScreenRectangle wwaypoints$transformScissorByPose(int x, int y, int width, int height) {
		if (!PoseScissorScreens.active()) return new ScreenRectangle(x, y, width, height);
		Matrix4f matrix = this.pose.last().pose();
		Vector4f a = new Vector4f(x, y, 0.0F, 1.0F).mul(matrix);
		Vector4f b = new Vector4f(x + width, y, 0.0F, 1.0F).mul(matrix);
		Vector4f c = new Vector4f(x, y + height, 0.0F, 1.0F).mul(matrix);
		Vector4f d = new Vector4f(x + width, y + height, 0.0F, 1.0F).mul(matrix);
		float minX = Math.min(Math.min(a.x, b.x), Math.min(c.x, d.x));
		float minY = Math.min(Math.min(a.y, b.y), Math.min(c.y, d.y));
		float maxX = Math.max(Math.max(a.x, b.x), Math.max(c.x, d.x));
		float maxY = Math.max(Math.max(a.y, b.y), Math.max(c.y, d.y));
		int transformedX = (int)Math.floor(minX);
		int transformedY = (int)Math.floor(minY);
		return new ScreenRectangle(
			transformedX,
			transformedY,
			Math.max(0, (int)Math.ceil(maxX) - transformedX),
			Math.max(0, (int)Math.ceil(maxY) - transformedY)
		);
	}
}
*///?}

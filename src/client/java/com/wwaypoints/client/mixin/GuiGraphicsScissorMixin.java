//? if <1.21.4 {
/*package com.wwaypoints.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.wwaypoints.client.compat.PoseScissorScreens;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

// Backports Minecraft 1.21.4's pose-aware scissor behavior for the screens that expect it.
@Mixin(GuiGraphics.class)
public abstract class GuiGraphicsScissorMixin {
	@Shadow @Final private PoseStack pose;

	@ModifyArgs(
		method = "enableScissor",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/navigation/ScreenRectangle;<init>(IIII)V")
	)
	private void wwaypoints$transformScissorByPose(Args args) {
		if (!PoseScissorScreens.active()) return;
		int x = args.get(0);
		int y = args.get(1);
		int width = args.get(2);
		int height = args.get(3);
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

		args.set(0, transformedX);
		args.set(1, transformedY);
		args.set(2, Math.max(0, (int)Math.ceil(maxX) - transformedX));
		args.set(3, Math.max(0, (int)Math.ceil(maxY) - transformedY));
	}
}
*///?}

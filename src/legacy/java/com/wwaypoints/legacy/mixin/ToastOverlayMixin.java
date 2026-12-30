package com.wwaypoints.legacy.mixin;

import com.wwaypoints.client.screen.UiToast;
import com.wwaypoints.client.screen.UiToastRenderer;
import com.wwaypoints.legacy.gui.GuiGraphics;
import net.minecraft.client.gui.ToastGui;
import net.minecraft.stat.achievement.AchievementStat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.8.9 counterpart of ToastOverlayMixin: wWaypoints' notices are drawn once per frame right after the game's own
 * popup (achievements and tutorial hints), stacked below it while it shows, over the HUD and any open screen.
 */
@Mixin(ToastGui.class)
public abstract class ToastOverlayMixin {
	/** The game's popup is one 32-pixel panel at the top right. */
	private static final int POPUP_HEIGHT = 32;

	@Shadow private AchievementStat achievement;
	@Shadow private long startTime;

	@Inject(method = "render", at = @At("RETURN"))
	private void wwaypoints$renderNotices(CallbackInfo ci) {
		if (!UiToast.any()) return;
		boolean popupShown = achievement != null && startTime != 0L && net.minecraft.client.Minecraft.getInstance().player != null;
		GuiGraphics graphics = new GuiGraphics(net.minecraft.client.Minecraft.getInstance());
		try {
			UiToastRenderer.render(graphics, popupShown ? POPUP_HEIGHT : 0);
		} finally {
			graphics.finish();
		}
	}
}

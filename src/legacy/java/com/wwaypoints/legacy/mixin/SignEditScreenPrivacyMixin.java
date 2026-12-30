package com.wwaypoints.legacy.mixin;

import com.wwaypoints.legacy.client.LegacySignText;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.client.gui.screen.game.SignEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.8.9 counterpart of SignTextPrivacyMixin: see {@link LegacySignText}. */
@Mixin(SignEditScreen.class)
public abstract class SignEditScreenPrivacyMixin {
	@Inject(method = "<init>", at = @At("TAIL"))
	private void wwaypoints$protectLines(SignBlockEntity sign, CallbackInfo ci) {
		if (sign == null || sign.lines == null) return;
		for (int i = 0; i < sign.lines.length; i++) {
			if (sign.lines[i] != null && LegacySignText.sensitive(sign.lines[i])) sign.lines[i] = LegacySignText.sanitize(sign.lines[i]);
		}
	}
}

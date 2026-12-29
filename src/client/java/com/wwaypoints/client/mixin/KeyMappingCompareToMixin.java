package com.wwaypoints.client.mixin;

import com.wwaypoints.client.ModKeybindings;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.class)
public class KeyMappingCompareToMixin {
	private static final String CATEGORY_WWAYPOINTS = "wwaypoints:wwaypoints";
	private static final String CATEGORY_CREATE_WAYPOINT = "wwaypoints:create_waypoint";

	@Inject(method = "compareTo(Lnet/minecraft/client/KeyMapping;)I", at = @At("HEAD"), cancellable = true)
	private void wwaypoints$sortSpecialModKeybinds(KeyMapping other, CallbackInfoReturnable<Integer> cir) {
		if (other == null) {
			return;
		}
		KeyMapping self = (KeyMapping) (Object) this;
		String selfName = self.getName();
		String otherName = other.getName();

		int selfCategoryOrder = wwaypoints$categoryOrder(self);
		int otherCategoryOrder = wwaypoints$categoryOrder(other);
		if (selfCategoryOrder >= 0 && otherCategoryOrder >= 0 && self.getCategory() != other.getCategory()) {
			cir.setReturnValue(Integer.compare(selfCategoryOrder, otherCategoryOrder));
			return;
		}

		int selfCreateOrder = ModKeybindings.createPresetKeyOrder(selfName);
		int otherCreateOrder = ModKeybindings.createPresetKeyOrder(otherName);
		if (selfCreateOrder >= 0 || otherCreateOrder >= 0) {
			if (selfCreateOrder >= 0 && otherCreateOrder >= 0) {
				cir.setReturnValue(Integer.compare(selfCreateOrder, otherCreateOrder));
			}
		}
	}

	private static int wwaypoints$categoryOrder(KeyMapping mapping) {
		//? if >=1.21.9 {
		if (mapping == null || mapping.getCategory() == null || mapping.getCategory().id() == null) {
			return -1;
		}
		return switch (mapping.getCategory().id().toString()) {
			case CATEGORY_WWAYPOINTS -> 0;
			case CATEGORY_CREATE_WAYPOINT -> 1;
			default -> -1;
		};
		//?} else {
		/*if (mapping == null || mapping.getCategory() == null) return -1;
		return switch (mapping.getCategory()) {
			case "key.categories.wwaypoints" -> 0;
			case "key.categories.wwaypoints.create_waypoint" -> 1;
			default -> -1;
		};
		*///?}
	}
}


package com.wwaypoints.client.screen;

import com.wwaypoints.client.mixin.EditBoxAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

final class CompatEditBox {
	private CompatEditBox() {
	}

	/** Grey, as newer versions draw every hint; before 1.21.9 an unstyled one looks like typed text. */
	static Component hint(String text) {
		return Component.literal(text).withStyle(ChatFormatting.DARK_GRAY);
	}

	static boolean isBordered(EditBox editBox) {
		if (editBox == null) return false;
		//? if >=1.20.2 {
		return editBox.isBordered();
		//?} else {
		/*return ((EditBoxAccessor) editBox).wwaypoints$isBordered();
		*///?}
	}
}

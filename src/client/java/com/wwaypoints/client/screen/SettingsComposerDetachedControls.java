package com.wwaypoints.client.screen;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;

final class SettingsComposerDetachedControls {
	private SettingsComposerDetachedControls() {
	}

	static int addWaypointName(
		Font font,
		int y,
		int rowH,
		int rowGap,
		boolean specialStylistActive,
		HopliteAppearanceScreen.Kind specialKind,
		Supplier<String> waypointName,
		Consumer<String> setWaypointName,
		ControlRowAdder rowAdder
	) {
		OffsetEditBox nameBox = new OffsetEditBox(font, 0, 0, 10, rowH, Component.literal("Waypoint Name"), 0)
			.withUiChrome()
			.withCompactChrome();
		nameBox.withDefault(defaultWaypointName(specialStylistActive, specialKind));
		nameBox.setMaxLength(64);
		nameBox.setBordered(false);
		nameBox.setHint(CompatEditBox.hint("Waypoint"));
		nameBox.setValue(waypointName.get());
		nameBox.setCursorPosition(0);
		nameBox.setHighlightPos(0);
		nameBox.setResponder(setWaypointName);
		String nameHint = specialStylistActive
			? switch (specialKind) {
				case DEATH -> "Death-only inserts: <status> becomes Latest/Old, <#> becomes the death number.";
				case SUPPLY_DROP -> "Supply-drop insert: <#> becomes the supply drop number.";
				default -> null;
			}
			: null;
		return rowAdder.add(y, rowH, rowGap, "Waypoint Name", nameHint, nameBox);
	}

	static String defaultWaypointName(boolean specialEditor, HopliteAppearanceScreen.Kind kind) {
		if (kind == null) return null;
		String template = SettingsSpecialAppearanceModel.defaultAppearance(kind).waypointName;
		return specialEditor ? template : SettingsSpecialAppearanceModel.previewName(kind, template);
	}

	static int addDeleteOnArrival(
		int y,
		int rowH,
		int rowGap,
		SectionHeaderAdder sectionHeaderAdder,
		ControlRowAdder rowAdder,
		BooleanSupplier getter,
		Consumer<Boolean> setter
	) {
		y += 8;
		y = sectionHeaderAdder.add(y, "Properties");
		return rowAdder.add(
			y,
			rowH,
			rowGap,
			"Delete on arrival",
			null,
			new ComposerSquareToggle(0, 0, rowH, rowH, getter, setter)
		);
	}

	interface ControlRowAdder {
		int add(int y, int rowH, int rowGap, String label, String description, AbstractWidget control);
	}

	interface SectionHeaderAdder {
		int add(int y, String title);
	}
}








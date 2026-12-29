package com.wwaypoints.client.screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public final class SettingsExtensions {
	private static final Map<Identifier, Entry> ENTRIES = new LinkedHashMap<>();
	private static final java.util.Set<Identifier> SEARCHABLE = new java.util.HashSet<>();
	private static final Map<SettingsScreen, Entry> ACTIVE = Collections.synchronizedMap(new WeakHashMap<>());

	private SettingsExtensions() {
	}

	/** Sidebar group heading used when an extension does not name its own. */
	public static final String DEFAULT_GROUP = "Integrations";

	public static void register(Identifier id, String label, Identifier icon, PageBuilder builder) {
		register(id, null, label, icon, builder);
	}

	/**
	 * Registers an extension page under a named sidebar group. Pages sharing a group share one heading; a null or
	 * blank group uses {@link #DEFAULT_GROUP}.
	 */
	public static void register(Identifier id, String group, String label, Identifier icon, PageBuilder builder) {
		if (id == null || label == null || label.isBlank() || builder == null) {
			return;
		}
		ENTRIES.put(id, new Entry(id, group, label, icon, builder));
	}

	/** Adds a registered page's rows to settings search. The builder then also runs while the index is built. */
	public static void makeSearchable(Identifier id) {
		SEARCHABLE.add(id);
	}

	static List<Entry> searchableEntries() {
		return ENTRIES.values().stream().filter(entry -> SEARCHABLE.contains(entry.id())).toList();
	}

	public static List<Entry> entries() {
		return List.copyOf(ENTRIES.values());
	}

	/** Creates the settings screen with the requested extension page selected. */
	public static Screen createScreen(Screen parent, Identifier id) {
		return createScreen(parent, id, true);
	}

	/** Creates the settings screen on an extension page, optionally skipping the opening animation. */
	public static Screen createScreen(Screen parent, Identifier id, boolean animateOpen) {
		Entry entry = ENTRIES.get(id);
		SettingsScreen screen = new SettingsScreen(parent, animateOpen);
		if (entry != null) {
			ACTIVE.put(screen, entry);
		}
		return screen;
	}

	@FunctionalInterface
	public interface PageBuilder {
		void build(PageContext context);
	}

	public record Entry(Identifier id, String group, String label, Identifier icon, PageBuilder builder) {
		public Entry {
			group = group == null || group.isBlank() ? DEFAULT_GROUP : group.trim();
		}

		public Entry(Identifier id, String label, Identifier icon, PageBuilder builder) {
			this(id, null, label, icon, builder);
		}

		void build(PageContext context) {
			builder.build(context);
		}
	}

	public static final class PageContext {
		private final SettingsScreen screen;
		private final int rowH;
		private final int rowGap;
		private int y;

		private PageContext(SettingsScreen screen, int startY, int rowH, int rowGap) {
			this.screen = screen;
			this.y = startY;
			this.rowH = rowH;
			this.rowGap = rowGap;
		}

		public Minecraft minecraft() {
			return Minecraft.getInstance();
		}

		public void refresh() {
			screen.init();
		}

		public void header(String text) {
			y = SettingsContentRows.addHeader(screen, y, text);
		}

		public void spacer(int gap) {
			y = SettingsContentRows.addSectionSpacer(screen, y, gap);
		}

		public void button(String label, String description, Component buttonLabel, Runnable action, boolean strong) {
			UiButton button = new UiButton(0, 0, 10, rowH, buttonLabel, action, strong);
			y = SettingsContentRows.addSettingRow(screen, y, rowH, rowGap, label, description, button);
		}

		public void toggle(String label, String description, BooleanSupplier getter, Consumer<Boolean> setter) {
			y = SettingsContentRows.addToggleRow(screen, y, rowH, rowGap, label, description, getter, setter, true);
		}

		public void toggle(String label, String description, BooleanSupplier getter, Consumer<Boolean> setter, BooleanSupplier enabled) {
			y = SettingsContentRows.addToggleRow(screen, y, rowH, rowGap, label, description, getter, setter, enabled);
		}

		/** A switch with a reset button beside its label. */
		public void toggle(String label, String description, BooleanSupplier getter, Consumer<Boolean> setter,
			BooleanSupplier enabled, boolean defaultValue) {
			y = SettingsContentRows.addToggleRow(screen, y, rowH, rowGap, label, description,
				SettingsDefaults.toggle(getter, defaultValue), setter, enabled);
		}

		/**
		 * A switch that shows a lock while the server restricts it. The saved choice is kept, so {@code effective}
		 * reports what is active now and {@code saved} what the player chose. The key is optional.
		 */
		public void serverToggle(String label, String description, BooleanSupplier effective, BooleanSupplier saved,
			Consumer<Boolean> setter, boolean defaultValue, BooleanSupplier allowedByServer, KeyMapping key) {
			BooleanSupplier getter = SettingsDefaults.toggle(effective, saved, defaultValue);
			BooleanSupplier enabled = new SettingsServerRestriction(allowedByServer);
			y = key == null
				? SettingsContentRows.addToggleRow(screen, y, rowH, rowGap, label, description, getter, setter, enabled)
				: SettingsContentRows.addToggleRowWithKeybindButton(screen, y, rowH, rowGap, label, description, getter,
					setter, enabled, key);
		}

		public void keybind(String label, String description, KeyMapping mapping, BooleanSupplier enabled) {
			y = SettingsContentRows.addKeybindRow(screen, y, rowH, rowGap, label, description, mapping);
			UiButton button = screen.keybindButtons.get(mapping);
			if (button != null) SettingsContentRows.bindContentWidgetActive(screen, button, enabled);
		}

		public void warning(String label, String text) {
			var layout = SettingsContentLayout.rowLayout(screen.panelLeft(), screen.panelRight(), screen.panelWidth(), 0, false);
			y += rowH + rowGap + SettingsContentRows.addRowText(screen, y, label, text, layout.innerX(), layout.innerW(),
				UiTheme.TEXT, 0xFFFF5555, rowH, null);
		}

		public void widget(String label, String description, AbstractWidget widget, BooleanSupplier enabled) {
			widget(label, description, widget);
			SettingsContentRows.bindContentWidgetActive(screen, widget, enabled);
		}

		public <T> void dropdown(
			String label,
			String description,
			List<T> values,
			T initialValue,
			Function<T, String> labeler,
			Consumer<T> onChanged
		) {
			dropdown(label, description, values, initialValue, labeler, onChanged, () -> true);
		}

		public <T> void dropdown(
			String label,
			String description,
			List<T> values,
			T initialValue,
			Function<T, String> labeler,
			Consumer<T> onChanged,
			BooleanSupplier enabled
		) {
			UiDropdown<T> dropdown = new UiDropdown<>(
				0,
				0,
				10,
				rowH,
				values != null ? new ArrayList<>(values) : List.of(),
				initialValue,
				labeler,
				onChanged
			);
			y = SettingsContentRows.addSettingRow(screen, y, rowH, rowGap, label, description, dropdown);
			SettingsContentRows.bindContentWidgetActive(screen, dropdown, enabled);
		}

		public void widget(String label, String description, AbstractWidget widget) {
			y = SettingsContentRows.addSettingRow(screen, y, rowH, rowGap, label, description, widget);
		}
	}

	static Entry active(SettingsScreen screen) {
		return screen != null ? ACTIVE.get(screen) : null;
	}

	static void activate(SettingsScreen screen, Entry entry) {
		ACTIVE.put(screen, entry);
	}

	static void clearActive(SettingsScreen screen) {
		if (screen != null) {
			ACTIVE.remove(screen);
		}
	}

	static void open(SettingsScreen screen, Entry entry) {
		if (screen == null || entry == null) {
			return;
		}
		SettingsSearchCoordinator.clearState(screen);
		screen.contentScroll = 0;
		screen.page = SettingsScreen.Page.GENERAL;
		ACTIVE.put(screen, entry);
		screen.init();
	}

	static void buildActive(SettingsScreen screen, int startY, int rowH, int rowGap) {
		Entry entry = active(screen);
		if (entry == null) {
			return;
		}
		screen.currentSectionHeader = entry.label();
		entry.build(new PageContext(screen, startY, rowH, rowGap));
	}
}

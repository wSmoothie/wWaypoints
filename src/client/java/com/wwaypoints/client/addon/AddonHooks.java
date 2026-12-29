package com.wwaypoints.client.addon;

import com.wwaypoints.client.KeybindModifierGuard;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Loader-neutral hooks for separate mods that require wWaypoints. Register from the add-on's own entrypoint; wWaypoints
 * supplies the native key, tick and HUD events. Settings pages use
 * {@link com.wwaypoints.client.screen.SettingsExtensions} and notices use {@link com.wwaypoints.client.screen.UiToast}.
 */
public final class AddonHooks {
	public static final String WTRAPPING = "wtrapping";
	private static final Set<String> ADDONS = ConcurrentHashMap.newKeySet();
	private static final List<KeyMapping> KEYS = new CopyOnWriteArrayList<>();
	private static final List<Consumer<Minecraft>> TICKS = new CopyOnWriteArrayList<>();
	private static final List<Supplier<Component>> HOTBAR_NOTICES = new CopyOnWriteArrayList<>();

	private AddonHooks() {
	}

	public static void register(String modId) {
		if (modId != null && !modId.isBlank()) ADDONS.add(modId);
	}

	public static boolean isRegistered(String modId) {
		return modId != null && ADDONS.contains(modId);
	}

	/** Call while mods initialize, before Minecraft reads its options. */
	public static KeyMapping registerKey(KeyMapping mapping) {
		KEYS.add(mapping);
		//? if fabric
		net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper.registerKeyBinding(mapping);
		return mapping;
	}

	/** Lets one add-on key work while other modifiers are held. It still needs a fresh press each time. */
	public static void acceptModifiers(KeyMapping mapping) {
		KeybindModifierGuard.setFreshPressMapping(mapping);
	}

	/** Runs every client tick, even when the server disables wWaypoints. Check the server policy yourself. */
	public static void onTick(Consumer<Minecraft> listener) {
		TICKS.add(listener);
	}

	/** Shows a line above the hotbar while the supplier returns text. */
	public static void addHotbarNotice(Supplier<Component> notice) {
		HOTBAR_NOTICES.add(notice);
	}

	public static Collection<KeyMapping> keys() {
		return List.copyOf(KEYS);
	}

	public static void tick(Minecraft client) {
		for (Consumer<Minecraft> listener : TICKS) listener.accept(client);
	}

	public static List<Component> hotbarNotices() {
		return HOTBAR_NOTICES.stream().map(Supplier::get).filter(java.util.Objects::nonNull).toList();
	}
}

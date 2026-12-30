package com.wwaypoints.legacy.fabric.api.client.keybinding.v1;

import com.wwaypoints.legacy.input.KeyMapping;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Stand-in for Fabric API's {@code KeyBindingHelper} on Ornithe: adds the binding to 1.8.9's list, so it appears in
 * the Controls screen and its saved key is read from options.txt. Bindings registered before the game's options exist
 * are added as soon as they do.
 */
public final class KeyBindingHelper {
	private static final List<KeyMapping> PENDING = new ArrayList<>();

	private KeyBindingHelper() {
	}

	public static KeyMapping registerKeyBinding(KeyMapping mapping) {
		synchronized (PENDING) {
			PENDING.add(mapping);
		}
		flush();
		return mapping;
	}

	/** Adds pending bindings once the game's options exist; called again from the client tick until then. */
	public static void flush() {
		net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
		GameOptions options = minecraft == null ? null : minecraft.options;
		if (options == null) return;
		List<KeyMapping> adding;
		synchronized (PENDING) {
			if (PENDING.isEmpty()) return;
			adding = new ArrayList<>(PENDING);
			PENDING.clear();
		}
		List<KeyBinding> bindings = new ArrayList<>(Arrays.asList(options.keyBindings));
		for (KeyMapping mapping : adding) {
			if (!bindings.contains(mapping.unwrap())) bindings.add(mapping.unwrap());
		}
		options.keyBindings = bindings.toArray(new KeyBinding[0]);
		options.load();
	}
}

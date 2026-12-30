package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.input.KeyMapping;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.options.KeyBinding;

import java.util.Map;
import java.util.WeakHashMap;

/** Presents 1.8.9's own key bindings (sneak and the rest) as {@link KeyMapping}s. */
final class LegacyKeyMappings {
	private static final Map<KeyBinding, KeyMapping> WRAPPED = new WeakHashMap<>();

	private LegacyKeyMappings() {
	}

	static KeyMapping wrap(KeyBinding binding) {
		synchronized (WRAPPED) {
			for (KeyMapping mapping : KeyMapping.all()) {
				if (mapping.unwrap() == binding) return mapping;
			}
			return WRAPPED.computeIfAbsent(binding, KeyMapping::existing);
		}
	}

	static KeyMapping[] all(GameOptions options) {
		KeyBinding[] bindings = options.keyBindings;
		KeyMapping[] mappings = new KeyMapping[bindings.length];
		for (int i = 0; i < bindings.length; i++) mappings[i] = wrap(bindings[i]);
		return mappings;
	}
}

package com.wwaypoints.legacy.client;

import com.wwaypoints.legacy.input.KeyMapping;
import net.minecraft.client.options.GameOptions;

import java.util.List;
import java.util.function.Supplier;

/** 1.8.9 stand-in for Mojang's {@code Options}: the few settings wWaypoints reads, from 1.8.9's game options. */
public final class Options implements com.wwaypoints.client.mixin.OptionsKeyMappingsAccessor {
	private final GameOptions options;
	public final KeyMapping keyShift;
	public KeyMapping[] keyMappings;

	Options(GameOptions options) {
		this.options = options;
		this.keyShift = LegacyKeyMappings.wrap(options.sneakKey);
		this.keyMappings = LegacyKeyMappings.all(options);
	}

	/** Replaces the game's binding list (wWaypoints adds and orders its own bindings this way). */
	@Override
	public void wwaypoints$setKeyMappings(KeyMapping[] mappings) {
		net.minecraft.client.options.KeyBinding[] bindings = new net.minecraft.client.options.KeyBinding[mappings.length];
		for (int i = 0; i < mappings.length; i++) bindings[i] = mappings[i].unwrap();
		options.keyBindings = bindings;
		keyMappings = mappings;
	}

	/** Follows the game's binding list when something else replaced it (Fabric-style registration, the Controls screen). */
	void refreshKeyMappings() {
		net.minecraft.client.options.KeyBinding[] bindings = options.keyBindings;
		boolean same = bindings.length == keyMappings.length;
		for (int i = 0; same && i < bindings.length; i++) same = keyMappings[i].unwrap() == bindings[i];
		if (!same) keyMappings = LegacyKeyMappings.all(options);
	}

	public GameOptions unwrap() {
		return options;
	}

	public OptionValue<Integer> fov() {
		return new OptionValue<>(() -> (int) options.fov);
	}

	public OptionValue<Integer> renderDistance() {
		return new OptionValue<>(() -> options.viewDistance);
	}

	/** 1.8.9 has no toggle-to-sneak setting. */
	public OptionValue<Boolean> toggleCrouch() {
		return new OptionValue<>(() -> false);
	}

	public void save() {
		options.save();
	}

	public void load() {
		options.load();
		keyMappings = LegacyKeyMappings.all(options);
	}

	/** Mojang's {@code OptionInstance}: read-only here. */
	public static final class OptionValue<T> {
		private final Supplier<T> value;

		OptionValue(Supplier<T> value) {
			this.value = value;
		}

		public T get() {
			return value.get();
		}

		public void set(T ignored) {
		}
	}

	static List<KeyMapping> mappings(GameOptions options) {
		return List.of(LegacyKeyMappings.all(options));
	}
}

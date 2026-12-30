package com.wwaypoints.legacy.input;

import com.wwaypoints.legacy.network.chat.Component;
import net.minecraft.client.options.KeyBinding;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.8.9 stand-in for Mojang's {@code KeyMapping}, backed by a real 1.8.9 {@link KeyBinding} so it shows up in the
 * game's Controls screen and is saved with the other bindings. Keys are GLFW numbers here and LWJGL 2 codes there.
 */
public class KeyMapping implements Comparable<KeyMapping> {
	private static final List<KeyMapping> ALL = new ArrayList<>();

	private final String name;
	private final String category;
	private final InputConstants.Key defaultKey;
	private final KeyBinding binding;
	/** Presses queued on this side, named like Mojang's field; 1.8.9's own count lives in the KeyBinding. */
	private int clickCount;

	public KeyMapping(String name, InputConstants.Type type, int key, String category) {
		this.name = name;
		this.category = category;
		this.defaultKey = type.getOrCreate(key);
		this.binding = new KeyBinding(name, toBindingCode(defaultKey), category);
		synchronized (ALL) {
			ALL.add(this);
		}
	}

	public KeyMapping(String name, int glfwKey, String category) {
		this(name, InputConstants.Type.KEYSYM, glfwKey, category);
	}

	private KeyMapping(KeyBinding existing) {
		this.name = existing.getName();
		this.category = existing.getCategory();
		this.defaultKey = fromBindingCode(existing.getDefaultKeyCode());
		this.binding = existing;
	}

	/** One of the game's own bindings (sneak, inventory, ...) presented as a mapping; not registered again. */
	public static KeyMapping existing(KeyBinding binding) {
		return new KeyMapping(binding);
	}

	public KeyBinding unwrap() {
		return binding;
	}

	public static List<KeyMapping> all() {
		synchronized (ALL) {
			return new ArrayList<>(ALL);
		}
	}

	/** The 1.8.9 binding code for a Mojang-style key (0 when 1.8.9 has no such key). */
	public static int toBindingCode(InputConstants.Key key) {
		return switch (key.getType()) {
			case MOUSE -> KeyCodes.mouseToBinding(key.getValue());
			case KEYSYM -> KeyCodes.toLwjgl(key.getValue());
			case SCANCODE -> 0;
		};
	}

	/** The Mojang-style key for a 1.8.9 binding code (keyboard codes are positive, mouse buttons negative). */
	public static InputConstants.Key fromBindingCode(int code) {
		if (code == 0) return InputConstants.UNKNOWN;
		if (KeyCodes.isMouseBinding(code)) return InputConstants.Type.MOUSE.getOrCreate(KeyCodes.bindingToMouse(code));
		return InputConstants.Type.KEYSYM.getOrCreate(KeyCodes.toGlfw(code));
	}

	public String getName() {
		return name;
	}

	public String getCategory() {
		return category;
	}

	public InputConstants.Key getDefaultKey() {
		return defaultKey;
	}

	/** The key currently bound (it may have been changed in the Controls screen). */
	public InputConstants.Key getKey() {
		return fromBindingCode(binding.getKeyCode());
	}

	public void setKey(InputConstants.Key key) {
		binding.setKeyCode(toBindingCode(key));
	}

	public boolean isDown() {
		return binding.isPressed();
	}

	/** This binding only, like Mojang's; {@code KeyBinding.set} would change whichever binding 1.8.9 keeps for the key. */
	public void setDown(boolean down) {
		((com.wwaypoints.legacy.mixin.KeyBindingStateAccessor) binding).wwaypoints$setPressed(down);
	}

	public boolean consumeClick() {
		if (clickCount > 0) {
			clickCount--;
			return true;
		}
		return binding.consumeClick();
	}

	public boolean isUnbound() {
		return binding.getKeyCode() == 0;
	}

	public boolean isDefault() {
		return getKey().equals(defaultKey);
	}

	public boolean matches(int glfwKey, int scancode) {
		InputConstants.Key key = getKey();
		return key.getType() == InputConstants.Type.KEYSYM && key.getValue() == glfwKey;
	}

	public boolean matchesMouse(int button) {
		InputConstants.Key key = getKey();
		return key.getType() == InputConstants.Type.MOUSE && key.getValue() == button;
	}

	public String saveString() {
		return getKey().getName();
	}

	public Component getTranslatedKeyMessage() {
		return getKey().getDisplayName();
	}

	public static void resetMapping() {
		KeyBinding.resetMapping();
	}

	/** Releases every key and drops queued presses, like Mojang's. */
	public static void releaseAll() {
		KeyBinding.releaseAll();
		synchronized (ALL) {
			for (KeyMapping mapping : ALL) mapping.clickCount = 0;
		}
	}

	@Override
	public int compareTo(KeyMapping other) {
		int byCategory = category.compareTo(other.category);
		return byCategory != 0 ? byCategory : name.compareTo(other.name);
	}
}

package com.wwaypoints.legacy.input;

import com.wwaypoints.legacy.glfw.GLFW;
import com.wwaypoints.legacy.network.chat.Component;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 1.8.9 stand-in for Mojang's {@code InputConstants}: keys are named and numbered the GLFW way, so saved bindings read
 * the same as on newer versions.
 */
public final class InputConstants {
	public static final Key UNKNOWN = Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_UNKNOWN);

	private InputConstants() {
	}

	/** The window argument is ignored: 1.8.9 has one display. */
	public static boolean isKeyDown(long window, int glfwKey) {
		return GLFW.glfwGetKey(window, glfwKey) == GLFW.GLFW_PRESS;
	}

	public static boolean isKeyDown(int glfwKey) {
		return isKeyDown(0L, glfwKey);
	}

	public static Key getKey(int glfwKey, int scancode) {
		return glfwKey == GLFW.GLFW_KEY_UNKNOWN ? Type.SCANCODE.getOrCreate(scancode) : Type.KEYSYM.getOrCreate(glfwKey);
	}

	/** Parses a saved name such as {@code key.keyboard.m} or {@code key.mouse.left}. */
	public static Key getKey(String name) {
		for (Type type : Type.values()) {
			Key key = type.byName.get(name);
			if (key != null) return key;
		}
		if (name.startsWith("key.keyboard.")) {
			// Mojang's names mostly match GLFW's constants; the Windows keys and the keypad are spelled differently
			String rest = name.substring("key.keyboard.".length()).toUpperCase(Locale.ROOT).replace('.', '_')
				.replace("_WIN", "_SUPER").replace("KEYPAD_", "KP_");
			try {
				return Type.KEYSYM.getOrCreate(GLFW.class.getField("GLFW_KEY_" + rest).getInt(null));
			} catch (ReflectiveOperationException e) {
				throw new IllegalArgumentException("Unknown key name: " + name);
			}
		}
		if (name.startsWith("key.mouse.")) {
			String rest = name.substring("key.mouse.".length());
			int button = switch (rest) {
				case "left" -> 0;
				case "right" -> 1;
				case "middle" -> 2;
				default -> Integer.parseInt(rest) - 1;
			};
			return Type.MOUSE.getOrCreate(button);
		}
		if (name.startsWith("scancode.")) return Type.SCANCODE.getOrCreate(Integer.parseInt(name.substring("scancode.".length())));
		throw new IllegalArgumentException("Unknown key name: " + name);
	}

	public enum Type {
		KEYSYM("key.keyboard"),
		SCANCODE("scancode"),
		MOUSE("key.mouse");

		private final String prefix;
		private final Map<Integer, Key> byValue = new ConcurrentHashMap<>();
		private final Map<String, Key> byName = new ConcurrentHashMap<>();

		Type(String prefix) {
			this.prefix = prefix;
		}

		public Key getOrCreate(int value) {
			return byValue.computeIfAbsent(value, v -> {
				Key key = new Key(this, v, nameOf(v));
				byName.put(key.getName(), key);
				return key;
			});
		}

		/** Mojang spells GLFW's KP_ keys "keypad" and its SUPER keys "win"; the rest is GLFW's name in lower case with dots. */
		static String mojangName(String glfwName) {
			String name = glfwName.startsWith("KP_") ? "KEYPAD_" + glfwName.substring(3) : glfwName;
			if (name.endsWith("_SUPER")) name = name.substring(0, name.length() - "SUPER".length()) + "WIN";
			return name.toLowerCase(Locale.ROOT).replace('_', '.');
		}

		private String nameOf(int value) {
			if (this == MOUSE) {
				return switch (value) {
					case 0 -> prefix + ".left";
					case 1 -> prefix + ".right";
					case 2 -> prefix + ".middle";
					default -> prefix + "." + (value + 1);
				};
			}
			if (this == SCANCODE) return prefix + "." + value;
			if (value == GLFW.GLFW_KEY_UNKNOWN) return "key.keyboard.unknown";
			for (java.lang.reflect.Field field : GLFW.class.getFields()) {
				if (!field.getName().startsWith("GLFW_KEY_") || field.getName().equals("GLFW_KEY_UNKNOWN")) continue;
				try {
					if (field.getInt(null) == value) {
						return prefix + "." + mojangName(field.getName().substring("GLFW_KEY_".length()));
					}
				} catch (IllegalAccessException ignored) {
				}
			}
			return prefix + ".unknown." + value;
		}
	}

	public static final class Key {
		private final Type type;
		private final int value;
		private final String name;

		private Key(Type type, int value, String name) {
			this.type = type;
			this.value = value;
			this.name = name;
		}

		public Type getType() {
			return type;
		}

		public int getValue() {
			return value;
		}

		public String getName() {
			return name;
		}

		/** Mojang's label: the character a key types, otherwise its readable name. */
		public Component getDisplayName() {
			if (this == UNKNOWN || value == GLFW.GLFW_KEY_UNKNOWN && type == Type.KEYSYM) return Component.literal("Not Bound");
			if (type == Type.MOUSE) {
				return Component.literal(switch (value) {
					case 0 -> "Left Button";
					case 1 -> "Right Button";
					case 2 -> "Middle Button";
					default -> "Button " + (value + 1);
				});
			}
			if (type == Type.SCANCODE) {
				// 1.8.9 stores a key LWJGL has no code for as the character it types, plus 256
				if (value >= 256) return Component.literal(String.valueOf((char) (value - 256)).toUpperCase(Locale.ROOT));
				String known = org.lwjgl.input.Keyboard.getKeyName(value);
				return Component.literal(known != null ? known : "Key " + value);
			}
			if (type == Type.KEYSYM) {
				// GLFW numbers keys by the character they type on a US layout
				if (value > GLFW.GLFW_KEY_SPACE && value <= GLFW.GLFW_KEY_GRAVE_ACCENT) return Component.literal(String.valueOf((char) value));
				if (value >= GLFW.GLFW_KEY_KP_0 && value <= GLFW.GLFW_KEY_KP_ADD) {
					return Component.literal(String.valueOf("0123456789./*-+".charAt(value - GLFW.GLFW_KEY_KP_0)));
				}
				if (value >= GLFW.GLFW_KEY_RIGHT && value <= GLFW.GLFW_KEY_UP) {
					return Component.literal(capitalize(name.substring(type.prefix.length() + 1)) + " Arrow");
				}
			}
			return Component.literal(capitalize(name.substring(type.prefix.length() + 1).replace('.', ' ')));
		}

		private static String capitalize(String text) {
			StringBuilder out = new StringBuilder();
			for (String word : text.split(" ")) {
				if (word.isEmpty()) continue;
				if (out.length() > 0) out.append(' ');
				out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
			}
			return out.toString();
		}

		@Override
		public String toString() {
			return name;
		}
	}
}

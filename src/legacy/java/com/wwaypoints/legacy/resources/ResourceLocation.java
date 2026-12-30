package com.wwaypoints.legacy.resources;

import java.util.Objects;

/**
 * 1.8.9 stand-in for Mojang's {@code ResourceLocation} (the shared code's {@code Identifier}, renamed by the
 * pre-1.21.11 replacements). Converted to the game's own resource location where textures are bound.
 */
public final class ResourceLocation implements Comparable<ResourceLocation> {
	public static final String DEFAULT_NAMESPACE = "minecraft";

	private final String namespace;
	private final String path;

	/** The pre-1.21 public constructor; throws on invalid characters, like Mojang's. */
	public ResourceLocation(String namespace, String path) {
		validate(namespace, path);
		this.namespace = namespace;
		this.path = path;
	}

	/** {@code namespace:path}, or {@code minecraft:path}. */
	public ResourceLocation(String location) {
		this(namespaceOf(location), pathOf(location));
	}

	public static ResourceLocation fromNamespaceAndPath(String namespace, String path) {
		return new ResourceLocation(namespace, path);
	}

	public static ResourceLocation withDefaultNamespace(String path) {
		return fromNamespaceAndPath(DEFAULT_NAMESPACE, path);
	}

	public static ResourceLocation parse(String location) {
		return new ResourceLocation(location);
	}

	public static ResourceLocation tryParse(String location) {
		if (location == null) return null;
		String namespace = namespaceOf(location);
		String path = pathOf(location);
		return isValidNamespace(namespace) && isValidPath(path) ? new ResourceLocation(namespace, path) : null;
	}

	public static ResourceLocation tryBuild(String namespace, String path) {
		return isValidNamespace(namespace) && isValidPath(path) ? new ResourceLocation(namespace, path) : null;
	}

	private static String namespaceOf(String location) {
		int colon = location.indexOf(':');
		return colon > 0 ? location.substring(0, colon) : DEFAULT_NAMESPACE;
	}

	private static String pathOf(String location) {
		int colon = location.indexOf(':');
		return colon >= 0 ? location.substring(colon + 1) : location;
	}

	private static void validate(String namespace, String path) {
		if (!isValidNamespace(namespace)) throw new IllegalArgumentException("Non [a-z0-9_.-] character in namespace of location: " + namespace + ":" + path);
		if (!isValidPath(path)) throw new IllegalArgumentException("Non [a-z0-9/._-] character in path of location: " + namespace + ":" + path);
	}

	public static boolean isValidNamespace(String namespace) {
		if (namespace == null || namespace.isEmpty()) return false;
		for (int i = 0; i < namespace.length(); i++) {
			char c = namespace.charAt(i);
			if (!(c == '_' || c == '-' || c == '.' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9')) return false;
		}
		return true;
	}

	public static boolean isValidPath(String path) {
		if (path == null) return false;
		for (int i = 0; i < path.length(); i++) {
			char c = path.charAt(i);
			if (!(c == '_' || c == '-' || c == '.' || c == '/' || c >= 'a' && c <= 'z' || c >= '0' && c <= '9')) return false;
		}
		return true;
	}

	public String getNamespace() {
		return namespace;
	}

	public String getPath() {
		return path;
	}

	public ResourceLocation withPath(String newPath) {
		return fromNamespaceAndPath(namespace, newPath);
	}

	public ResourceLocation withPrefix(String prefix) {
		return withPath(prefix + path);
	}

	public ResourceLocation withSuffix(String suffix) {
		return withPath(path + suffix);
	}

	public String toLanguageKey() {
		return namespace + "." + path;
	}

	public String toLanguageKey(String type) {
		return type + "." + toLanguageKey();
	}

	@Override
	public String toString() {
		return namespace + ":" + path;
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof ResourceLocation location && location.namespace.equals(namespace) && location.path.equals(path);
	}

	@Override
	public int hashCode() {
		return Objects.hash(namespace, path);
	}

	@Override
	public int compareTo(ResourceLocation other) {
		int byPath = path.compareTo(other.path);
		return byPath != 0 ? byPath : namespace.compareTo(other.namespace);
	}
}

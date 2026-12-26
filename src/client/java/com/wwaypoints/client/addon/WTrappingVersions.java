package com.wwaypoints.client.addon;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides which wTrapping versions work with this wWaypoints. The rule is one line in
 * {@code assets/wwaypoints/wtrapping-versions.txt}, such as {@code >=0.1.0 <0.3.0}; every part has to match.
 *
 * <p>wTrapping calls {@link #supports} by name before it changes anything, and stays off when this class is missing. So
 * keep this class and method as they are, and only ship them in a wWaypoints that no longer has Extras. This runs
 * before Minecraft's classes load, so it must not use them.
 */
public final class WTrappingVersions {
	private static final Pattern NUMBERS = Pattern.compile("\\d+");
	private static final Pattern PART = Pattern.compile("(>=|<=|>|<|=)(\\d+(?:\\.\\d+)*)");

	private WTrappingVersions() {
	}

	public static boolean supports(String version) {
		try (InputStream rule = WTrappingVersions.class.getResourceAsStream("/assets/wwaypoints/wtrapping-versions.txt")) {
			return rule != null && matches(version, new String(rule.readAllBytes(), StandardCharsets.UTF_8));
		} catch (IOException unreadable) {
			return false;
		}
	}

	/** An empty or mistyped rule matches nothing. */
	static boolean matches(String version, String rule) {
		if (version == null || !version.matches("\\d+(\\.\\d+)*([-+].*)?") || rule.isBlank()) return false;
		for (String part : rule.trim().split("\\s+")) {
			Matcher matcher = PART.matcher(part);
			if (!matcher.matches()) return false;
			int order = compare(version, matcher.group(2));
			boolean fits = switch (matcher.group(1)) {
				case ">=" -> order >= 0;
				case "<=" -> order <= 0;
				case ">" -> order > 0;
				case "<" -> order < 0;
				default -> order == 0;
			};
			if (!fits) return false;
		}
		return true;
	}

	private static int compare(String left, String right) {
		Matcher a = NUMBERS.matcher(left.split("[-+]", 2)[0]), b = NUMBERS.matcher(right);
		while (true) {
			boolean moreLeft = a.find(), moreRight = b.find();
			if (!moreLeft && !moreRight) return 0;
			int order = Integer.compare(moreLeft ? Integer.parseInt(a.group()) : 0, moreRight ? Integer.parseInt(b.group()) : 0);
			if (order != 0) return order;
		}
	}
}

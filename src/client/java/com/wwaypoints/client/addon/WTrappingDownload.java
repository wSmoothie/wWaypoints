package com.wwaypoints.client.addon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Finds the newest wTrapping on Modrinth for this loader and Minecraft version that {@link WTrappingVersions} accepts. */
final class WTrappingDownload {
	/**
	 * Modrinth's permanent ID for the wTrapping page. Never use the page name: someone else could take it, and their
	 * file would be installed. Tests pass an empty one to switch downloads off.
	 */
	static final String PROJECT_ID = "zB4gEeOl";
	private static final String API = "https://api.modrinth.com/v2/";
	private static final String CDN = "https://cdn.modrinth.com/";
	private static final Duration LIMIT = Duration.ofSeconds(10);
	private static final int MAX_BYTES = 10 * 1024 * 1024;
	private static final int MAX_TRIES = 3;
	private static final Pattern TOML_MOD = Pattern.compile(
		"modId\\s*=\\s*\"wtrapping\"\\s*version\\s*=\\s*\"([^\"]+)\"");

	record Jar(String name, byte[] bytes) {
	}

	private final String api;
	private final String cdn;
	private final String project;
	private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
	private final long deadline = System.nanoTime() + LIMIT.toNanos();

	WTrappingDownload() {
		this(API, CDN, PROJECT_ID);
	}

	WTrappingDownload(String api, String cdn, String project) {
		this.api = api;
		this.cdn = cdn;
		this.project = project;
	}

	/** Returns null when no published version fits. */
	Jar fetch(String loader, String minecraft, String waypoints) throws IOException {
		if (project.isEmpty()) return null;
		String loaders = loader.equals("quilt") ? "[\"quilt\",\"fabric\"]" : "[\"" + loader + "\"]";
		String query = "project/" + project + "/version?loaders=" + encode(loaders)
			+ "&game_versions=" + encode("[\"" + minecraft + "\"]");
		byte[] listing = get(api + query, waypoints);
		JsonArray versions = JsonParser.parseString(new String(listing, StandardCharsets.UTF_8)).getAsJsonArray();
		int tries = 0;
		for (JsonObject file : files(versions)) {
			if (tries++ == MAX_TRIES) break;
			String url = file.get("url").getAsString();
			if (!url.startsWith(cdn + "data/" + project + "/") || file.get("size").getAsLong() > MAX_BYTES) continue;
			byte[] bytes = get(url, waypoints);
			if (!sha512(bytes).equalsIgnoreCase(file.getAsJsonObject("hashes").get("sha512").getAsString())) {
				throw new IOException("The wTrapping download does not match its checksum");
			}
			if (WTrappingVersions.supports(wtrappingVersion(bytes))) return new Jar(safeName(file.get("filename").getAsString()), bytes);
		}
		return null;
	}

	/** Supported versions, newest first. Betas count only while there is no release. */
	private static List<JsonObject> files(JsonArray versions) {
		List<JsonObject> releases = new ArrayList<>(), others = new ArrayList<>();
		for (JsonElement element : versions) {
			JsonObject version = element.getAsJsonObject();
			if (!WTrappingVersions.supports(version.get("version_number").getAsString())) continue;
			for (JsonElement file : version.getAsJsonArray("files")) {
				if (!file.getAsJsonObject().get("primary").getAsBoolean()) continue;
				("release".equals(version.get("version_type").getAsString()) ? releases : others).add(file.getAsJsonObject());
			}
		}
		return releases.isEmpty() ? others : releases;
	}

	private byte[] get(String url, String waypoints) throws IOException {
		long left = deadline - System.nanoTime();
		if (left <= 0) throw new IOException("Modrinth took too long");
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofNanos(left))
			.header("User-Agent", "wWaypoints/" + waypoints).build();
		var pending = client.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
		try {
			// The request's own timeout stops at the headers; this one also covers the file.
			HttpResponse<byte[]> response = pending.get(left, TimeUnit.NANOSECONDS);
			if (response.statusCode() != 200) throw new IOException("Modrinth answered " + response.statusCode());
			return response.body();
		} catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new IOException(interrupted);
		} catch (ExecutionException | TimeoutException failure) {
			throw new IOException("Could not reach Modrinth", failure);
		} finally {
			pending.cancel(true);
		}
	}

	/** The version in the jar's own metadata, or null when it is not wTrapping. */
	static String wtrappingVersion(byte[] jar) throws IOException {
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
			for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
				String name = entry.getName();
				boolean fabric = name.equals("fabric.mod.json");
				if (!fabric && !name.equals("META-INF/mods.toml") && !name.equals("META-INF/neoforge.mods.toml")) continue;
				String text = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
				if (!fabric) {
					Matcher mod = TOML_MOD.matcher(text);
					return mod.find() ? mod.group(1) : null;
				}
				JsonObject mod = JsonParser.parseString(text).getAsJsonObject();
				return "wtrapping".equals(mod.get("id").getAsString()) ? mod.get("version").getAsString() : null;
			}
		}
		return null;
	}

	static String safeName(String name) {
		return name.matches("[A-Za-z0-9][A-Za-z0-9 ._+()\\-]{0,120}\\.jar") ? name : "wTrapping.jar";
	}

	private static String encode(String text) {
		return URLEncoder.encode(text, StandardCharsets.UTF_8);
	}

	static String sha512(byte[] bytes) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-512").digest(bytes));
		} catch (NoSuchAlgorithmException impossible) {
			throw new IllegalStateException(impossible);
		}
	}
}

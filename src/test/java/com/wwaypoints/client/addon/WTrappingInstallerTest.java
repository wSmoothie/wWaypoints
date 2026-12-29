package com.wwaypoints.client.addon;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

final class WTrappingInstallerTest {
    private static final String NAME = "wTrapping 1.jar";
    @TempDir Path gameDir;
    private HttpServer modrinth;
    private String base, listing = "[]", query;
    private byte[] served;

    @BeforeEach void startModrinth() throws Exception {
        modrinth = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        base = "http://127.0.0.1:" + modrinth.getAddress().getPort() + "/";
        modrinth.createContext("/", exchange -> {
            boolean file = exchange.getRequestURI().getPath().startsWith("/data/");
            if (!file) query = exchange.getRequestURI().getQuery();
            byte[] body = file ? served : listing.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) { out.write(body); }
        });
        modrinth.start();
        served = fabricJar("wtrapping", "0.1.0");
        listing = "[" + version("release", served) + "]";
    }

    @AfterEach void stopModrinth() {
        modrinth.stop(0);
    }

    @Test void extrasUserGetsTheJarOnceAndRemovingItSticks() throws Exception {
        config("wwaypoints/config/wwaypoints.json", "{\"extrasEnabled\":true,\"extrasRechecked\":true,\"nickHider\":true}");
        Path jar = install();
        assertEquals(gameDir.resolve("mods").resolve(NAME), jar);
        assertArrayEquals(served, Files.readAllBytes(jar));
        assertEquals("loaders=[\"fabric\"]&game_versions=[\"1.21.11\"]", query);
        assertEquals(List.of(NAME), mods());
        assertTrue(ExtrasHandoff.read(gameDir).nickHider);
        assertNull(install());
        Files.delete(jar);
        assertNull(install());
        assertEquals(List.of(), mods());
    }

    @Test void playersWithoutExtrasGetNothing() throws Exception {
        assertNull(install());
        config("wwaypoints/config/wwaypoints.json", "{\"extrasEnabled\":false,\"nickHider\":true}");
        assertNull(install());
        assertFalse(Files.exists(gameDir.resolve("mods")));
        assertFalse(Files.exists(ExtrasHandoff.path(gameDir)));
    }

    @Test void settingsFromTheOldLocationCount() throws Exception {
        config("config/wwaypoints.json", "{\"nickHider\":true}");
        assertNotNull(install());
    }

    @Test void anExistingOrSwitchedOffCopyIsLeftAlone() throws Exception {
        config("wwaypoints/config/wwaypoints.json", "{\"nickHider\":true}");
        config("mods/wtrapping-0.2.jar.disabled", "mine");
        assertNull(install());
        assertEquals(List.of("wtrapping-0.2.jar.disabled"), mods());
        assertTrue(ExtrasHandoff.read(gameDir).installed);
    }

    @Test void settingsAlreadyImportedAreNotInstalledAgain() throws Exception {
        var data = new ExtrasHandoff.Data();
        data.imported = true;
        ExtrasHandoff.write(gameDir, data);
        assertNull(install());
    }

    @Test void aDamagedOrForeignFileIsRefusedAndTriedAgainLater() throws Exception {
        extrasOn();
        byte[] good = served;
        served = "damaged".getBytes();
        assertThrows(IOException.class, this::install);
        served = fabricJar("somethingelse", "0.1.0");
        listing = "[" + version("release", served) + "]";
        assertNull(install());
        listing = "[" + version("release", served).replace(base, "http://example.invalid/") + "]";
        assertNull(install());
        assertEquals(List.of(), mods());
        assertFalse(ExtrasHandoff.read(gameDir).installed);
        served = good;
        listing = "[" + version("release", served) + "]";
        assertNotNull(install());
    }

    @Test void aVersionThisWaypointsDoesNotSupportIsSkipped() throws Exception {
        extrasOn();
        served = fabricJar("wtrapping", "0.0.9");
        listing = "[" + version("release", served) + "]";
        assertNull(install());
        assertEquals(List.of(), mods());
    }

    @Test void nothingIsPublishedOrConfiguredYet() throws Exception {
        extrasOn();
        listing = "[]";
        assertNull(install());
        assertNull(WTrappingInstaller.install(gameDir, "fabric", "1.21.11", "0.9.3", new WTrappingDownload(base, base, "")));
        assertFalse(ExtrasHandoff.read(gameDir).installed);
    }

    @Test void betasOnlyCountWithoutARelease() throws Exception {
        extrasOn();
        listing = "[" + version("beta", served).replace(NAME, "beta.jar") + "," + version("release", served) + "]";
        assertEquals(NAME, install().getFileName().toString());
    }

    @Test void versionsAndNamesAreReadFromEveryLoader() throws Exception {
        String toml = "[[mods]]\nmodId=\"wtrapping\"\nversion=\"0.1.0\"\n[[dependencies.wtrapping]]\nmodId=\"wwaypoints\"\n";
        assertEquals("0.1.0", WTrappingDownload.wtrappingVersion(jar("META-INF/neoforge.mods.toml", toml)));
        assertEquals("0.1.0", WTrappingDownload.wtrappingVersion(jar("META-INF/mods.toml", toml)));
        assertNull(WTrappingDownload.wtrappingVersion(jar("META-INF/mods.toml", toml.replace("[[mods]]\nmodId=\"wtrapping\"", ""))));
        assertEquals("wTrapping 0.1.0 Fabric 1.20-1.20.1.jar", WTrappingDownload.safeName("wTrapping 0.1.0 Fabric 1.20-1.20.1.jar"));
        assertEquals("wTrapping.jar", WTrappingDownload.safeName("../evil.jar"));
    }

    @Test void theRuleDecidesWhichVersionsWork() {
        assertTrue(WTrappingVersions.supports("0.1.0"), "The shipped rule must be readable");
        assertFalse(WTrappingVersions.supports(null));
        assertTrue(WTrappingVersions.matches("0.2", ">=0.1.0 <0.3.0"));
        assertFalse(WTrappingVersions.matches("0.3.0", ">=0.1.0 <0.3.0"));
        assertTrue(WTrappingVersions.matches("0.10.0", ">0.9.2"));
        assertTrue(WTrappingVersions.matches("0.1.0+1.21.11", "=0.1.0\r\n"));
        assertFalse(WTrappingVersions.matches("0.1.0", ""));
        assertFalse(WTrappingVersions.matches("0.1.0", "0.1.0 or newer"));
    }

    private void extrasOn() throws Exception {
        config("wwaypoints/config/wwaypoints.json", "{\"nickHider\":true}");
    }

    private Path install() throws Exception {
        return WTrappingInstaller.install(gameDir, "fabric", "1.21.11", "0.9.3", new WTrappingDownload(base, base, "abc"));
    }

    private String version(String type, byte[] file) {
        return "{\"version_number\":\"0.1.0\",\"version_type\":\"" + type + "\",\"files\":[{\"primary\":true,\"filename\":\"" + NAME + "\",\"size\":" + file.length
            + ",\"url\":\"" + base + "data/abc/versions/1/file.jar\",\"hashes\":{\"sha512\":\"" + WTrappingDownload.sha512(file) + "\"}}]}";
    }

    private static byte[] fabricJar(String id, String version) throws IOException {
        return jar("fabric.mod.json", "{\"id\":\"" + id + "\",\"version\":\"" + version + "\"}");
    }

    private static byte[] jar(String name, String text) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return bytes.toByteArray();
    }

    private void config(String path, String text) throws Exception {
        Path file = gameDir.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private List<String> mods() throws Exception {
        try (var files = Files.list(gameDir.resolve("mods"))) {
            return files.map(file -> file.getFileName().toString()).toList();
        }
    }
}

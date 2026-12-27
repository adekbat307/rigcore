package com.mtkai.nativeui.audit;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static com.mtkai.nativeui.TestRunner.assertFalse;
import static com.mtkai.nativeui.TestRunner.assertTrue;

public final class AntiSlopAuditTest {

    private static final Path PROJECT_ROOT = Paths.get("/storage/emulated/0/Documents/ExtremeManager2");
    private static final Path APP_MAIN = PROJECT_ROOT.resolve("app/src/main");

    private static final List<String> FORBIDDEN_COLORS = Arrays.asList(
            "32d74b", "2bd94e", "00bcd4", "a855f7", "8b5cf6", "6366f1", "7c3aed"
    );

    private static final List<String> BANNED_SDKS = Arrays.asList(
            "admob", "mobileads", "ad_id", "firebase", "mlkit", "xposed"
    );

    private AntiSlopAuditTest() {
    }

    public static void testAllUiModulesExistAndHaveNoSlopColorsOrEmojis() throws Exception {
        String[] requiredFiles = {
                "java/com/mtkai/nativeui/core/PermissionHelper.java",
                "java/com/mtkai/nativeui/core/ThemeCatalog.java",
                "java/com/mtkai/nativeui/hardware/ThermalStressEngine.java",
                "java/com/mtkai/nativeui/ui/UiComponents.java",
                "java/com/mtkai/nativeui/ui/DashboardTabView.java",
                "java/com/mtkai/nativeui/ui/HardwareTabView.java",
                "java/com/mtkai/nativeui/ui/GameSpaceTabView.java",
                "java/com/mtkai/nativeui/ui/ModulesTabView.java",
                "java/com/mtkai/nativeui/ui/MainActivity.java"
        };
        for (String rel : requiredFiles) {
            File f = APP_MAIN.resolve(rel).toFile();
            assertTrue(f.exists() && f.length() > 400);
        }

        List<Path> files = collectSourceFiles(APP_MAIN);
        assertTrue(files.size() >= 20);

        for (Path p : files) {
            String content = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
            String lower = content.toLowerCase(Locale.US);

            for (String hex : FORBIDDEN_COLORS) {
                assertFalse(lower.contains("#" + hex) || lower.contains("0xff" + hex));
            }
            for (String banned : BANNED_SDKS) {
                assertFalse(lower.contains(banned));
            }
            for (int i = 0; i < content.length(); ) {
                int cp = content.codePointAt(i);
                i += Character.charCount(cp);
                boolean isEmoji = (cp >= 0x1F300 && cp <= 0x1FAFF) || (cp >= 0x2600 && cp <= 0x27BF);
                assertFalse(isEmoji);
            }
        }
    }

    public static void testManifestAndEdgeToEdgeInsetsInvariants() throws Exception {
        String manifest = new String(
                Files.readAllBytes(APP_MAIN.resolve("AndroidManifest.xml")), StandardCharsets.UTF_8
        );
        assertTrue(manifest.contains("package=\"com.mtkai.nativeui\""));
        assertTrue(manifest.contains("android:versionCode=\"210\""));
        assertTrue(manifest.contains("android:versionName=\"2.1.0\""));
        assertTrue(manifest.contains("MinimalLauncherActivity"));
        assertTrue(manifest.contains("android:enabled=\"false\""));
        assertTrue(com.mtkai.nativeui.core.ThemeCatalog.allThemes().size() == 6);

        String themeTokens = new String(
                Files.readAllBytes(APP_MAIN.resolve("java/com/mtkai/nativeui/core/ThemeTokens.java")),
                StandardCharsets.UTF_8
        );
        assertTrue(themeTokens.contains("setOnApplyWindowInsetsListener"));
        assertTrue(themeTokens.contains("WindowInsets.Type.systemBars()"));
        assertTrue(themeTokens.contains("WindowInsets.Type.displayCutout()"));
        assertTrue(themeTokens.contains("WindowInsets.Type.ime()"));

        String mainAct = new String(
                Files.readAllBytes(APP_MAIN.resolve("java/com/mtkai/nativeui/ui/MainActivity.java")),
                StandardCharsets.UTF_8
        );
        assertTrue(mainAct.contains("ThemeTokens.applyEdgeToEdge"));
        assertTrue(mainAct.contains("DashboardTabView"));
        assertTrue(mainAct.contains("HardwareTabView"));
        assertTrue(mainAct.contains("GameSpaceTabView"));
        assertTrue(mainAct.contains("ModulesTabView"));

        String launcherAct = new String(
                Files.readAllBytes(APP_MAIN.resolve("java/com/mtkai/nativeui/launcher/MinimalLauncherActivity.java")),
                StandardCharsets.UTF_8
        );
        assertTrue(launcherAct.contains("ThemeTokens.applyEdgeToEdge"));

        String accCfg = new String(
                Files.readAllBytes(APP_MAIN.resolve("res/xml/accessibility_service_config.xml")),
                StandardCharsets.UTF_8
        );
        assertTrue(accCfg.contains("typeWindowsChanged"));
        assertTrue(accCfg.contains("flagRetrieveInteractiveWindows"));
        assertTrue(accCfg.contains("canRetrieveWindowContent=\"true\""));
    }

    private static List<Path> collectSourceFiles(Path root) throws Exception {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> s = Files.walk(root)) {
            s.filter(Files::isRegularFile).forEach(p -> {
                String n = p.getFileName().toString().toLowerCase(Locale.US);
                if (n.endsWith(".java") || n.endsWith(".xml")) {
                    out.add(p);
                }
            });
        }
        return out;
    }
}

package io.github.adekbat307.rigcore.audit;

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

import static io.github.adekbat307.rigcore.TestRunner.assertFalse;
import static io.github.adekbat307.rigcore.TestRunner.assertTrue;

public final class AntiSlopAuditTest {

    private static final Path PROJECT_ROOT = resolveProjectRoot();
    private static final Path APP_MAIN = PROJECT_ROOT.resolve("app/src/main");

    private static final List<String> FORBIDDEN_COLORS = Arrays.asList(
            "32d74b", "2bd94e", "00bcd4", "a855f7", "8b5cf6", "6366f1", "7c3aed"
    );

    private static final List<String> BANNED_SDKS = Arrays.asList(
            "admob", "mobileads", "ad_id", "firebase", "mlkit", "xposed"
    );

    private AntiSlopAuditTest() {
    }

    private static Path resolveProjectRoot() {
        String prop = System.getProperty("rigcore.project.root");
        if (prop != null && !prop.trim().isEmpty()) {
            return Paths.get(prop.trim()).toAbsolutePath();
        }
        return Paths.get("").toAbsolutePath();
    }

    public static void testAllUiModulesExistAndHaveNoSlopColorsOrEmojis() throws Exception {
        String[] requiredFiles = {
                "java/io/github/adekbat307/rigcore/core/PermissionHelper.java",
                "java/io/github/adekbat307/rigcore/core/PresetCatalog.java",
                "java/io/github/adekbat307/rigcore/core/ReferenceCatalog.java",
                "java/io/github/adekbat307/rigcore/core/ThemeCatalog.java",
                "java/io/github/adekbat307/rigcore/hardware/ExperimentalTweaksEngine.java",
                "java/io/github/adekbat307/rigcore/hardware/StorageMemoryTouchEngine.java",
                "java/io/github/adekbat307/rigcore/hardware/SystemTweaksEngine.java",
                "java/io/github/adekbat307/rigcore/hardware/ThermalControlEngine.java",
                "java/io/github/adekbat307/rigcore/hardware/ThermalStressEngine.java",
                "java/io/github/adekbat307/rigcore/ui/PerformanceGaugeView.java",
                "java/io/github/adekbat307/rigcore/ui/UiComponents.java",
                "java/io/github/adekbat307/rigcore/ui/DashboardTabView.java",
                "java/io/github/adekbat307/rigcore/ui/HardwareTabView.java",
                "java/io/github/adekbat307/rigcore/ui/GameSpaceTabView.java",
                "java/io/github/adekbat307/rigcore/ui/ModulesTabView.java",
                "java/io/github/adekbat307/rigcore/ui/ManualTabView.java",
                "java/io/github/adekbat307/rigcore/ui/MainActivity.java"
        };
        for (String rel : requiredFiles) {
            File f = APP_MAIN.resolve(rel).toFile();
            assertTrue(f.exists() && f.length() > 400, "Missing required source: " + rel);
        }

        List<Path> files = collectSourceFiles(APP_MAIN);
        assertTrue(files.size() >= 20);

        for (Path p : files) {
            String content = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
            String lower = content.toLowerCase(Locale.US);

            assertFalse(lower.contains("com.mtkai.nativeui"), "Stale package ID in " + p);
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

    public static void testManifestLicenseAndEdgeToEdgeInsetsInvariants() throws Exception {
        String manifest = new String(
                Files.readAllBytes(APP_MAIN.resolve("AndroidManifest.xml")), StandardCharsets.UTF_8
        );
        assertTrue(manifest.contains("package=\"io.github.adekbat307.rigcore\""));
        assertTrue(manifest.contains("android:versionCode=\"250\""));
        assertTrue(manifest.contains("android:versionName=\"0.1-beta\""));
        assertTrue(manifest.contains("MinimalLauncherActivity"));
        assertTrue(manifest.contains("android:enabled=\"false\""));
        assertTrue(io.github.adekbat307.rigcore.core.ThemeCatalog.allThemes().size() == 6);
        assertTrue(io.github.adekbat307.rigcore.core.ThemeCatalog.SurfaceStyle.values().length == 2);
        assertTrue(Files.exists(APP_MAIN.resolve("res/font/font_inter.ttf")));
        assertTrue(Files.exists(APP_MAIN.resolve("res/font/font_jetbrains_mono.ttf")));

        Path licensePath = PROJECT_ROOT.resolve("LICENSE");
        assertTrue(Files.exists(licensePath), "LICENSE file must exist");
        String license = new String(Files.readAllBytes(licensePath), StandardCharsets.UTF_8);
        assertTrue(license.contains("GNU GENERAL PUBLIC LICENSE"));
        assertTrue(license.contains("Version 3, 29 June 2007"));

        Path readmePath = PROJECT_ROOT.resolve("README.md");
        assertTrue(Files.exists(readmePath), "README.md must exist");
        String readme = new String(Files.readAllBytes(readmePath), StandardCharsets.UTF_8);
        assertTrue(readme.contains("RigCore"));
        assertTrue(readme.contains("GPL-3.0"));

        String themeTokens = new String(
                Files.readAllBytes(APP_MAIN.resolve("java/io/github/adekbat307/rigcore/core/ThemeTokens.java")),
                StandardCharsets.UTF_8
        );
        assertTrue(themeTokens.contains("setOnApplyWindowInsetsListener"));
        assertTrue(themeTokens.contains("WindowInsets.Type.systemBars()"));
        assertTrue(themeTokens.contains("WindowInsets.Type.displayCutout()"));
        assertTrue(themeTokens.contains("WindowInsets.Type.ime()"));

        String mainAct = new String(
                Files.readAllBytes(APP_MAIN.resolve("java/io/github/adekbat307/rigcore/ui/MainActivity.java")),
                StandardCharsets.UTF_8
        );
        assertTrue(mainAct.contains("ThemeTokens.applyEdgeToEdge"));
        assertTrue(mainAct.contains("DashboardTabView"));
        assertTrue(mainAct.contains("HardwareTabView"));
        assertTrue(mainAct.contains("GameSpaceTabView"));
        assertTrue(mainAct.contains("ModulesTabView"));
        assertTrue(mainAct.contains("ManualTabView"));
        assertTrue(Files.exists(APP_MAIN.resolve("res/drawable/ic_manual.xml")));

        String launcherAct = new String(
                Files.readAllBytes(APP_MAIN.resolve("java/io/github/adekbat307/rigcore/launcher/MinimalLauncherActivity.java")),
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

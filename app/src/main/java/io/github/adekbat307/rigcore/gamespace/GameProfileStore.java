package io.github.adekbat307.rigcore.gamespace;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GameProfileStore {

    private final File storageFile;

    public GameProfileStore(File storageFile) {
        this.storageFile = storageFile;
    }

    public synchronized List<GameModels.GameProfile> loadAll() {
        if (storageFile == null || !storageFile.exists()) {
            return new ArrayList<>();
        }
        try {
            byte[] bytes = Files.readAllBytes(storageFile.toPath());
            return new ArrayList<>(deserialize(new String(bytes, StandardCharsets.UTF_8)));
        } catch (IOException ignored) {
            return new ArrayList<>();
        }
    }

    public synchronized void save(GameModels.GameProfile profile) {
        if (profile == null || profile.packageName.isEmpty() || storageFile == null) {
            return;
        }
        List<GameModels.GameProfile> list = loadAll();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).packageName.equals(profile.packageName)) {
                list.set(i, profile);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            list.add(profile);
        }
        writeList(list);
    }

    public synchronized void remove(String packageName) {
        if (packageName == null || storageFile == null) {
            return;
        }
        List<GameModels.GameProfile> list = loadAll();
        list.removeIf(p -> packageName.equals(p.packageName));
        writeList(list);
    }

    public synchronized GameModels.GameProfile findByPackage(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return null;
        }
        for (GameModels.GameProfile p : loadAll()) {
            if (packageName.equals(p.packageName)) {
                return p;
            }
        }
        return null;
    }

    private void writeList(List<GameModels.GameProfile> list) {
        try {
            File parent = storageFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            File tmp = new File(storageFile.getParentFile(), storageFile.getName() + ".tmp");
            Files.write(tmp.toPath(), serialize(list).getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(tmp.toPath(), storageFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tmp.toPath(), storageFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) {
        }
    }

    public static String serialize(List<GameModels.GameProfile> profiles) {
        if (profiles == null || profiles.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < profiles.size(); i++) {
            if (i > 0) sb.append(',');
            GameModels.GameProfile p = profiles.get(i);
            sb.append('{');
            appendStr(sb, "packageName", p.packageName); sb.append(',');
            appendStr(sb, "label", p.label); sb.append(',');
            appendStr(sb, "perfPreset", p.perfPreset.name()); sb.append(',');
            appendStr(sb, "gpuMode", p.gpuMode.name()); sb.append(',');
            appendInt(sb, "customGpuOpp", p.customGpuOpp); sb.append(',');
            appendInt(sb, "refreshRateHz", p.refreshRateHz); sb.append(',');
            appendBool(sb, "pauseHyperCool", p.pauseHyperCool); sb.append(',');
            appendBool(sb, "autoHud", p.autoHud); sb.append(',');
            appendBool(sb, "dnd", p.dnd); sb.append(',');
            appendBool(sb, "clearRam", p.clearRam); sb.append(',');
            appendBool(sb, "bypassCharging", p.bypassCharging);
            sb.append('}');
        }
        sb.append(']');
        return sb.toString();
    }

    public static List<GameModels.GameProfile> deserialize(String json) {
        if (json == null) {
            return Collections.emptyList();
        }
        String s = json.trim();
        if (!s.startsWith("[") || !s.endsWith("]")) {
            return Collections.emptyList();
        }
        List<GameModels.GameProfile> out = new ArrayList<>();
        int idx = 1;
        int len = s.length() - 1;
        while (idx < len) {
            idx = skipWsAndCommas(s, idx, len);
            if (idx >= len) break;
            if (s.charAt(idx) != '{') {
                return Collections.emptyList();
            }
            int[] nextIdx = {idx + 1};
            Map<String, String> obj = parseObject(s, nextIdx, len);
            if (obj == null) {
                return Collections.emptyList();
            }
            idx = nextIdx[0];
            String pkg = obj.get("packageName");
            if (pkg != null && !pkg.isEmpty()) {
                out.add(new GameModels.GameProfile(
                        pkg,
                        obj.getOrDefault("label", pkg),
                        GameModels.PerfPreset.fromString(obj.get("perfPreset")),
                        GameModels.GpuMode.fromString(obj.get("gpuMode")),
                        parseInt(obj.get("customGpuOpp"), -1),
                        parseInt(obj.get("refreshRateHz"), 0),
                        parseBool(obj.get("pauseHyperCool"), true),
                        parseBool(obj.get("autoHud"), true),
                        parseBool(obj.get("dnd"), false),
                        parseBool(obj.get("clearRam"), true),
                        parseBool(obj.get("bypassCharging"), false)
                ));
            }
        }
        return out;
    }

    private static Map<String, String> parseObject(String s, int[] posRef, int limit) {
        Map<String, String> map = new LinkedHashMap<>();
        int p = posRef[0];
        while (p < limit) {
            p = skipWsAndCommas(s, p, limit);
            if (p >= limit) return null;
            if (s.charAt(p) == '}') {
                posRef[0] = p + 1;
                return map;
            }
            if (s.charAt(p) != '"') return null;
            posRef[0] = p;
            String key = parseString(s, posRef, limit);
            if (key == null) return null;
            p = skipWs(s, posRef[0], limit);
            if (p >= limit || s.charAt(p) != ':') return null;
            p = skipWs(s, p + 1, limit);
            if (p >= limit) return null;
            String val;
            if (s.charAt(p) == '"') {
                posRef[0] = p;
                val = parseString(s, posRef, limit);
                if (val == null) return null;
                p = posRef[0];
            } else {
                int start = p;
                while (p < limit && s.charAt(p) != ',' && s.charAt(p) != '}' && !Character.isWhitespace(s.charAt(p))) {
                    p++;
                }
                val = s.substring(start, p);
            }
            map.put(key, val);
        }
        return null;
    }

    private static String parseString(String s, int[] posRef, int limit) {
        int p = posRef[0];
        if (p >= limit || s.charAt(p) != '"') return null;
        p++;
        StringBuilder sb = new StringBuilder();
        while (p < limit) {
            char ch = s.charAt(p++);
            if (ch == '"') {
                posRef[0] = p;
                return sb.toString();
            }
            if (ch == '\\' && p < limit) {
                char esc = s.charAt(p++);
                switch (esc) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    default: sb.append(esc); break;
                }
            } else {
                sb.append(ch);
            }
        }
        return null;
    }

    private static int skipWs(String s, int p, int limit) {
        while (p < limit && Character.isWhitespace(s.charAt(p))) p++;
        return p;
    }

    private static int skipWsAndCommas(String s, int p, int limit) {
        while (p < limit && (Character.isWhitespace(s.charAt(p)) || s.charAt(p) == ',')) p++;
        return p;
    }

    private static void appendStr(StringBuilder sb, String k, String v) {
        sb.append('"').append(k).append("\":\"").append(escape(v != null ? v : "")).append('"');
    }

    private static void appendInt(StringBuilder sb, String k, int v) {
        sb.append('"').append(k).append("\":").append(v);
    }

    private static void appendBool(StringBuilder sb, String k, boolean v) {
        sb.append('"').append(k).append("\":").append(v);
    }

    private static String escape(String v) {
        StringBuilder sb = new StringBuilder(v.length());
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c >= 0x20) {
                        sb.append(c);
                    }
                    break;
            }
        }
        return sb.toString();
    }

    private static int parseInt(String s, int def) {
        if (s == null) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException ignored) {
            return def;
        }
    }

    private static boolean parseBool(String s, boolean def) {
        if (s == null) return def;
        if ("true".equalsIgnoreCase(s.trim())) return true;
        if ("false".equalsIgnoreCase(s.trim())) return false;
        return def;
    }
}

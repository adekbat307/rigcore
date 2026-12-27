package io.github.adekbat307.rigcore.launcher;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class LauncherFilter {

    public static final int MAX_PINS = 8;

    private LauncherFilter() {
    }

    public static final class AppEntry {
        public final String packageName;
        public final String label;

        public AppEntry(String packageName, String label) {
            this.packageName = packageName != null ? packageName : "";
            this.label = label != null ? label : this.packageName;
        }
    }

    public static List<AppEntry> filterAndSort(List<AppEntry> allApps, String query) {
        List<AppEntry> out = new ArrayList<>();
        if (allApps == null) {
            return out;
        }
        String q = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
        for (AppEntry app : allApps) {
            if (app == null) continue;
            if (q.isEmpty() || app.label.toLowerCase(Locale.ROOT).contains(q)) {
                out.add(app);
            }
        }
        out.sort(Comparator
                .comparing((AppEntry a) -> !q.isEmpty() && !a.label.toLowerCase(Locale.ROOT).startsWith(q))
                .thenComparing(a -> a.label.toLowerCase(Locale.ROOT)));
        return out;
    }

    public static List<String> togglePin(List<String> currentPins, String pkg) {
        List<String> out = new ArrayList<>();
        if (currentPins != null) {
            for (String p : currentPins) {
                if (p != null && !p.isEmpty() && !out.contains(p)) {
                    out.add(p);
                }
            }
        }
        if (pkg == null || pkg.isEmpty()) {
            return out;
        }
        if (out.contains(pkg)) {
            out.remove(pkg);
            return out;
        }
        if (out.size() >= MAX_PINS) {
            return out;
        }
        out.add(pkg);
        return out;
    }

    public static List<String> movePinUp(List<String> currentPins, String pkg) {
        List<String> out = currentPins != null ? new ArrayList<>(currentPins) : new ArrayList<>();
        int idx = out.indexOf(pkg);
        if (idx > 0) {
            String item = out.remove(idx);
            out.add(idx - 1, item);
        }
        return out;
    }
}

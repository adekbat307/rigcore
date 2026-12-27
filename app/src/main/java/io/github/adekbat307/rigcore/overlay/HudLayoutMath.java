package io.github.adekbat307.rigcore.overlay;

import io.github.adekbat307.rigcore.hardware.HardwareModels;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class HudLayoutMath {

    private HudLayoutMath() {
    }

    public static final class HudMetricMask {
        public final boolean fps;
        public final boolean batteryTemp;
        public final boolean cpuTemp;
        public final boolean watts;
        public final boolean cpuFreq;
        public final boolean gpuFreq;
        public final boolean refreshHz;
        public final boolean ramAvail;
        public final boolean cpuLoad;
        public final boolean gpuLoad;
        public final boolean chargeMa;

        public HudMetricMask(
                boolean fps,
                boolean batteryTemp,
                boolean cpuTemp,
                boolean watts,
                boolean cpuFreq,
                boolean gpuFreq,
                boolean refreshHz,
                boolean ramAvail) {
            this(fps, batteryTemp, cpuTemp, watts, cpuFreq, gpuFreq, refreshHz, ramAvail, false, false, false);
        }

        public HudMetricMask(
                boolean fps,
                boolean batteryTemp,
                boolean cpuTemp,
                boolean watts,
                boolean cpuFreq,
                boolean gpuFreq,
                boolean refreshHz,
                boolean ramAvail,
                boolean cpuLoad,
                boolean gpuLoad,
                boolean chargeMa) {
            this.fps = fps;
            this.batteryTemp = batteryTemp;
            this.cpuTemp = cpuTemp;
            this.watts = watts;
            this.cpuFreq = cpuFreq;
            this.gpuFreq = gpuFreq;
            this.refreshHz = refreshHz;
            this.ramAvail = ramAvail;
            this.cpuLoad = cpuLoad;
            this.gpuLoad = gpuLoad;
            this.chargeMa = chargeMa;
        }
    }

    public static int[] clampPosition(
            int x,
            int y,
            int viewW,
            int viewH,
            int screenW,
            int screenH,
            int topSafeInset) {
        int safeTop = Math.max(0, topSafeInset);
        int maxX = Math.max(0, screenW - Math.max(0, viewW));
        int maxY = Math.max(safeTop, screenH - Math.max(0, viewH));
        int cx = Math.max(0, Math.min(maxX, x));
        int cy = Math.max(safeTop, Math.min(maxY, y));
        return new int[]{cx, cy};
    }

    public static String formatCompactLine(
            HardwareModels.TelemetrySnapshot snap,
            HudMetricMask mask) {
        if (snap == null || mask == null) {
            return "— FPS";
        }
        List<String> parts = new ArrayList<>();
        if (mask.fps) {
            parts.add(snap.fps.fps > 0 ? (snap.fps.fps + " FPS") : "— FPS");
        }
        if (mask.batteryTemp) {
            parts.add(snap.battery.batteryTempC > 0f
                    ? String.format(Locale.US, "%.1f°C", snap.battery.batteryTempC)
                    : "—°C");
        }
        if (mask.cpuTemp && snap.battery.cpuPeakTempC > 0f) {
            parts.add(String.format(Locale.US, "CPU %.0f°C", snap.battery.cpuPeakTempC));
        }
        if (mask.watts && Math.abs(snap.battery.watts) > 0.05f) {
            parts.add(String.format(Locale.US, "%+.1fW", snap.battery.watts));
        }
        if (mask.chargeMa && Math.abs(snap.battery.currentMa) >= 5) {
            parts.add(String.format(Locale.US, "%+dmA", snap.battery.currentMa));
        }
        if (mask.cpuFreq && snap.cpuPeakMhz > 0) {
            parts.add(snap.cpuPeakMhz + "MHz");
        }
        if (mask.cpuLoad && snap.cpuLoadPct > 0) {
            parts.add("CPU " + snap.cpuLoadPct + "%");
        }
        if (mask.gpuFreq && snap.gpuFreqMhz > 0) {
            parts.add("GPU " + snap.gpuFreqMhz + "MHz");
        }
        if (mask.gpuLoad && snap.gpuLoadPct > 0) {
            parts.add("GPU " + snap.gpuLoadPct + "%");
        }
        if (mask.refreshHz && snap.refreshRateHz > 0) {
            parts.add(snap.refreshRateHz + "Hz");
        }
        if (mask.ramAvail && snap.ramAvailMb > 0L) {
            parts.add(String.format(Locale.US, "%.1fГБ", snap.ramAvailMb / 1024.0));
        }
        if (parts.isEmpty()) {
            return snap.fps.fps > 0 ? (snap.fps.fps + " FPS") : "— FPS";
        }
        return String.join(" · ", parts);
    }

    public static String formatPrimaryLine(
            HardwareModels.TelemetrySnapshot snap,
            HudMetricMask mask) {
        if (snap == null || mask == null) {
            return "— FPS";
        }
        List<String> parts = new ArrayList<>();
        if (mask.fps) {
            parts.add(snap.fps.fps > 0 ? (snap.fps.fps + " FPS") : "— FPS");
        }
        if (mask.batteryTemp) {
            parts.add(snap.battery.batteryTempC > 0f
                    ? String.format(Locale.US, "%.1f°C", snap.battery.batteryTempC)
                    : "—°C");
        }
        if (parts.isEmpty()) {
            return formatCompactLine(snap, mask);
        }
        return String.join("  ", parts);
    }

    public static String formatDetailLine(
            HardwareModels.TelemetrySnapshot snap,
            HudMetricMask mask) {
        if (snap == null || mask == null) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        if (mask.cpuTemp && snap.battery.cpuPeakTempC > 0f) {
            parts.add(String.format(Locale.US, "SoC %.0f°C", snap.battery.cpuPeakTempC));
        }
        if (mask.watts && Math.abs(snap.battery.watts) > 0.05f) {
            parts.add(String.format(Locale.US, "%+.1fW", snap.battery.watts));
        }
        if (mask.chargeMa && Math.abs(snap.battery.currentMa) >= 5) {
            parts.add(String.format(Locale.US, "%+dmA", snap.battery.currentMa));
        }
        if (mask.cpuFreq && snap.cpuPeakMhz > 0) {
            parts.add("CPU " + snap.cpuPeakMhz + "MHz");
        }
        if (mask.cpuLoad && snap.cpuLoadPct > 0) {
            parts.add("CPU " + snap.cpuLoadPct + "%");
        }
        if (mask.gpuFreq && snap.gpuFreqMhz > 0) {
            parts.add("GPU " + snap.gpuFreqMhz + "MHz");
        }
        if (mask.gpuLoad && snap.gpuLoadPct > 0) {
            parts.add("GPU " + snap.gpuLoadPct + "%");
        }
        if (mask.refreshHz && snap.refreshRateHz > 0) {
            parts.add(snap.refreshRateHz + "Hz");
        }
        if (mask.ramAvail && snap.ramAvailMb > 0L) {
            parts.add(String.format(Locale.US, "%.1fГБ", snap.ramAvailMb / 1024.0));
        }
        return String.join(" · ", parts);
    }

    public static final class FpsRingBuffer {
        private final int[] values;
        private int writePos = 0;
        private int count = 0;

        public FpsRingBuffer(int capacity) {
            this.values = new int[Math.max(1, capacity)];
        }

        public synchronized void push(int fps) {
            values[writePos] = Math.max(0, fps);
            writePos = (writePos + 1) % values.length;
            if (count < values.length) {
                count++;
            }
        }

        public synchronized int[] snapshot() {
            int[] out = new int[count];
            int start = (writePos - count + values.length) % values.length;
            for (int i = 0; i < count; i++) {
                out[i] = values[(start + i) % values.length];
            }
            return out;
        }

        public synchronized int min() {
            if (count == 0) {
                return 0;
            }
            int minVal = Integer.MAX_VALUE;
            int start = (writePos - count + values.length) % values.length;
            for (int i = 0; i < count; i++) {
                int v = values[(start + i) % values.length];
                if (v < minVal) {
                    minVal = v;
                }
            }
            return minVal == Integer.MAX_VALUE ? 0 : minVal;
        }

        public synchronized int avg() {
            if (count == 0) {
                return 0;
            }
            long sum = 0L;
            int start = (writePos - count + values.length) % values.length;
            for (int i = 0; i < count; i++) {
                sum += values[(start + i) % values.length];
            }
            return (int) Math.round((double) sum / (double) count);
        }

        public synchronized void clear() {
            writePos = 0;
            count = 0;
        }
    }
}

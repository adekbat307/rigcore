package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ThermalStressEngine {

    public static final int BYPASS_MIN_BATTERY_PCT = 20;

    private static final String READ_ALL_THERMAL_CMD =
            "for z in /sys/class/thermal/thermal_zone*; do "
            + "[ -r \"$z/type\" ] && [ -r \"$z/temp\" ] || continue; "
            + "printf '%s=%s\\n' \"$(cat \"$z/type\" 2>/dev/null)\" \"$(cat \"$z/temp\" 2>/dev/null)\"; "
            + "done; "
            + "if [ -r /sys/class/power_supply/battery/temp ]; then "
            + "printf 'battery=%s\\n' \"$(( $(cat /sys/class/power_supply/battery/temp 2>/dev/null) * 100 ))\"; "
            + "fi";

    private static final String READ_SAMPLE_CMD =
            "echo '===FREQ==='; cat /sys/devices/system/cpu/cpufreq/policy*/scaling_cur_freq 2>/dev/null; "
            + "echo '===THM==='; "
            + "for z in /sys/class/thermal/thermal_zone*; do "
            + "[ -r \"$z/type\" ] || continue; "
            + "t=$(cat \"$z/type\" 2>/dev/null); "
            + "case \"$t\" in *cpu-big*|*cpu-medium*|*soc-top*|*cpu_big*) "
            + "printf '%s=%s\\n' \"$t\" \"$(cat \"$z/temp\" 2>/dev/null)\" ;; esac; "
            + "done | head -n 8";

    private ThermalStressEngine() {
    }

    public static final class ThermalZone {
        public final String name;
        public final float tempC;

        public ThermalZone(String name, float tempC) {
            this.name = name != null ? name : "";
            this.tempC = tempC;
        }
    }

    public static final class StressSample {
        public final int elapsedSec;
        public final int peakCpuMhz;
        public final float cpuTempC;

        public StressSample(int elapsedSec, int peakCpuMhz, float cpuTempC) {
            this.elapsedSec = elapsedSec;
            this.peakCpuMhz = peakCpuMhz;
            this.cpuTempC = cpuTempC;
        }
    }

    public static final class StressSummary {
        public final int sampleCount;
        public final int initialMhz;
        public final int minMhz;
        public final int sustainedMhz;
        public final int throttleDropPct;
        public final float startTempC;
        public final float peakTempC;
        public final String verdict;

        public StressSummary(
                int sampleCount,
                int initialMhz,
                int minMhz,
                int sustainedMhz,
                int throttleDropPct,
                float startTempC,
                float peakTempC,
                String verdict) {
            this.sampleCount = sampleCount;
            this.initialMhz = initialMhz;
            this.minMhz = minMhz;
            this.sustainedMhz = sustainedMhz;
            this.throttleDropPct = throttleDropPct;
            this.startTempC = startTempC;
            this.peakTempC = peakTempC;
            this.verdict = verdict != null ? verdict : "";
        }
    }

    public static final class RamCleanResult {
        public final boolean success;
        public final long beforeAvailMb;
        public final long afterAvailMb;
        public final long freedMb;
        public final String message;

        public RamCleanResult(boolean success, long beforeAvailMb, long afterAvailMb, long freedMb, String message) {
            this.success = success;
            this.beforeAvailMb = beforeAvailMb;
            this.afterAvailMb = afterAvailMb;
            this.freedMb = freedMb;
            this.message = message != null ? message : "";
        }
    }

    public static final class BypassResult {
        public final boolean active;
        public final boolean changed;
        public final String message;

        public BypassResult(boolean active, boolean changed, String message) {
            this.active = active;
            this.changed = changed;
            this.message = message != null ? message : "";
        }
    }

    public interface StressListener {
        void onSample(StressSample sample, StressSummary runningSummary);
        void onComplete(StressSummary finalSummary, boolean cancelled);
    }

    public static final class StressSession {
        private final AtomicBoolean running = new AtomicBoolean(true);
        private final List<Thread> workers = new ArrayList<>();
        private Thread samplerThread;

        void attach(List<Thread> workerThreads, Thread sampler) {
            synchronized (this) {
                workers.addAll(workerThreads);
                this.samplerThread = sampler;
            }
        }

        public boolean isRunning() {
            return running.get();
        }

        public void cancel() {
            running.set(false);
            synchronized (this) {
                for (Thread t : workers) {
                    t.interrupt();
                }
                if (samplerThread != null) {
                    samplerThread.interrupt();
                }
            }
        }
    }

    public static List<ThermalZone> parseAllThermalZones(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, Float> dedup = new LinkedHashMap<>();
        for (String line : raw.split("\n")) {
            String trimmed = line.trim();
            int eq = trimmed.indexOf('=');
            if (eq <= 0 || eq >= trimmed.length() - 1) {
                continue;
            }
            String name = trimmed.substring(0, eq).trim();
            String valStr = trimmed.substring(eq + 1).trim();
            if (name.isEmpty() || valStr.isEmpty()) {
                continue;
            }
            long rawVal = CpuParser.parseLongSafe(valStr, Long.MIN_VALUE);
            if (rawVal == Long.MIN_VALUE) {
                continue;
            }
            float tempC = Math.abs(rawVal) > 1000L ? (rawVal / 1000.0f) : (float) rawVal;
            if (tempC < -20.0f || tempC > 130.0f) {
                continue;
            }
            Float prev = dedup.get(name);
            if (prev == null || tempC > prev) {
                dedup.put(name, tempC);
            }
        }
        List<ThermalZone> zones = new ArrayList<>(dedup.size());
        for (Map.Entry<String, Float> e : dedup.entrySet()) {
            zones.add(new ThermalZone(e.getKey(), e.getValue()));
        }
        zones.sort(Comparator
                .comparingDouble((ThermalZone z) -> -z.tempC)
                .thenComparing(z -> z.name.toLowerCase(Locale.US)));
        return Collections.unmodifiableList(zones);
    }

    public static StressSummary summarizeStress(List<StressSample> samples) {
        if (samples == null || samples.isEmpty()) {
            return new StressSummary(0, 0, 0, 0, 0, 0f, 0f, "Нет данных");
        }
        int initialMhz = 0;
        int initialWindow = Math.min(3, samples.size());
        for (int i = 0; i < initialWindow; i++) {
            int mhz = samples.get(i).peakCpuMhz;
            if (mhz > initialMhz) {
                initialMhz = mhz;
            }
        }

        int minMhz = Integer.MAX_VALUE;
        float peakTemp = Float.NEGATIVE_INFINITY;
        float startTemp = samples.get(0).cpuTempC;
        for (StressSample s : samples) {
            if (s.peakCpuMhz > 0 && s.peakCpuMhz < minMhz) {
                minMhz = s.peakCpuMhz;
            }
            if (s.cpuTempC > peakTemp) {
                peakTemp = s.cpuTempC;
            }
        }
        if (minMhz == Integer.MAX_VALUE) {
            minMhz = 0;
        }
        if (peakTemp == Float.NEGATIVE_INFINITY) {
            peakTemp = 0f;
        }

        int tailCount = Math.min(5, samples.size());
        long tailSum = 0L;
        int tailPositive = 0;
        for (int i = samples.size() - tailCount; i < samples.size(); i++) {
            int mhz = samples.get(i).peakCpuMhz;
            if (mhz > 0) {
                tailSum += mhz;
                tailPositive++;
            }
        }
        int sustainedMhz = tailPositive > 0 ? (int) Math.round((double) tailSum / tailPositive) : 0;

        int dropPct = 0;
        if (initialMhz > 0 && sustainedMhz > 0) {
            dropPct = Math.round((initialMhz - sustainedMhz) * 100.0f / initialMhz);
            dropPct = Math.max(0, Math.min(100, dropPct));
        }

        String verdict;
        if (dropPct < 8) {
            verdict = "Стабильно";
        } else if (dropPct < 20) {
            verdict = "Умеренный троттлинг";
        } else {
            verdict = "Сильный троттлинг";
        }

        return new StressSummary(
                samples.size(),
                initialMhz,
                minMhz,
                sustainedMhz,
                dropPct,
                startTemp,
                peakTemp,
                verdict
        );
    }

    public static long computeFreedMb(long beforeAvailMb, long afterAvailMb) {
        return Math.max(0L, afterAvailMb - beforeAvailMb);
    }

    public static List<ThermalZone> readAllThermalZones(ShellExecutor shell) {
        if (shell == null || !shell.isRootAvailable()) {
            return Collections.emptyList();
        }
        ShellExecutor.ExecResult res = shell.exec(READ_ALL_THERMAL_CMD, 3000L);
        if (!res.isSuccess() || res.stdout.isEmpty()) {
            return Collections.emptyList();
        }
        return parseAllThermalZones(res.stdout);
    }

    public static boolean readBypassChargingActive(ShellExecutor shell) {
        if (shell == null || !shell.isRootAvailable()) {
            return false;
        }
        ShellExecutor.ExecResult res = shell.exec(
                "cat /sys/class/power_supply/battery/input_suspend 2>/dev/null", 1500L);
        return res.isSuccess() && "1".equals(res.stdout.trim());
    }

    public static BypassResult setManualBypassCharging(
            ShellExecutor shell,
            boolean enable,
            HardwareModels.BatteryThermalStatus battery) {
        if (shell == null || !shell.isRootAvailable()) {
            return new BypassResult(false, false, "Требуется Root для обходной зарядки");
        }
        if (enable) {
            if (battery == null || !battery.pluggedIn) {
                return new BypassResult(false, false, "Подключите зарядное устройство");
            }
            if (battery.levelPct < BYPASS_MIN_BATTERY_PCT) {
                return new BypassResult(false, false, "Заряд ниже 20% — обход заблокирован");
            }
            ShellExecutor.ExecResult res = shell.exec(
                    "if [ -w /sys/class/power_supply/battery/input_suspend ]; then "
                            + "echo 1 > /sys/class/power_supply/battery/input_suspend && cat /sys/class/power_supply/battery/input_suspend; "
                            + "else exit 1; fi",
                    2000L
            );
            boolean active = res.isSuccess() && "1".equals(res.stdout.trim());
            return new BypassResult(
                    active,
                    active,
                    active ? "Обходная зарядка включена (питание напрямую)" : "Узел input_suspend не поддерживается ядром"
            );
        } else {
            ShellExecutor.ExecResult res = shell.exec(
                    "if [ -w /sys/class/power_supply/battery/input_suspend ]; then "
                            + "echo 0 > /sys/class/power_supply/battery/input_suspend; fi",
                    2000L
            );
            return new BypassResult(false, res.isSuccess(), "Обходная зарядка отключена");
        }
    }

    public static RamCleanResult clearRam(ShellExecutor shell) {
        if (shell == null || !shell.isRootAvailable()) {
            return new RamCleanResult(false, 0L, 0L, 0L, "Требуется Root для очистки кэша и RAM");
        }
        long beforeMb = readMemAvailableMb(shell);
        shell.exec("am kill-all 2>/dev/null; sync; echo 3 > /proc/sys/vm/drop_caches 2>/dev/null", 3500L);
        long afterMb = readMemAvailableMb(shell);
        long freedMb = computeFreedMb(beforeMb, afterMb);
        String msg = freedMb > 0L
                ? String.format(Locale.US, "Освобождено +%d МБ (доступно %d МБ)", freedMb, afterMb)
                : String.format(Locale.US, "Кэш сброшен (доступно %d МБ)", afterMb);
        return new RamCleanResult(true, beforeMb, afterMb, freedMb, msg);
    }

    public static boolean setDisplayRefreshRate(ShellExecutor shell, int hz) {
        if (shell == null || !shell.isRootAvailable()) {
            return false;
        }
        if (hz != 30 && hz != 60 && hz != 90 && hz != 120) {
            return false;
        }
        String cmd = "settings put system peak_refresh_rate " + hz + ".0; "
                + "settings put system min_refresh_rate " + hz + ".0; "
                + "settings put system user_refresh_rate " + hz;
        return shell.exec(cmd, 2500L).isSuccess();
    }

    public static StressSession startCpuStress(
            ShellExecutor shell,
            int durationSec,
            int threadCount,
            StressListener listener) {
        int safeDuration = Math.max(5, Math.min(120, durationSec));
        int safeThreads = Math.max(2, Math.min(8, threadCount));
        StressSession session = new StressSession();
        List<Thread> workers = new ArrayList<>(safeThreads);

        for (int i = 0; i < safeThreads; i++) {
            final int seed = i + 1;
            Thread t = new Thread(() -> {
                double acc = seed * 1.13;
                while (session.isRunning() && !Thread.currentThread().isInterrupted()) {
                    for (int k = 0; k < 25_000; k++) {
                        acc = Math.sin(acc) * Math.cos(acc + 0.37) + Math.sqrt(Math.abs(acc) + 1.0);
                    }
                    if (Double.isNaN(acc) || Double.isInfinite(acc)) {
                        acc = seed;
                    }
                }
            }, "rigcore-stress-cpu-" + i);
            t.setDaemon(true);
            workers.add(t);
        }

        Thread sampler = new Thread(() -> {
            List<StressSample> samples = new ArrayList<>(safeDuration);
            boolean cancelled = false;
            try {
                for (int sec = 1; sec <= safeDuration; sec++) {
                    if (!session.isRunning()) {
                        cancelled = true;
                        break;
                    }
                    Thread.sleep(1000L);
                    if (!session.isRunning()) {
                        cancelled = true;
                        break;
                    }
                    StressSample sample = readStressSample(shell, sec);
                    samples.add(sample);
                    StressSummary running = summarizeStress(samples);
                    if (listener != null) {
                        listener.onSample(sample, running);
                    }
                }
            } catch (InterruptedException ignored) {
                cancelled = true;
            } finally {
                session.cancel();
                StressSummary finalSummary = summarizeStress(samples);
                if (listener != null) {
                    listener.onComplete(finalSummary, cancelled);
                }
            }
        }, "rigcore-stress-sampler");
        sampler.setDaemon(true);

        session.attach(workers, sampler);
        for (Thread t : workers) {
            t.start();
        }
        sampler.start();
        return session;
    }

    private static StressSample readStressSample(ShellExecutor shell, int elapsedSec) {
        if (shell == null || !shell.isRootAvailable()) {
            return new StressSample(elapsedSec, 0, 0f);
        }
        ShellExecutor.ExecResult res = shell.exec(READ_SAMPLE_CMD, 1500L);
        if (!res.isSuccess() || res.stdout.isEmpty()) {
            return new StressSample(elapsedSec, 0, 0f);
        }
        String freqSec = GpuRepository.extractSection(res.stdout, "===FREQ===", "===THM===");
        String thmSec = GpuRepository.extractSection(res.stdout, "===THM===", null);
        int peakMhz = 0;
        for (String line : freqSec.split("\n")) {
            long khz = CpuParser.parseLongSafe(line.trim(), 0L);
            int mhz = (int) Math.round(khz / 1000.0);
            if (mhz > peakMhz) {
                peakMhz = mhz;
            }
        }
        HardwareModels.ThermalPick pick = TelemetryParser.parseThermalZones(thmSec);
        float tempC = pick.cpuPeakC > 0f ? pick.cpuPeakC : pick.socTempC;
        return new StressSample(elapsedSec, peakMhz, tempC);
    }

    private static long readMemAvailableMb(ShellExecutor shell) {
        ShellExecutor.ExecResult res = shell.exec("head -n 5 /proc/meminfo 2>/dev/null", 1500L);
        if (!res.isSuccess()) {
            return 0L;
        }
        return ZramParser.parseMeminfoKb(res.stdout, "MemAvailable:") / 1024L;
    }
}

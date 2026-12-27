package io.github.adekbat307.rigcore.hardware;

import io.github.adekbat307.rigcore.core.ShellExecutor;

import java.util.Locale;

public final class ThermalControlEngine {

    public static final float SAFETY_BATTERY_MAX_C = 47.0f;
    public static final float SAFETY_CPU_MAX_C = 96.0f;

    private static final String PATH_MSG_DIR = "/sys/class/thermal/thermal_message";
    private static final String PATH_SCONFIG = PATH_MSG_DIR + "/sconfig";
    private static final String PATH_BALANCE = PATH_MSG_DIR + "/balance_mode";
    private static final String PATH_MAX_BRIGHT = PATH_MSG_DIR + "/thermal_max_brightness";
    private static final String PATH_BOARD_TEMP = PATH_MSG_DIR + "/board_sensor_temp";

    private static final String READ_STATE_CMD =
            "printf 'mi_thermald=%s\\n' \"$(getprop init.svc.mi_thermald 2>/dev/null)\"; "
            + "printf 'thermald=%s\\n' \"$(getprop init.svc.thermald 2>/dev/null)\"; "
            + "if [ -d " + PATH_MSG_DIR + " ]; then echo 'has_msg=1'; else echo 'has_msg=0'; fi; "
            + "printf 'sconfig=%s\\n' \"$(cat " + PATH_SCONFIG + " 2>/dev/null)\"; "
            + "printf 'balance_mode=%s\\n' \"$(cat " + PATH_BALANCE + " 2>/dev/null)\"; "
            + "printf 'max_brightness=%s\\n' \"$(cat " + PATH_MAX_BRIGHT + " 2>/dev/null)\"; "
            + "printf 'board_temp=%s\\n' \"$(cat " + PATH_BOARD_TEMP + " 2>/dev/null)\"";

    private static final String UNLOCK_CPU_MAX_SNIPPET =
            "for p in /sys/devices/system/cpu/cpufreq/policy*; do "
            + "[ -r \"$p/cpuinfo_max_freq\" ] || continue; "
            + "mx=$(cat \"$p/cpuinfo_max_freq\" 2>/dev/null); "
            + "chmod 644 \"$p/scaling_max_freq\" 2>/dev/null; "
            + "echo \"$mx\" > \"$p/scaling_max_freq\" 2>/dev/null; "
            + "done";

    private ThermalControlEngine() {
    }

    public enum ThermalProfile {
        STOCK("Сток", "Штатный термоконтроль MIUI/HyperOS (безопасно)"),
        GAMING("Игровой", "Смягчённые пороги (sconfig 10) + без затемнения экрана"),
        NO_LIMITS("Без лимитов", "Профиль nolimits (sconfig 20) + разблокировка max CPU"),
        DISABLE_DAEMONS("Стоп демонов", "Остановка mi_thermald/thermald + полная разблокировка (до перезагрузки)");

        public final String displayName;
        public final String description;

        ThermalProfile(String displayName, String description) {
            this.displayName = displayName;
            this.description = description;
        }

        public static ThermalProfile fromId(String id) {
            if (id == null) return STOCK;
            try {
                return ThermalProfile.valueOf(id.trim().toUpperCase(Locale.US));
            } catch (IllegalArgumentException ignored) {
                return STOCK;
            }
        }
    }

    public static final class ThermalState {
        public final boolean available;
        public final boolean hasThermalMessage;
        public final boolean miThermaldRunning;
        public final boolean thermaldRunning;
        public final int sconfig;
        public final int balanceMode;
        public final int maxBrightnessCap;
        public final float boardTempC;
        public final ThermalProfile inferredProfile;

        public ThermalState(
                boolean available,
                boolean hasThermalMessage,
                boolean miThermaldRunning,
                boolean thermaldRunning,
                int sconfig,
                int balanceMode,
                int maxBrightnessCap,
                float boardTempC,
                ThermalProfile inferredProfile) {
            this.available = available;
            this.hasThermalMessage = hasThermalMessage;
            this.miThermaldRunning = miThermaldRunning;
            this.thermaldRunning = thermaldRunning;
            this.sconfig = sconfig;
            this.balanceMode = balanceMode;
            this.maxBrightnessCap = maxBrightnessCap;
            this.boardTempC = boardTempC;
            this.inferredProfile = inferredProfile != null ? inferredProfile : ThermalProfile.STOCK;
        }

        public static ThermalState unavailable() {
            return new ThermalState(false, false, false, false, 0, 0, 0, 0f, ThermalProfile.STOCK);
        }
    }

    public static final class ApplyResult {
        public final boolean success;
        public final ThermalProfile profile;
        public final String message;

        public ApplyResult(boolean success, ThermalProfile profile, String message) {
            this.success = success;
            this.profile = profile != null ? profile : ThermalProfile.STOCK;
            this.message = message != null ? message : "";
        }
    }

    public static ThermalState parseState(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return ThermalState.unavailable();
        }
        boolean hasMsg = false;
        boolean miRunning = false;
        boolean miKnown = false;
        boolean thRunning = false;
        int sconfig = 0;
        int balanceMode = 0;
        int maxBright = 0;
        float boardTempC = 0f;

        for (String line : raw.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            switch (k) {
                case "mi_thermald":
                    miKnown = !v.isEmpty();
                    miRunning = "running".equalsIgnoreCase(v);
                    break;
                case "thermald":
                    thRunning = "running".equalsIgnoreCase(v);
                    break;
                case "has_msg":
                    hasMsg = "1".equals(v);
                    break;
                case "sconfig":
                    sconfig = CpuParser.parseIntSafe(v, 0);
                    break;
                case "balance_mode":
                    balanceMode = CpuParser.parseIntSafe(v, 0);
                    break;
                case "max_brightness":
                    maxBright = CpuParser.parseIntSafe(v, 0);
                    break;
                case "board_temp": {
                    long rawT = CpuParser.parseLongSafe(v, 0L);
                    float c = Math.abs(rawT) > 1000L ? (rawT / 1000.0f) : (float) rawT;
                    if (c >= -10f && c <= 125f) {
                        boardTempC = c;
                    }
                    break;
                }
                default:
                    break;
            }
        }

        ThermalProfile inferred;
        if (miKnown && !miRunning) {
            inferred = ThermalProfile.DISABLE_DAEMONS;
        } else if (sconfig >= 20) {
            inferred = ThermalProfile.NO_LIMITS;
        } else if (sconfig == 9 || sconfig == 10 || sconfig == 11) {
            inferred = ThermalProfile.GAMING;
        } else {
            inferred = ThermalProfile.STOCK;
        }

        return new ThermalState(
                hasMsg || miKnown,
                hasMsg,
                miRunning,
                thRunning,
                sconfig,
                balanceMode,
                maxBright,
                boardTempC,
                inferred
        );
    }

    public static boolean shouldTriggerSafetyFallback(
            float batteryTempC,
            float cpuTempC,
            ThermalProfile activeProfile,
            boolean safetyGuardEnabled) {
        return shouldTriggerSafetyFallback(
                batteryTempC,
                cpuTempC,
                activeProfile,
                safetyGuardEnabled,
                SAFETY_BATTERY_MAX_C,
                SAFETY_CPU_MAX_C
        );
    }

    public static boolean shouldTriggerSafetyFallback(
            float batteryTempC,
            float cpuTempC,
            ThermalProfile activeProfile,
            boolean safetyGuardEnabled,
            float batteryLimitC,
            float cpuLimitC) {
        if (!safetyGuardEnabled || activeProfile == null || activeProfile == ThermalProfile.STOCK) {
            return false;
        }
        if (batteryLimitC <= 0f) {
            return false;
        }
        boolean batTrip = batteryTempC >= batteryLimitC;
        boolean cpuTrip = cpuLimitC > 0f && cpuTempC >= cpuLimitC;
        return batTrip || cpuTrip;
    }

    public static ThermalState readState(ShellExecutor shell) {
        if (shell == null || !shell.isRootAvailable()) {
            return ThermalState.unavailable();
        }
        ShellExecutor.ExecResult res = shell.exec(READ_STATE_CMD, 2500L);
        if (!res.isSuccess() || res.stdout.isEmpty()) {
            return ThermalState.unavailable();
        }
        return parseState(res.stdout);
    }

    public static ApplyResult applyProfile(ShellExecutor shell, ThermalProfile profile) {
        if (shell == null || !shell.isRootAvailable()) {
            return new ApplyResult(false, ThermalProfile.STOCK, "Требуется Root для управления термолимитами");
        }
        ThermalProfile target = profile != null ? profile : ThermalProfile.STOCK;
        String cmd;
        String okMsg;
        switch (target) {
            case STOCK:
                cmd = "start mi_thermald 2>/dev/null; start thermald 2>/dev/null; "
                        + "start vendor.thermal-engine 2>/dev/null; "
                        + "if [ -w " + PATH_SCONFIG + " ]; then echo 0 > " + PATH_SCONFIG + "; fi; "
                        + "if [ -w " + PATH_BALANCE + " ]; then echo 0 > " + PATH_BALANCE + "; fi; "
                        + "true";
                okMsg = "Термоконтроль возвращён в Сток (mi_thermald активен)";
                break;
            case GAMING:
                cmd = "start mi_thermald 2>/dev/null; "
                        + "if [ -w " + PATH_SCONFIG + " ]; then echo 10 > " + PATH_SCONFIG + "; fi; "
                        + "if [ -w " + PATH_BALANCE + " ]; then echo 2 > " + PATH_BALANCE + "; fi; "
                        + "if [ -w " + PATH_MAX_BRIGHT + " ]; then echo 0 > " + PATH_MAX_BRIGHT + "; fi; "
                        + "true";
                okMsg = "Применён игровой термопрофиль (sconfig=10, яркость без лимита)";
                break;
            case NO_LIMITS:
                cmd = "start mi_thermald 2>/dev/null; "
                        + "if [ -w " + PATH_SCONFIG + " ]; then echo 20 > " + PATH_SCONFIG + "; fi; "
                        + "if [ -w " + PATH_BALANCE + " ]; then echo 2 > " + PATH_BALANCE + "; fi; "
                        + "if [ -w " + PATH_MAX_BRIGHT + " ]; then echo 0 > " + PATH_MAX_BRIGHT + "; fi; "
                        + UNLOCK_CPU_MAX_SNIPPET + "; true";
                okMsg = "Включён профиль Без лимитов (sconfig=20 + max CPU)";
                break;
            case DISABLE_DAEMONS:
                cmd = "stop mi_thermald 2>/dev/null; stop thermald 2>/dev/null; "
                        + "stop vendor.thermal-engine 2>/dev/null; "
                        + "if [ -w " + PATH_SCONFIG + " ]; then echo 20 > " + PATH_SCONFIG + "; fi; "
                        + "if [ -w " + PATH_MAX_BRIGHT + " ]; then echo 0 > " + PATH_MAX_BRIGHT + "; fi; "
                        + UNLOCK_CPU_MAX_SNIPPET + "; true";
                okMsg = "Демоны mi_thermald/thermald остановлены (аппаратная защита 119°C активна)";
                break;
            default:
                return new ApplyResult(false, ThermalProfile.STOCK, "Неизвестный профиль");
        }
        boolean ok = shell.exec(cmd, 4000L).isSuccess();
        return new ApplyResult(ok, target, ok ? okMsg : "Ошибка записи термоузлов");
    }

    public static boolean clearBrightnessThermalCap(ShellExecutor shell) {
        if (shell == null || !shell.isRootAvailable()) {
            return false;
        }
        String cmd = "if [ -w " + PATH_MAX_BRIGHT + " ]; then echo 0 > " + PATH_MAX_BRIGHT + "; fi; true";
        return shell.exec(cmd, 2000L).isSuccess();
    }
}

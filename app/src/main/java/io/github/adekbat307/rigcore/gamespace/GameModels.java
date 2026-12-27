package io.github.adekbat307.rigcore.gamespace;

public final class GameModels {

    private GameModels() {
    }

    public enum PerfPreset {
        STOCK,
        BALANCE,
        MAX,
        CUSTOM;

        public static PerfPreset fromString(String s) {
            if (s == null) return BALANCE;
            try {
                return PerfPreset.valueOf(s.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                return BALANCE;
            }
        }
    }

    public enum GpuMode {
        AUTO,
        CEILING_OPP,
        FIXED_OPP;

        public static GpuMode fromString(String s) {
            if (s == null) return AUTO;
            try {
                return GpuMode.valueOf(s.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                return AUTO;
            }
        }
    }

    public enum BypassAction {
        ENABLE,
        DISABLE,
        KEEP
    }

    public static final class GameProfile {
        public final String packageName;
        public final String label;
        public final PerfPreset perfPreset;
        public final GpuMode gpuMode;
        public final int customGpuOpp;
        public final int refreshRateHz;
        public final boolean pauseHyperCool;
        public final boolean autoHud;
        public final boolean dnd;
        public final boolean clearRam;
        public final boolean bypassCharging;

        public GameProfile(
                String packageName,
                String label,
                PerfPreset perfPreset,
                GpuMode gpuMode,
                int customGpuOpp,
                int refreshRateHz,
                boolean pauseHyperCool,
                boolean autoHud,
                boolean dnd,
                boolean clearRam,
                boolean bypassCharging) {
            this.packageName = packageName != null ? packageName : "";
            this.label = label != null ? label : this.packageName;
            this.perfPreset = perfPreset != null ? perfPreset : PerfPreset.BALANCE;
            this.gpuMode = gpuMode != null ? gpuMode : GpuMode.AUTO;
            this.customGpuOpp = customGpuOpp;
            this.refreshRateHz = refreshRateHz;
            this.pauseHyperCool = pauseHyperCool;
            this.autoHud = autoHud;
            this.dnd = dnd;
            this.clearRam = clearRam;
            this.bypassCharging = bypassCharging;
        }

        public static GameProfile defaultFor(String packageName, String label) {
            return new GameProfile(
                    packageName,
                    label,
                    PerfPreset.MAX,
                    GpuMode.AUTO,
                    -1,
                    0,
                    true,
                    true,
                    false,
                    true,
                    false
            );
        }
    }

    public static final class NormalStateSnapshot {
        public final boolean hudWasManuallyEnabled;
        public final int previousPeakRefreshHz;
        public final boolean dndWasEnabled;

        public NormalStateSnapshot(boolean hudWasManuallyEnabled, int previousPeakRefreshHz, boolean dndWasEnabled) {
            this.hudWasManuallyEnabled = hudWasManuallyEnabled;
            this.previousPeakRefreshHz = previousPeakRefreshHz;
            this.dndWasEnabled = dndWasEnabled;
        }
    }
}

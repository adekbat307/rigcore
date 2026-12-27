package io.github.adekbat307.rigcore.island;

public final class IslandModels {

    private IslandModels() {
    }

    public enum HyperMode {
        AUTO_YIELD,
        SUPPRESS_HYPER,
        ALWAYS_ON;

        public static HyperMode fromPref(String value) {
            if ("SUPPRESS_HYPER".equals(value)) {
                return SUPPRESS_HYPER;
            }
            if ("ALWAYS_ON".equals(value)) {
                return ALWAYS_ON;
            }
            return AUTO_YIELD;
        }
    }

    public enum IslandSlot {
        NONE,
        IDLE,
        MEDIA,
        TIMER,
        CHARGING_BT,
        NOTIFICATION
    }

    public static final class MediaInfo {
        public final String packageName;
        public final String title;
        public final String artist;
        public final boolean playing;

        public MediaInfo(String packageName, String title, String artist, boolean playing) {
            this.packageName = packageName != null ? packageName : "";
            this.title = title != null ? title : "";
            this.artist = artist != null ? artist : "";
            this.playing = playing;
        }

        public boolean isActive() {
            return !title.isEmpty();
        }
    }

    public static final class NotifInfo {
        public final String key;
        public final String packageName;
        public final String title;
        public final String text;
        public final boolean isHyperOsFocus;
        public final long postedAtMs;
        public final long expiresAtMs;

        public NotifInfo(
                String key,
                String packageName,
                String title,
                String text,
                boolean isHyperOsFocus,
                long postedAtMs,
                long expiresAtMs) {
            this.key = key != null ? key : "";
            this.packageName = packageName != null ? packageName : "";
            this.title = title != null ? title : "";
            this.text = text != null ? text : "";
            this.isHyperOsFocus = isHyperOsFocus;
            this.postedAtMs = postedAtMs;
            this.expiresAtMs = expiresAtMs;
        }

        public boolean isAliveAt(long nowMs) {
            return nowMs >= postedAtMs && nowMs < expiresAtMs;
        }
    }

    public static final class TimerState {
        public final boolean active;
        public final boolean isStopwatch;
        public final long secondsValue;
        public final String formatted;

        public TimerState(boolean active, boolean isStopwatch, long secondsValue, String formatted) {
            this.active = active;
            this.isStopwatch = isStopwatch;
            this.secondsValue = Math.max(0L, secondsValue);
            this.formatted = formatted != null ? formatted : formatSeconds(secondsValue);
        }

        public static String formatSeconds(long totalSec) {
            long s = Math.max(0L, totalSec);
            long hours = s / 3600L;
            long mins = (s % 3600L) / 60L;
            long secs = s % 60L;
            if (hours > 0L) {
                return String.format(java.util.Locale.US, "%d:%02d:%02d", hours, mins, secs);
            }
            return String.format(java.util.Locale.US, "%02d:%02d", mins, secs);
        }
    }

    public static final class ChargingBtInfo {
        public final String label;
        public final String detail;
        public final long postedAtMs;
        public final long expiresAtMs;

        public ChargingBtInfo(String label, String detail, long postedAtMs, long expiresAtMs) {
            this.label = label != null ? label : "";
            this.detail = detail != null ? detail : "";
            this.postedAtMs = postedAtMs;
            this.expiresAtMs = expiresAtMs;
        }

        public boolean isAliveAt(long nowMs) {
            return nowMs >= postedAtMs && nowMs < expiresAtMs;
        }
    }

    public static final class IslandInput {
        public final MediaInfo media;
        public final NotifInfo notif;
        public final TimerState timer;
        public final ChargingBtInfo chargingBt;
        public final boolean showIdle;

        public IslandInput(
                MediaInfo media,
                NotifInfo notif,
                TimerState timer,
                ChargingBtInfo chargingBt,
                boolean showIdle) {
            this.media = media;
            this.notif = notif;
            this.timer = timer;
            this.chargingBt = chargingBt;
            this.showIdle = showIdle;
        }
    }

    public static final class IslandRenderState {
        public final boolean visible;
        public final boolean yieldedToHyperIsland;
        public final IslandSlot primarySlot;
        public final boolean dualTimerBadge;
        public final MediaInfo media;
        public final NotifInfo notif;
        public final TimerState timer;
        public final ChargingBtInfo chargingBt;

        public IslandRenderState(
                boolean visible,
                boolean yieldedToHyperIsland,
                IslandSlot primarySlot,
                boolean dualTimerBadge,
                MediaInfo media,
                NotifInfo notif,
                TimerState timer,
                ChargingBtInfo chargingBt) {
            this.visible = visible;
            this.yieldedToHyperIsland = yieldedToHyperIsland;
            this.primarySlot = primarySlot != null ? primarySlot : IslandSlot.NONE;
            this.dualTimerBadge = dualTimerBadge;
            this.media = media;
            this.notif = notif;
            this.timer = timer;
            this.chargingBt = chargingBt;
        }

        public static IslandRenderState hidden(boolean yieldedToHyper) {
            return new IslandRenderState(false, yieldedToHyper, IslandSlot.NONE, false, null, null, null, null);
        }
    }
}

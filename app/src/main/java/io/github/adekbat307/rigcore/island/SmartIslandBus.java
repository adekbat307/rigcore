package io.github.adekbat307.rigcore.island;

import java.util.concurrent.CopyOnWriteArrayList;

public final class SmartIslandBus {

    public interface Listener {
        void onIslandDataChanged();
    }

    public interface MediaTransportDelegate {
        void onPlayPause();
        void onNext();
        void onPrevious();
        void onOpenPackage(String packageName);
    }

    private static final SmartIslandBus INSTANCE = new SmartIslandBus();

    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    private volatile IslandModels.MediaInfo currentMedia;
    private volatile Object currentMediaArtBitmap; // Held as Object to keep SmartIslandBus pure-JVM!
    private volatile IslandModels.NotifInfo currentNotif;
    private volatile IslandModels.TimerState currentTimer;
    private volatile IslandModels.ChargingBtInfo currentChargingBt;
    private volatile MediaTransportDelegate mediaDelegate;

    private SmartIslandBus() {
    }

    public static SmartIslandBus getInstance() {
        return INSTANCE;
    }

    public void addListener(Listener listener) {
        if (listener != null) {
            listeners.addIfAbsent(listener);
        }
    }

    public void removeListener(Listener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    public void setMediaDelegate(MediaTransportDelegate delegate) {
        this.mediaDelegate = delegate;
    }

    public MediaTransportDelegate getMediaDelegate() {
        return mediaDelegate;
    }

    public void postMedia(IslandModels.MediaInfo media) {
        postMedia(media, null);
    }

    public void postMedia(IslandModels.MediaInfo media, Object artBitmap) {
        this.currentMedia = media;
        this.currentMediaArtBitmap = media != null ? artBitmap : null;
        notifyListeners();
    }

    public Object getCurrentMediaArtBitmap() {
        return currentMediaArtBitmap;
    }

    public void postNotification(IslandModels.NotifInfo notif) {
        this.currentNotif = notif;
        notifyListeners();
    }

    public void clearNotification(String key) {
        IslandModels.NotifInfo cur = this.currentNotif;
        if (cur != null && (key == null || key.equals(cur.key))) {
            this.currentNotif = null;
            notifyListeners();
        }
    }

    public void postTimer(IslandModels.TimerState timer) {
        this.currentTimer = timer;
        notifyListeners();
    }

    public void postChargingBt(IslandModels.ChargingBtInfo info) {
        this.currentChargingBt = info;
        notifyListeners();
    }

    public IslandModels.MediaInfo getCurrentMedia() {
        return currentMedia;
    }

    public IslandModels.NotifInfo getCurrentNotif() {
        return currentNotif;
    }

    public IslandModels.TimerState getCurrentTimer() {
        return currentTimer;
    }

    public IslandModels.ChargingBtInfo getCurrentChargingBt() {
        return currentChargingBt;
    }

    public void triggerRefresh() {
        notifyListeners();
    }

    private void notifyListeners() {
        for (Listener l : listeners) {
            try {
                l.onIslandDataChanged();
            } catch (Exception ignored) {
            }
        }
    }
}

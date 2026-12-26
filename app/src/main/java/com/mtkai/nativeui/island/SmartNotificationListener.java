package com.mtkai.nativeui.island;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import com.mtkai.nativeui.core.AppPrefs;

import java.util.List;
import java.util.Set;

public final class SmartNotificationListener extends NotificationListenerService
        implements SmartIslandBus.MediaTransportDelegate {

    private static final long NOTIF_DISPLAY_MS = 3500L;

    private AppPrefs prefs;
    private MediaSessionManager mediaSessionManager;
    private volatile MediaController activeController;

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener =
            this::bindActiveMediaController;

    private final MediaController.Callback mediaCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            publishCurrentMedia();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            publishCurrentMedia();
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new AppPrefs(this);
        SmartIslandBus.getInstance().setMediaDelegate(this);
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        setupMediaSessionTracking();
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        teardownMediaSessionTracking();
    }

    @Override
    public void onDestroy() {
        teardownMediaSessionTracking();
        SmartIslandBus.getInstance().setMediaDelegate(null);
        super.onDestroy();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || prefs == null || !prefs.isIslandEnabled() || !prefs.isIslandNotifEnabled()) {
            return;
        }
        String pkg = sbn.getPackageName();
        if (pkg == null || pkg.equals(getPackageName())) {
            return;
        }
        Notification notif = sbn.getNotification();
        if (notif == null) {
            return;
        }
        if ((notif.flags & Notification.FLAG_ONGOING_EVENT) != 0
                || (notif.flags & Notification.FLAG_GROUP_SUMMARY) != 0) {
            return;
        }
        Set<String> blocked = prefs.getIslandBlockedNotifPackages();
        if (blocked.contains(pkg)) {
            return;
        }
        Bundle extras = notif.extras;
        boolean isFocus = extras != null
                && HyperIslandCoexistenceController.isHyperOsFocusNotification(extras.keySet());

        String title = extras != null ? charSeqToString(extras.getCharSequence(Notification.EXTRA_TITLE)) : "";
        String text = extras != null ? charSeqToString(extras.getCharSequence(Notification.EXTRA_TEXT)) : "";
        if (title.isEmpty() && text.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        SmartIslandBus.getInstance().postNotification(new IslandModels.NotifInfo(
                sbn.getKey(), pkg, title, text, isFocus, now, now + NOTIF_DISPLAY_MS
        ));
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn != null) {
            SmartIslandBus.getInstance().clearNotification(sbn.getKey());
        }
    }

    private void setupMediaSessionTracking() {
        try {
            mediaSessionManager = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (mediaSessionManager == null) {
                return;
            }
            ComponentName cn = new ComponentName(this, SmartNotificationListener.class);
            mediaSessionManager.addOnActiveSessionsChangedListener(sessionsListener, cn);
            bindActiveMediaController(mediaSessionManager.getActiveSessions(cn));
        } catch (SecurityException ignored) {
        }
    }

    private void teardownMediaSessionTracking() {
        if (activeController != null) {
            try {
                activeController.unregisterCallback(mediaCallback);
            } catch (Exception ignored) {
            }
            activeController = null;
        }
        if (mediaSessionManager != null) {
            try {
                mediaSessionManager.removeOnActiveSessionsChangedListener(sessionsListener);
            } catch (Exception ignored) {
            }
        }
        SmartIslandBus.getInstance().postMedia(null);
    }

    private void bindActiveMediaController(List<MediaController> controllers) {
        if (activeController != null) {
            try {
                activeController.unregisterCallback(mediaCallback);
            } catch (Exception ignored) {
            }
            activeController = null;
        }
        if (controllers == null || controllers.isEmpty()) {
            SmartIslandBus.getInstance().postMedia(null);
            return;
        }
        MediaController picked = controllers.get(0);
        for (MediaController c : controllers) {
            PlaybackState ps = c.getPlaybackState();
            if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) {
                picked = c;
                break;
            }
        }
        activeController = picked;
        activeController.registerCallback(mediaCallback);
        publishCurrentMedia();
    }

    private void publishCurrentMedia() {
        if (prefs == null || !prefs.isIslandMediaEnabled() || activeController == null) {
            SmartIslandBus.getInstance().postMedia(null);
            return;
        }
        PlaybackState ps = activeController.getPlaybackState();
        int state = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
        boolean active = state == PlaybackState.STATE_PLAYING
                || state == PlaybackState.STATE_PAUSED
                || state == PlaybackState.STATE_BUFFERING;
        if (!active) {
            SmartIslandBus.getInstance().postMedia(null);
            return;
        }
        MediaMetadata meta = activeController.getMetadata();
        String title = meta != null ? safeString(meta.getString(MediaMetadata.METADATA_KEY_TITLE)) : "";
        String artist = meta != null ? safeString(meta.getString(MediaMetadata.METADATA_KEY_ARTIST)) : "";
        if (title.isEmpty()) {
            SmartIslandBus.getInstance().postMedia(null);
            return;
        }
        SmartIslandBus.getInstance().postMedia(new IslandModels.MediaInfo(
                activeController.getPackageName(),
                title,
                artist,
                state == PlaybackState.STATE_PLAYING
        ));
    }

    @Override
    public void onPlayPause() {
        if (activeController == null) {
            return;
        }
        PlaybackState ps = activeController.getPlaybackState();
        if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) {
            activeController.getTransportControls().pause();
        } else {
            activeController.getTransportControls().play();
        }
    }

    @Override
    public void onNext() {
        if (activeController != null) {
            activeController.getTransportControls().skipToNext();
        }
    }

    @Override
    public void onPrevious() {
        if (activeController != null) {
            activeController.getTransportControls().skipToPrevious();
        }
    }

    @Override
    public void onOpenPackage(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return;
        }
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
            }
        } catch (Exception ignored) {
        }
    }

    private static String charSeqToString(CharSequence cs) {
        return cs != null ? cs.toString().trim() : "";
    }

    private static String safeString(String s) {
        return s != null ? s.trim() : "";
    }
}

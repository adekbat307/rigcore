package io.github.adekbat307.rigcore.island;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import io.github.adekbat307.rigcore.core.AppPrefs;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class SmartNotificationListener extends NotificationListenerService
        implements SmartIslandBus.MediaTransportDelegate {

    private static final long DEFAULT_NOTIF_DISPLAY_MS = 5000L;

    private AppPrefs prefs;
    private MediaSessionManager mediaSessionManager;
    private final List<MediaController> trackedControllers = new ArrayList<>();
    private volatile MediaController primaryController;

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener =
            this::bindAllMediaControllers;

    private final MediaController.Callback mediaCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            selectAndPublishBestMedia();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            selectAndPublishBestMedia();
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

        String rawTitle = extras != null ? charSeqToString(extras.getCharSequence(Notification.EXTRA_TITLE)) : "";
        String text = extras != null ? charSeqToString(extras.getCharSequence(Notification.EXTRA_TEXT)) : "";
        if (rawTitle.isEmpty() && text.isEmpty()) {
            return;
        }
        String appName = resolveAppLabel(pkg);
        String title = rawTitle.isEmpty() ? appName : rawTitle;
        long now = System.currentTimeMillis();
        long durMs = prefs != null ? (prefs.getIslandNotifAutoHideSec() * 1000L) : DEFAULT_NOTIF_DISPLAY_MS;
        SmartIslandBus.getInstance().postNotification(new IslandModels.NotifInfo(
                sbn.getKey(), pkg, title, text, isFocus, now, now + durMs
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
            bindAllMediaControllers(mediaSessionManager.getActiveSessions(cn));
        } catch (SecurityException ignored) {
        }
    }

    private synchronized void teardownMediaSessionTracking() {
        for (MediaController c : trackedControllers) {
            try {
                c.unregisterCallback(mediaCallback);
            } catch (Exception ignored) {
            }
        }
        trackedControllers.clear();
        primaryController = null;
        if (mediaSessionManager != null) {
            try {
                mediaSessionManager.removeOnActiveSessionsChangedListener(sessionsListener);
            } catch (Exception ignored) {
            }
        }
        SmartIslandBus.getInstance().postMedia(null, null);
    }

    private synchronized void bindAllMediaControllers(List<MediaController> controllers) {
        for (MediaController c : trackedControllers) {
            try {
                c.unregisterCallback(mediaCallback);
            } catch (Exception ignored) {
            }
        }
        trackedControllers.clear();
        if (controllers != null) {
            for (MediaController c : controllers) {
                if (c != null) {
                    try {
                        c.registerCallback(mediaCallback);
                        trackedControllers.add(c);
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        selectAndPublishBestMedia();
    }

    private synchronized void selectAndPublishBestMedia() {
        if (prefs == null || !prefs.isIslandMediaEnabled() || trackedControllers.isEmpty()) {
            primaryController = null;
            SmartIslandBus.getInstance().postMedia(null, null);
            return;
        }
        MediaController best = null;
        for (MediaController c : trackedControllers) {
            PlaybackState ps = c.getPlaybackState();
            if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) {
                best = c;
                break;
            }
        }
        if (best == null) {
            for (MediaController c : trackedControllers) {
                PlaybackState ps = c.getPlaybackState();
                int st = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
                if (st == PlaybackState.STATE_PAUSED || st == PlaybackState.STATE_BUFFERING) {
                    best = c;
                    break;
                }
            }
        }
        primaryController = best;
        if (best == null) {
            SmartIslandBus.getInstance().postMedia(null, null);
            return;
        }
        PlaybackState ps = best.getPlaybackState();
        int state = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
        MediaMetadata meta = best.getMetadata();
        String title = meta != null ? safeString(meta.getString(MediaMetadata.METADATA_KEY_TITLE)) : "";
        if (title.isEmpty() && meta != null) {
            title = safeString(meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
        }
        String artist = meta != null ? safeString(meta.getString(MediaMetadata.METADATA_KEY_ARTIST)) : "";
        if (title.isEmpty()) {
            if (state == PlaybackState.STATE_PLAYING) {
                title = resolveAppLabel(best.getPackageName());
            } else {
                SmartIslandBus.getInstance().postMedia(null, null);
                return;
            }
        }
        Bitmap art = extractSmallArtwork(meta);
        SmartIslandBus.getInstance().postMedia(
                new IslandModels.MediaInfo(best.getPackageName(), title, artist, state == PlaybackState.STATE_PLAYING),
                art
        );
    }

    private Bitmap extractSmallArtwork(MediaMetadata meta) {
        if (meta == null) return null;
        Bitmap raw = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (raw == null) raw = meta.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (raw == null) raw = meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        if (raw == null || raw.isRecycled()) return null;
        try {
            return Bitmap.createScaledBitmap(raw, 72, 72, true);
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public void onPlayPause() {
        MediaController c = primaryController;
        if (c == null) return;
        PlaybackState ps = c.getPlaybackState();
        if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) {
            c.getTransportControls().pause();
        } else {
            c.getTransportControls().play();
        }
    }

    @Override
    public void onNext() {
        MediaController c = primaryController;
        if (c != null) c.getTransportControls().skipToNext();
    }

    @Override
    public void onPrevious() {
        MediaController c = primaryController;
        if (c != null) c.getTransportControls().skipToPrevious();
    }

    @Override
    public void onOpenPackage(String packageName) {
        if (packageName == null || packageName.isEmpty()) return;
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(packageName);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
            }
        } catch (Exception ignored) {
        }
    }

    private String resolveAppLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence cs = pm.getApplicationLabel(ai);
            return cs != null ? cs.toString() : pkg;
        } catch (Exception ignored) {
            return pkg;
        }
    }

    private static String charSeqToString(CharSequence cs) {
        return cs != null ? cs.toString().trim() : "";
    }

    private static String safeString(String s) {
        return s != null ? s.trim() : "";
    }
}

package dev.frostedmusic;

import android.content.ComponentName;
import android.media.MediaMetadata;
import android.media.session.*;
import android.service.notification.NotificationListenerService;
import java.util.List;

public class Sessions extends NotificationListenerService {
    private static Sessions connected;
    static android.graphics.Bitmap notificationArt(MediaController controller, MediaMetadata metadata) {
        if (connected == null || metadata == null) return null;
        android.service.notification.StatusBarNotification[] active;
        try { active = connected.getActiveNotifications(); }
        catch (SecurityException e) { return null; }
        if (active == null) return null;
        for (android.service.notification.StatusBarNotification n : active) {
            if (!Setup.SPOTIFY.equals(n.getPackageName()) ||
                !n.getNotification().extras.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION)) continue;
            android.os.Bundle extras = n.getNotification().extras;
            if (!controller.getSessionToken().equals(extras.getParcelable(android.app.Notification.EXTRA_MEDIA_SESSION)) ||
                !android.text.TextUtils.equals(metadata.getDescription().getTitle(),
                    extras.getCharSequence(android.app.Notification.EXTRA_TITLE))) continue;
            android.graphics.drawable.Icon icon = n.getNotification().getLargeIcon();
            if (icon == null) continue;
            android.graphics.drawable.Drawable drawable = icon.loadDrawable(connected);
            if (drawable instanceof android.graphics.drawable.BitmapDrawable)
                return ((android.graphics.drawable.BitmapDrawable) drawable).getBitmap();
        }
        return null;
    }
    @Override public void onNotificationPosted(android.service.notification.StatusBarNotification n) {
        if (Setup.SPOTIFY.equals(n.getPackageName())) PlayerWidget.refresh(this);
    }
    @Override public void onNotificationRemoved(android.service.notification.StatusBarNotification n) {
        if (Setup.SPOTIFY.equals(n.getPackageName())) PlayerWidget.refresh(this);
    }
    private MediaSessionManager manager;
    private MediaController watched;
    private final MediaController.Callback updates = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata m) { PlayerWidget.refresh(Sessions.this); }
        @Override public void onPlaybackStateChanged(PlaybackState s) { PlayerWidget.refresh(Sessions.this); }
        @Override public void onSessionDestroyed() { PlayerWidget.refresh(Sessions.this); }
    };
    static MediaController spotify(List<MediaController> sessions) {
        for (MediaController c : sessions) if (Setup.SPOTIFY.equals(c.getPackageName())) return c;
        return null;
    }
    private void watch(List<MediaController> list) {
        if (watched != null) watched.unregisterCallback(updates);
        watched = spotify(list);
        if (watched != null) watched.registerCallback(updates);
        PlayerWidget.refresh(this);
    }
    private final MediaSessionManager.OnActiveSessionsChangedListener changes = this::watch;
    @Override public void onListenerConnected() {
        super.onListenerConnected();
        connected = this;
        manager = getSystemService(MediaSessionManager.class);
        ComponentName component = new ComponentName(this, Sessions.class);
        manager.addOnActiveSessionsChangedListener(changes, component);
        watch(manager.getActiveSessions(component));
    }
    private void detach() {
        if (connected == this) connected = null;
        if (manager != null) manager.removeOnActiveSessionsChangedListener(changes);
        if (watched != null) watched.unregisterCallback(updates);
        manager = null;
        watched = null;
    }
    @Override public void onListenerDisconnected() { detach(); PlayerWidget.refresh(this); super.onListenerDisconnected(); }
    @Override public void onDestroy() { detach(); super.onDestroy(); }
}

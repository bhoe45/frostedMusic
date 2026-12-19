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
            if (!controller.getPackageName().equals(n.getPackageName()) ||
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
        PlayerWidget.refreshPackage(this,n.getPackageName());
    }
    @Override public void onNotificationRemoved(android.service.notification.StatusBarNotification n) {
        PlayerWidget.refreshPackage(this,n.getPackageName());
    }
    private MediaSessionManager manager;
    private final java.util.Map<MediaController,MediaController.Callback> watched=new java.util.HashMap<>();
    private void unwatch(){
        watched.forEach((controller,callback)->controller.unregisterCallback(callback));
        watched.clear();
    }
    static MediaController find(List<MediaController> sessions,String player) {
        MediaController first=null;
        for(MediaController c:sessions) if(player.equals(c.getPackageName())){
            if(first==null) first=c;
            PlaybackState state=c.getPlaybackState();
            if(state!=null && state.getState()==PlaybackState.STATE_PLAYING) return c;
        }
        return first;
    }
    static void rebind(android.content.Context c){
        if(connected!=null && connected.manager!=null) {
            try { connected.watch(connected.manager.getActiveSessions(new ComponentName(c,Sessions.class))); return; }
            catch(SecurityException ignored) {}
        }
        PlayerWidget.refresh(c);
    }
    private void watch(List<MediaController> list) {
        unwatch();
        for(MediaController controller:list) {
            String pkg=controller.getPackageName();
            if(!PlayerWidget.selected(this,pkg)) continue;
            MediaController.Callback callback=new MediaController.Callback(){
                @Override public void onMetadataChanged(MediaMetadata m){PlayerWidget.refreshPackage(Sessions.this,pkg);}
                @Override public void onPlaybackStateChanged(PlaybackState s){PlayerWidget.refreshPackage(Sessions.this,pkg);}
                @Override public void onSessionDestroyed(){PlayerWidget.refreshPackage(Sessions.this,pkg);}
            };
            controller.registerCallback(callback); watched.put(controller,callback);
        }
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
        unwatch();
        manager = null;

    }
    @Override public void onListenerDisconnected() { detach(); PlayerWidget.refresh(this); super.onListenerDisconnected(); }
    @Override public void onDestroy() { detach(); super.onDestroy(); }
}

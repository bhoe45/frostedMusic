package dev.frostedmusic;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.Bundle;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.TypefaceSpan;
import android.util.SizeF;
import android.util.TypedValue;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import android.view.View;
import android.widget.RemoteViews;

public class PlayerWidget extends AppWidgetProvider {
    private static final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private static String displayedTrack, displayedAlbum, pendingKey;
    private static CharSequence displayedTitle, displayedArtist;
    private static long displayedSignature, waitStart, candidateSince, candidateSignature;
    private static boolean displayedHasArt;
    private static final android.util.LruCache<String, Long> knownTracks = new android.util.LruCache<>(6);
    private static final android.util.LruCache<Long, Bitmap> covers = new android.util.LruCache<>(6);
    private static final java.util.concurrent.ExecutorService worker =
        java.util.concurrent.Executors.newSingleThreadExecutor();
    private static long renderGeneration;
    private static Long rendering;
    private static final Bitmap neutral = Artwork.render(null);
    private static Runnable retry;
    private static final String[] ART_FIELDS = { MediaMetadata.METADATA_KEY_ALBUM_ART,
        MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON };

    private static void pollForCover(Context c, long age) {
        boolean awake = c.getSystemService(android.os.PowerManager.class).isInteractive();
        long delay = !awake ? 30000 : age < 3000 ? 180 : age < 10000 ? 600 : age < 30000 ? 2000 : 15000;
        if (retry != null) handler.removeCallbacks(retry);
        Context app = c.getApplicationContext();
        retry = () -> { retry = null; refresh(app, true); };
        handler.postDelayed(retry, delay);
    }
    private static void retryAfter(Context c, long delay) {
        if (retry != null) handler.removeCallbacks(retry);
        Context app = c.getApplicationContext();
        retry = () -> { retry = null; refresh(app); };
        handler.postDelayed(retry, delay);
    }
    private static void prepare(Context c, Bitmap art, long signature) {
        if (rendering != null && rendering == signature) return;
        rendering = signature;
        long generation = ++renderGeneration;
        Context app = c.getApplicationContext();
        worker.execute(() -> {
            Bitmap ready = Artwork.render(art);
            handler.post(() -> {
                covers.put(signature, ready);
                if (generation == renderGeneration) { rendering = null; refresh(app); }
            });
        });
    }
    private static Bitmap displayedImages;
    private static boolean moving;
    private static long previousTap;
    private static Runnable settle;

    private static String trackKey(MediaMetadata metadata) {
        if (metadata == null || android.text.TextUtils.isEmpty(metadata.getDescription().getTitle())
            || metadata.getDescription().getTitle().toString().trim().isEmpty()) return null;
        android.media.MediaDescription description = metadata.getDescription();
        String id = description.getMediaId();
        return id != null && !id.isEmpty() ? id :
            java.util.Arrays.asList(description.getTitle(), description.getSubtitle(),
                metadata.getLong(MediaMetadata.METADATA_KEY_DURATION)).toString();
    }

    private static void clearMotion() {
        if (settle != null) handler.removeCallbacks(settle);
        moving = false;
        settle = null;
    }

    private static MediaController session(Context c) {
        try {
            return Sessions.spotify(c.getSystemService(MediaSessionManager.class)
                .getActiveSessions(new ComponentName(c,Sessions.class)));
        } catch (SecurityException e) { return null; }
    }
    private static boolean playing(PlaybackState state) {
        return state != null && (state.getState()==PlaybackState.STATE_PLAYING ||
            state.getState()==PlaybackState.STATE_BUFFERING || state.getState()==PlaybackState.STATE_CONNECTING);
    }
    private static boolean available(MediaController controller) {
        if(controller==null || trackKey(controller.getMetadata())==null) return false;
        PlaybackState state=controller.getPlaybackState();
        return state!=null && state.getState()!=PlaybackState.STATE_NONE
            && state.getState()!=PlaybackState.STATE_ERROR
            && state.getState()!=PlaybackState.STATE_STOPPED;
    }
    static boolean performCommand(Context c, Intent i) {
        String action=i.getAction();
        if(!"prev".equals(action) && !"next".equals(action) && !"play".equals(action)) return false;
        MediaController controller=session(c);
        if(!available(controller)) return false;
        try {
            MediaController.TransportControls t=controller.getTransportControls();
            PlaybackState state=controller.getPlaybackState();
            switch(action) {
                case "prev": previousTap=android.os.SystemClock.elapsedRealtime(); t.skipToPrevious(); break;
                case "next": previousTap=0; t.skipToNext(); break;
                case "play":
                    if(i.getBooleanExtra(RemoteViews.EXTRA_CHECKED,!playing(state))) t.play();
                    else t.pause();
                    break;
            }
            Context app=c.getApplicationContext();
            retryAfter(app,"play".equals(action) ? 400 : 90);
            return true;
        } catch(RuntimeException e) { return false; }
    }
    @Override public void onReceive(Context c,Intent i) {
        String action=i.getAction();
        if("prev".equals(action)||"next".equals(action)||"play".equals(action)) {
            // Compatibility with controls that the launcher retained from the previous APK.
            if(!performCommand(c,i)) {
                Intent open=c.getPackageManager().getLaunchIntentForPackage(Setup.SPOTIFY);
                if(open!=null) { try { c.startActivity(open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                    catch(RuntimeException ignored) {} }
                refresh(c);
            }
        } else super.onReceive(c,i);
    }
    private static PendingIntent command(Context c,String action) {
        int mutability="play".equals(action) ? PendingIntent.FLAG_MUTABLE : PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(c,10,new Intent(c,ControlActivity.class).setAction(action),
            mutability | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids) { refresh(c); }
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options) { refresh(c); }
    @Override public void onDeleted(Context c,int[] ids) {
        for(int id:ids)Wallpaper.delete(c,id);
    }
    private static boolean forceRefresh;
    static void configure(Context c) {
        clearMotion();
        forceRefresh=true;
        try { refresh(c); } finally { forceRefresh=false; }
    }

    static void refresh(Context c) { refresh(c, false); }
    private static void refresh(Context c, boolean artworkPoll) {
        if (retry != null) { handler.removeCallbacks(retry); retry = null; }
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        int[] ids=manager.getAppWidgetIds(new ComponentName(c,PlayerWidget.class));
        if (ids.length==0) {
            clearMotion(); displayedImages = null; displayedTrack = null; previousTap = 0;
            return;
        }
        LastSong saved=LastSong.load(c);
        if(saved!=null && saved.hasArt) {
            knownTracks.put(saved.key,saved.signature);
            covers.put(saved.signature,saved.images[0]);
        }
        MediaController controller=session(c);
        boolean live=available(controller);
        MediaMetadata meta= controller==null ? null : controller.getMetadata();
        PlaybackState state= controller==null ? null : controller.getPlaybackState();
        boolean retained=trackKey(meta)==null;
        if(retained) meta=saved==null ? null : saved.metadata();
        if(!live) state=null;
        boolean ready=Setup.allowed(c);
        Intent spotify = c.getPackageManager().getLaunchIntentForPackage(Setup.SPOTIFY);
        Intent open = spotify;
        if (open==null) open=new Intent(c,Setup.class);
        PendingIntent launch=PendingIntent.getActivity(c,1,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Bitmap art=null;
        String key = trackKey(meta);
        String album = meta == null ? null : meta.getString(MediaMetadata.METADATA_KEY_ALBUM);
        long now = android.os.SystemClock.elapsedRealtime();
        if (!java.util.Objects.equals(key, pendingKey)) {
            pendingKey = key; waitStart = now; candidateSince = now; candidateSignature = 0;
        }
        if (!forceRefresh && controller != null && key == null && displayedTrack != null && now - waitStart < 2000) {
            retryAfter(c, 100); return;
        }
        boolean changed = key != null && displayedTrack != null && !key.equals(displayedTrack);
        if (live && moving && !changed && key != null) return;
        Artwork.Sample sample = null;
        if (meta != null) {
            for (String field : ART_FIELDS) {
                Bitmap candidate = meta.getBitmap(field);
                if (candidate == null || candidate.isRecycled()) continue;
                Artwork.Sample probe = new Artwork.Sample(candidate);
                if (!probe.disc) { art = candidate; sample = probe; break; }
            }
        }
        if (sample == null && controller != null) {
            art = Sessions.notificationArt(controller, meta);
            if (art != null && !art.isRecycled()) sample = new Artwork.Sample(art);
        }
        Long cachedKey = key == null ? null : knownTracks.get(key);
        boolean cached = cachedKey != null && covers.get(cachedKey) != null;
        boolean usable = sample != null && !sample.disc;
        long signature = usable ? sample.signature : 0;
        // Returning to a known song can use its verified pair immediately.
        if (cached && (changed || !usable || now - waitStart < 2200)) { signature = cachedKey; usable = true; }
        if (candidateSignature != signature) { candidateSignature = signature; candidateSince = now; }
        boolean sameAlbum = album != null && !album.isEmpty() && album.equals(displayedAlbum);
        boolean looksOld = changed && displayedHasArt && signature == displayedSignature && !sameAlbum && !cached;
        boolean timeout = now - waitStart >= 2200;
        if (key == null) usable = false;
        if (!retained && !usable && key != null) {
            pollForCover(c, now - waitStart);
            // Briefly keep the complete outgoing card. After that show the new title
            // over the previous palette, with retries still running until art arrives.
            if (!forceRefresh && changed && now - waitStart < 3500 && displayedImages != null) return;
            if (artworkPoll && !changed && !displayedHasArt && key.equals(displayedTrack)) return;
        } else if (!forceRefresh && changed && !timeout && (looksOld || (!cached && now - candidateSince < 100))) {
            retryAfter(c, 100); return;
        }
        Bitmap images = usable ? covers.get(signature) : retained && saved!=null ? saved.images[0] : neutral;
        if (usable && images == null) {
            prepare(c, art, signature);
            if(!forceRefresh)return;
            images=neutral;usable=false;
        }
        boolean gotLateArt = key != null && key.equals(displayedTrack) && usable &&
            (!displayedHasArt || displayedSignature != signature);
        boolean transition = live && !retained && !forceRefresh && (changed || gotLateArt) && displayedImages != null && usable &&
            android.animation.ValueAnimator.areAnimatorsEnabled() &&
            c.getSystemService(android.os.PowerManager.class).isInteractive();
        Bitmap oldImages = displayedImages;
        CharSequence oldTitle = displayedTitle, oldArtist = displayedArtist;
        boolean backward = previousTap != 0 && now - previousTap < 3500;
        if (changed && usable) previousTap = 0;
        clearMotion();
        displayedTrack = key; displayedAlbum = album;
        displayedImages = key == null ? null : images;
        displayedSignature = signature; displayedHasArt = usable;
        if (usable) knownTracks.put(key, signature);
        int layout = transition ? (backward ? R.layout.player_backward : R.layout.player_forward) : R.layout.player;
        RemoteViews views = new RemoteViews(c.getPackageName(), layout);
        if (transition) {
            views.setImageViewBitmap(R.id.old_art, oldImages);
            views.setTextViewText(R.id.old_title, oldTitle);
            views.setTextViewText(R.id.old_artist, oldArtist);
            for (int switchId : new int[]{R.id.old_art_switch, R.id.new_art_switch, R.id.old_text_switch, R.id.new_text_switch}) {
                views.setDisplayedChild(switchId, 0);
                views.setDisplayedChild(switchId, 1);
            }
            moving = true;
            Context app = c.getApplicationContext();
            settle = () -> { moving = false; refresh(app); };
            handler.postDelayed(settle, 440);
        }
        views.setImageViewBitmap(R.id.art,images);
        views.setViewVisibility(R.id.art,usable ? View.VISIBLE : View.INVISIBLE);
        CharSequence title = meta != null ? meta.getDescription().getTitle() : null;
        CharSequence artist = meta != null ? meta.getDescription().getSubtitle() : null;
        displayedTitle = styled(title != null ? title : ready ? "Open Spotify" : "Set up widget", Typeface.BOLD);
        displayedArtist = styled(artist != null ? artist : meta != null ? "" :
            ready ? "Start a song" : "Allow notification access", Typeface.NORMAL);
        if(!retained && key!=null) {
            LastSong snapshot=LastSong.remember(key,title,artist,album,signature,usable,new Bitmap[]{images});
            if(snapshot!=null) {
                Context app=c.getApplicationContext();
                worker.execute(() -> snapshot.save(app));
            }
        }
        views.setTextViewText(R.id.title, displayedTitle);
        views.setTextViewText(R.id.artist, displayedArtist);
        views.setOnClickPendingIntent(R.id.card,launch);
        views.setOnClickPendingIntent(transition ? R.id.art_window : R.id.art,launch);
        views.setCompoundButtonChecked(R.id.play, playing(state));
        views.setContentDescription(R.id.play,playing(state) ? "Pause" : "Play");
        views.setOnCheckedChangeResponse(R.id.play, RemoteViews.RemoteResponse.fromPendingIntent(
            !live ? launch : command(c,"play")));
        int[] controls={R.id.prev,R.id.next};
        String[] names={"prev","next"};
        for (int j=0;j<controls.length;j++) {
            views.setOnClickPendingIntent(controls[j],!live ? launch : command(c,names[j]));
        }
        views.setViewVisibility(R.id.spotify_icon, spotify == null ? View.GONE : View.VISIBLE);
        if (spotify != null) {
            views.setOnClickPendingIntent(R.id.spotify_icon, PendingIntent.getActivity(c, 2, spotify,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        }
        for (int id : ids) {
            if(Wallpaper.showMarkers(c,id))continue;
            RemoteViews themed=new RemoteViews(views);
            themed.setImageViewBitmap(R.id.bg,Wallpaper.background(c,id));
            Bundle options = manager.getAppWidgetOptions(id);
            List<SizeF> sizes = options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES);
            Map<SizeF, RemoteViews> layouts = new LinkedHashMap<>();
            if (sizes != null && sizes.size() <= 16) {
                for (SizeF size : sizes) {
                    layouts.put(size, sized(c, themed, size.getWidth(), size.getHeight(), transition));
                }
            }
            RemoteViews widget = layouts.isEmpty() ? sized(c, themed,
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160),
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160), transition) :
                new RemoteViews(layouts);
            manager.updateAppWidget(id, widget);
        }
    }

    private static RemoteViews sized(Context c, RemoteViews base, float width, float height, boolean transition) {
        RemoteViews result = new RemoteViews(base);
        float fontScale = c.getResources().getConfiguration().fontScale;
        // Leave space for insets, the cover-to-title gap, two text lines and controls.
        float available = height - 69f - 36f * fontScale;
        float side = Math.max(1f, Math.min(0.44f * width, available));
        int coverView = transition ? R.id.art_window : R.id.art;
        result.setViewLayoutWidth(coverView, side, TypedValue.COMPLEX_UNIT_DIP);
        result.setViewLayoutHeight(coverView, side, TypedValue.COMPLEX_UNIT_DIP);
        float logoBox = Math.min(side, Math.min(width, height) * 0.16f + 8f);
        result.setViewLayoutWidth(R.id.spotify_icon, logoBox, TypedValue.COMPLEX_UNIT_DIP);
        result.setViewLayoutHeight(R.id.spotify_icon, logoBox, TypedValue.COMPLEX_UNIT_DIP);
        return result;
    }

    private static CharSequence styled(CharSequence text, int style) {
        for (String family : new String[]{"product-sans", "google-sans", "google-sans-text"}) {
            Typeface face = Typeface.create(family, style);
            if (!face.equals(Typeface.defaultFromStyle(style))) {
                SpannableString styled = new SpannableString(text);
                styled.setSpan(new TypefaceSpan(family), 0, styled.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                return styled;
            }
        }
        return text;
    }
}

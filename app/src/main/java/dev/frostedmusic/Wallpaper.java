package dev.frostedmusic;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.RemoteViews;
import java.io.File;

final class Wallpaper {
    private static final android.util.LruCache<Integer, Bitmap> backgrounds = new android.util.LruCache<>(8);
    static SharedPreferences prefs(Context c,int id) {
        return c.getSharedPreferences("wallpaper_"+id,Context.MODE_PRIVATE);
    }
    static File file(Context c,int id,String suffix) {
        return new File(c.getFilesDir(),"wallpaper_"+id+"."+suffix);
    }
    static void invalidate(int id) { backgrounds.remove(id); }
    static Bitmap background(Context c,int id) {
        if(prefs(c,id).getInt("blur",45)==0)return null;
        Bitmap cached=backgrounds.get(id);
        if(cached==null) {
            cached=BitmapFactory.decodeFile(file(c,id,"blurred").getPath());
            if(cached!=null)backgrounds.put(id,cached);
        }
        return cached;
    }
    static boolean showMarkers(Context c,int id) {
        if(!prefs(c,id).getBoolean("aligning",false))return false;
        RemoteViews markers=new RemoteViews(c.getPackageName(),R.layout.align);
        Intent configure=new Intent(c,WallpaperSetup.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);
        markers.setOnClickPendingIntent(R.id.align,PendingIntent.getActivity(c,id,configure,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
        AppWidgetManager.getInstance(c).updateAppWidget(id,markers);
        return true;
    }
    static void delete(Context c,int id) {
        invalidate(id);prefs(c,id).edit().clear().apply();
        file(c,id,"crop").delete();file(c,id,"blurred").delete();
    }
}

package dev.frostedmusic;

import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.*;

public class Setup extends Activity {
    static final String SPOTIFY = "com.spotify.music";
    static boolean allowed(Context c) {
        return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(
            new ComponentName(c, Sessions.class));
    }
    @Override protected void onCreate(Bundle state) { super.onCreate(state); }
    @Override protected void onResume() {
        super.onResume();
        boolean ready = allowed(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        int pad = (int)(24 * getResources().getDisplayMetrics().density);
        panel.setPadding(pad,pad,pad,pad);
        TextView intro = new TextView(this);
        intro.setTextSize(19);
        intro.setText(ready ? "Play a song in Spotify, then long-press your home screen and add the Frosted Music widget." :
            "Allow notification access so Frosted Music can read Spotify’s playback session and control it from your home screen.");
        panel.addView(intro);
        Button button = new Button(this);
        button.setText(ready ? "Open Spotify" : "Notification access");
        panel.addView(button);
        button.setOnClickListener(v -> {
            Intent target = ready ? getPackageManager().getLaunchIntentForPackage(SPOTIFY) :
                new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            if (target != null) startActivity(target);
            else Toast.makeText(this,"Install Spotify to use the player.",Toast.LENGTH_LONG).show();
        });
        TextView help=new TextView(this);
        help.setText("Add and resize Frosted Music on your home screen, then configure its wallpaper below. Re-align after moving the widget or changing wallpaper.");
        panel.addView(help);
        int[] ids=AppWidgetManager.getInstance(this).getAppWidgetIds(new ComponentName(this,PlayerWidget.class));
        for(int id:ids){
            Button settings=new Button(this);
            settings.setText(ids.length==1 ? "Wallpaper blur" : "Wallpaper blur · widget "+id);
            settings.setOnClickListener(v->startActivity(new Intent(this,WallpaperSetup.class)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)));
            panel.addView(settings);
        }
        setContentView(panel);
        PlayerWidget.refresh(this);
    }
}

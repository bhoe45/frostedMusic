package dev.frostedmusic;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.content.pm.*;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;
import java.util.*;

public class Setup extends Activity {
    static final String SPOTIFY="com.spotify.music", MYSPOT="dev.bhoe45.myspot";
    static boolean allowed(Context c) {
        return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(new ComponentName(c,Sessions.class));
    }
    static String selected(Context c,int id) {
        return c.getSharedPreferences("players",0).getString("player_"+id,SPOTIFY);
    }
    static void select(Context c,int id,String pkg) {
        c.getSharedPreferences("players",0).edit().putString("player_"+id,pkg).apply();
    }
    static String label(Context c,String pkg) {
        PackageManager pm=c.getPackageManager();
        try { return pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString(); }
        catch(PackageManager.NameNotFoundException e) { return SPOTIFY.equals(pkg)?"Spotify":pkg; }
    }
    static boolean owns(Context c,int id) {
        AppWidgetProviderInfo info=AppWidgetManager.getInstance(c).getAppWidgetInfo(id);
        return info!=null && new ComponentName(c,PlayerWidget.class).equals(info.provider);
    }
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout panel;
    void line(String text,int size) {
        TextView t=new TextView(this); t.setText(text); t.setTextSize(size);
        t.setPadding(0,dp(16),0,dp(8)); panel.addView(t);
    }
    void button(String text,Runnable action) {
        Button b=new Button(this); b.setText(text); b.setAllCaps(false);
        b.setOnClickListener(v->action.run()); panel.addView(b,-1,-2);
    }
    @Override protected void onResume() {
        super.onResume();
        ScrollView scroll=new ScrollView(this);
        panel=new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(22),dp(40),dp(22),dp(40)); scroll.addView(panel); setContentView(scroll);
        int target=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);
        if(target>0 && !owns(this,target)){finish();return;}
        line("Music player",26);
        if(!allowed(this)) button("Allow notification access",()->startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        int[] ids=target>0?new int[]{target}:AppWidgetManager.getInstance(this).getAppWidgetIds(new ComponentName(this,PlayerWidget.class));
        line(ids.length==0?"Add a widget to your home screen to choose its player.":"Choose a player for each widget. Playback controls require Android media session support.",16);
        for(int id:ids) {
            line("Widget "+id,18);
            button("Player · "+label(this,selected(this,id)),()->choose(id));
            button("Wallpaper blur",()->startActivity(new Intent(this,WallpaperSetup.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)));
        }
        PlayerWidget.refresh(this);
    }
    private void choose(int id) {
        PackageManager pm=getPackageManager();
        Map<String,String> labels=new HashMap<>();
        for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)) {
            String pkg=r.activityInfo.packageName;
            if(!pkg.equals(getPackageName())) labels.put(pkg,label(this,pkg));
        }
        List<String> packages=new ArrayList<>(labels.keySet());
        packages.sort(Comparator.comparingInt((String p)->p.equals(SPOTIFY)?0:p.equals(MYSPOT)?1:2)
            .thenComparing(labels::get,String.CASE_INSENSITIVE_ORDER));
        LinearLayout box=new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        EditText search=new EditText(this); search.setHint("Search installed apps"); search.setSingleLine(); box.addView(search);
        ListView list=new ListView(this); box.addView(list,-1,dp(360));
        List<String> matches=new ArrayList<>();
        ArrayAdapter<String> rows=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<>());
        list.setAdapter(rows);
        Runnable filter=()->{
            String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            matches.clear(); rows.clear();
            for(String p:packages) if((labels.get(p)+" "+p).toLowerCase(Locale.ROOT).contains(q)){
                matches.add(p); rows.add(labels.get(p)+(p.equals(selected(this,id))?"  ✓":"")+"\n"+p);
            }
        };
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){filter.run();}
            public void afterTextChanged(android.text.Editable s){}
        });
        filter.run();
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Widget "+id).setView(box).setNegativeButton("Cancel",null).show();
        list.setOnItemClickListener((parent,v,index,row)->{
            if(!owns(this,id)) { finish(); return; }
            select(this,id,matches.get(index)); dialog.dismiss(); Sessions.rebind(this);
            setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));
            if(getIntent().hasExtra(AppWidgetManager.EXTRA_APPWIDGET_ID)) finish(); else recreate();
        });
    }
}

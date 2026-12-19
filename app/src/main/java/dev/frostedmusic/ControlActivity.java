package dev.frostedmusic;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Activity PendingIntent permits opening the selected app even if a stale control was tapped. */
public class ControlActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            if(!PlayerWidget.performCommand(this,getIntent())) {
                int id=getIntent().getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,-1);
                if(!Setup.owns(this,id)) return;
                Intent open=getPackageManager().getLaunchIntentForPackage(Setup.selected(this,id));
                if(open==null) open=new Intent(this,Setup.class);
                startActivity(open);
                PlayerWidget.refresh(this);
            }
        } finally { finish(); }
    }
}

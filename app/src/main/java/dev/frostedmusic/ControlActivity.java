package dev.frostedmusic;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Activity PendingIntent permits opening Spotify even if a stale control was tapped. */
public class ControlActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            if(!PlayerWidget.performCommand(this,getIntent())) {
                Intent open=getPackageManager().getLaunchIntentForPackage(Setup.SPOTIFY);
                if(open==null) open=new Intent(this,Setup.class);
                startActivity(open);
                PlayerWidget.refresh(this);
            }
        } finally { finish(); }
    }
}

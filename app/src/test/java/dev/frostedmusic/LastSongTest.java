package dev.frostedmusic;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import java.io.File;
import java.io.FileOutputStream;
import android.media.session.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class LastSongTest {
    Context context;
    @Before public void setup() throws Exception {
        context=RuntimeEnvironment.getApplication();
        new File(context.getFilesDir(),"last-song-v1").delete();
        resetProcess();
        store.load(context);
    }
    LastSong.Store store;
    private void resetProcess(){store=new LastSong.Store(Setup.SPOTIFY);}
    @Test public void twoWidgetsKeepIndependentPlayers(){
        Setup.select(context,101,Setup.MYSPOT);
        assertEquals(Setup.SPOTIFY,Setup.selected(context,102));
        Setup.select(context,102,"test.other");
        assertEquals(Setup.MYSPOT,Setup.selected(context,101));
        Setup.select(context,101,null);
        assertEquals("test.other",Setup.selected(context,102));
    }
    @Test public void sameTrackIdDoesNotMixPlayersAfterRestart(){
        store.save(context,song("same",12));
        store=new LastSong.Store(Setup.MYSPOT);
        store.save(context,song("same",99));
        assertEquals(12,new LastSong.Store(Setup.SPOTIFY).load(context).signature);
        assertEquals(99,new LastSong.Store(Setup.MYSPOT).load(context).signature);
    }
    private LastSong song(String id, long signature) {
        Bitmap image=Bitmap.createBitmap(12,12,Bitmap.Config.ARGB_8888);
        image.eraseColor(0xff998877);
        return store.remember(id,"Title "+id,"Artist","Album",signature,true,new Bitmap[]{image});
    }
    @Test public void restoresMetadataAndArtAfterProcessRestart() throws Exception {
        store.save(context,song("a",42));
        resetProcess();
        LastSong result=store.load(context);
        assertNotNull(result); assertEquals("a",result.key); assertTrue(result.hasArt);
        assertEquals(42,result.signature); assertEquals(12,result.images[0].getWidth());
        assertEquals("Title a",result.metadata().getDescription().getTitle().toString());
        assertEquals("Artist",result.metadata().getDescription().getSubtitle().toString());
    }
    @Test public void emptyMetadataCannotEraseLastSong() {
        LastSong previous=song("a",42);
        assertNull(store.remember(null,null,null,null,0,false,null));
        assertNull(store.remember("b","  ",null,null,0,false,null));
        assertSame(previous,store.load(context));
    }
    @Test public void delayedOlderWriteCannotReplaceNewSong() throws Exception {
        LastSong older=song("a",1), newer=song("b",2);
        store.save(context,newer); store.save(context,older); resetProcess();
        assertEquals("b",store.load(context).key);
    }
    @Test public void identicalRefreshDoesNotQueueAnotherDiskWrite() {
        LastSong first=song("a",1);
        assertNull(song("a",1)); assertSame(first,store.load(context));
    }
    @Test public void damagedSnapshotFallsBackWithoutCrashing() throws Exception {
        try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"last-song-v1"))) {
            out.write(new byte[]{0,0,0,1,0});
        }
        resetProcess(); assertNull(store.load(context));
    }
    @Test public void controlsReportUnavailableSession() {
        assertFalse(PlayerWidget.performCommand(context,new android.content.Intent().setAction("play")));
        assertFalse(PlayerWidget.performCommand(context,new android.content.Intent().setAction("next")));
        assertFalse(PlayerWidget.performCommand(context,new android.content.Intent().setAction("prev")));
    }

    @Test public void neverUsesAnotherPlayersActiveSession(){
        MediaSession session=new MediaSession(context,"widget-test");
        try {

            MediaController active=session.getController();
            org.robolectric.shadows.ShadowMediaController shadow=org.robolectric.shadow.api.Shadow.extract(active);
            shadow.setPackageName(Setup.MYSPOT);
            shadow.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING,0,1).build());
            java.util.List<MediaController> list=java.util.Collections.singletonList(active);
            assertNull(Sessions.find(list,"other.music.app"));
            assertSame(active,Sessions.find(list,Setup.MYSPOT));
        } finally {session.release();}
    }
}

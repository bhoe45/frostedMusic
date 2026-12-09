package dev.frostedmusic;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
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
        LastSong.load(context);
    }
    private void resetProcess() throws Exception {
        Field loaded=LastSong.class.getDeclaredField("loaded"); loaded.setAccessible(true); loaded.set(null,false);
        Field current=LastSong.class.getDeclaredField("current"); current.setAccessible(true); current.set(null,null);
    }
    private LastSong song(String id, long signature) {
        Bitmap image=Bitmap.createBitmap(12,12,Bitmap.Config.ARGB_8888);
        image.eraseColor(0xff998877);
        return LastSong.remember(id,"Title "+id,"Artist","Album",signature,true,new Bitmap[]{image});
    }
    @Test public void restoresMetadataAndArtAfterProcessRestart() throws Exception {
        song("a",42).save(context);
        resetProcess();
        LastSong result=LastSong.load(context);
        assertNotNull(result); assertEquals("a",result.key); assertTrue(result.hasArt);
        assertEquals(42,result.signature); assertEquals(12,result.images[0].getWidth());
        assertEquals("Title a",result.metadata().getDescription().getTitle().toString());
        assertEquals("Artist",result.metadata().getDescription().getSubtitle().toString());
    }
    @Test public void emptyMetadataCannotEraseLastSong() {
        LastSong previous=song("a",42);
        assertNull(LastSong.remember(null,null,null,null,0,false,null));
        assertNull(LastSong.remember("b","  ",null,null,0,false,null));
        assertSame(previous,LastSong.load(context));
    }
    @Test public void delayedOlderWriteCannotReplaceNewSong() throws Exception {
        LastSong older=song("a",1), newer=song("b",2);
        newer.save(context); older.save(context); resetProcess();
        assertEquals("b",LastSong.load(context).key);
    }
    @Test public void identicalRefreshDoesNotQueueAnotherDiskWrite() {
        LastSong first=song("a",1);
        assertNull(song("a",1)); assertSame(first,LastSong.load(context));
    }
    @Test public void damagedSnapshotFallsBackWithoutCrashing() throws Exception {
        try(FileOutputStream out=new FileOutputStream(new File(context.getFilesDir(),"last-song-v1"))) {
            out.write(new byte[]{0,0,0,1,0});
        }
        resetProcess(); assertNull(LastSong.load(context));
    }
    @Test public void controlsReportUnavailableSession() {
        assertFalse(PlayerWidget.performCommand(context,new android.content.Intent().setAction("play")));
        assertFalse(PlayerWidget.performCommand(context,new android.content.Intent().setAction("next")));
        assertFalse(PlayerWidget.performCommand(context,new android.content.Intent().setAction("prev")));
    }
}

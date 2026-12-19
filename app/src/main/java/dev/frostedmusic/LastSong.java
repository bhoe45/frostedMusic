package dev.frostedmusic;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.util.AtomicFile;
import java.io.*;

/** One atomic snapshot keeps song text and artwork from different tracks apart. */
final class LastSong {
    final String key, title, artist, album;
    final long signature;
    final boolean hasArt;
    final Bitmap[] images;


    LastSong(String key, String title, String artist, String album, long signature,
             boolean hasArt, Bitmap[] images) {
        this.key=key; this.title=title; this.artist=artist; this.album=album;
        this.signature=signature; this.hasArt=hasArt; this.images=images;
    }
    MediaMetadata metadata() {
        return new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID,key)
            .putString(MediaMetadata.METADATA_KEY_TITLE,title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM,album).build();
    }

    static final class Store {
    private final String player;
    private boolean loaded;
    private volatile LastSong current;
    Store(String player) { this.player=player; }
    private AtomicFile file(Context c) {
        return new AtomicFile(new File(c.getFilesDir(), Setup.SPOTIFY.equals(player)?"last-song-v1":"last-song-v1-"+player));
    }
    LastSong load(Context c) {
        if (loaded) return current;
        loaded=true;
        try (DataInputStream in=new DataInputStream(file(c).openRead())) {
            if (in.readInt()!=1) return null;
            String key=in.readUTF(), title=in.readUTF(), artist=in.readUTF(), album=in.readUTF();
            long signature=in.readLong(); boolean hasArt=in.readBoolean();
            int count=in.readInt();
            if (count<1 || count>3) return null;
            Bitmap[] images=new Bitmap[count];
            for(int i=0;i<count;i++) {
                int size=in.readInt();
                if(size<1 || size>8*1024*1024) return null;
                byte[] bytes=new byte[size]; in.readFully(bytes);
                images[i]=BitmapFactory.decodeByteArray(bytes,0,size);
                if(images[i]==null) return null;
            }
            if (!key.isEmpty() && !title.trim().isEmpty())
                current=new LastSong(key,title,artist,album,signature,hasArt,images);
        } catch(IOException | RuntimeException ignored) { /* Keep the normal first-use card. */ }
        return current;
    }
    LastSong remember(String key, CharSequence title, CharSequence artist, String album,
                             long signature, boolean hasArt, Bitmap[] images) {
        if(key==null || title==null || title.toString().trim().isEmpty()) return null;
        String t=title.toString(), a=artist==null ? "" : artist.toString(), al=album==null ? "" : album;
        LastSong old=current;
        if(old!=null && old.key.equals(key) && old.title.equals(t) && old.artist.equals(a)
            && old.album.equals(al) && old.signature==signature && old.hasArt==hasArt) return null;
        return current=new LastSong(key,t,a,al,signature,hasArt,images);
    }
    void save(Context c,LastSong song) {
        if(current!=song) return; // A newer song already superseded this queued write.
        AtomicFile target=file(c);
        FileOutputStream stream=null;
        try {
            stream=target.startWrite();
            DataOutputStream out=new DataOutputStream(stream);
            out.writeInt(1); out.writeUTF(song.key); out.writeUTF(song.title); out.writeUTF(song.artist); out.writeUTF(song.album);
            out.writeLong(song.signature); out.writeBoolean(song.hasArt); out.writeInt(song.images.length);
            for(Bitmap image:song.images) {
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                if(!image.compress(Bitmap.CompressFormat.PNG,100,bytes)) throw new IOException("PNG encoding failed");
                out.writeInt(bytes.size()); bytes.writeTo(out);
            }
            out.flush(); target.finishWrite(stream);
        } catch(IOException | RuntimeException e) {
            if(stream!=null) target.failWrite(stream);
        }
    }
}
}

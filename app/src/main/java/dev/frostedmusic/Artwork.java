package dev.frostedmusic;

import android.graphics.*;

final class Artwork {
    private static final Paint FILTER = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static Bitmap crop(Bitmap source, int size) {
        Bitmap out = Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        if (source == null || source.isRecycled()) return out;
        if (source.getConfig() == Bitmap.Config.HARDWARE) source = source.copy(Bitmap.Config.ARGB_8888,false);
        int side = Math.min(source.getWidth(),source.getHeight());
        int x = (source.getWidth()-side)/2, y = (source.getHeight()-side)/2;
        new Canvas(out).drawBitmap(source,new Rect(x,y,x+side,y+side),new Rect(0,0,size,size),FILTER);
        return out;
    }
    static final class Sample {
        final long signature;
        final boolean disc;
        Sample(Bitmap source) {
            Bitmap thumb = crop(source, 40);
            int[] rgb = new int[1600];
            thumb.getPixels(rgb, 0, 40, 0, 0, 40, 40);
            thumb.recycle();
            long hash = 1469598103934665603L;
            for (int color : rgb) hash = (hash ^ color) * 1099511628211L;
            signature = hash;
            disc = Placeholder.matches(rgb);
        }
    }

    static Bitmap render(Bitmap raw) {
        Bitmap cover=crop(raw,352);
        if(raw==null)cover.eraseColor(0xff293e50);
        return cover;
    }
}

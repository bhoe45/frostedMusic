package dev.frostedmusic;

final class Placeholder {
    // Artwork.Sample provides a 40 x 40 crop. Composite the probe over the
    // widget's art backing: a transparent field and opaque black rings have
    // identical RGB channels until their alpha is taken into account.
    static boolean matches(int[] pixels) {
        boolean empty = true;
        for (int p : pixels) {
            if ((p >>> 24) > 8) { empty = false; break; }
        }
        if (empty) return true;
        int field = composite(pixels[820]);
        int hits = 0;
        for (int i = 0; i < 12; i++) {
            double angle = Math.PI * i / 6;
            int inner = radial(pixels, angle, 5);
            int outer = radial(pixels, angle, 16.5);
            if (distance(field, radial(pixels, angle, 11)) < 35 &&
                distance(inner, outer) < 45 && distance(field, inner) > 45 &&
                (inner & 255) < (field & 255) && (inner >>> 16) < (field >>> 16)) hits++;
        }
        return hits >= 10;
    }
    private static int radial(int[] pixels, double angle, double radius) {
        int x = (int)Math.round(19.5 + radius * Math.cos(angle));
        int y = (int)Math.round(19.5 + radius * Math.sin(angle));
        return composite(pixels[y * 40 + x]);
    }
    private static int composite(int pixel) {
        int alpha = pixel >>> 24;
        int r = channel(pixel >> 16, 40, alpha);
        int g = channel(pixel >> 8, 54, alpha);
        int b = channel(pixel, 68, alpha);
        return (r << 16) | (g << 8) | b;
    }
    private static int channel(int value, int backing, int alpha) {
        return ((value & 255) * alpha + backing * (255 - alpha)) / 255;
    }
    private static int distance(int a, int b) {
        return Math.abs((a >>> 16) - (b >>> 16)) +
            Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) + Math.abs((a & 255) - (b & 255));
    }
}

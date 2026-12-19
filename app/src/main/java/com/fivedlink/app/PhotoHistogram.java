package com.fivedlink.app;

final class PhotoHistogram {
    final int[] luminance = new int[256];
    final int[][] rgb = new int[3][256];
    final int pixelCount;
    final int highlights;
    final int shadows;

    PhotoHistogram(int[] pixels) {
        pixelCount = pixels.length;
        int bright = 0;
        int dark = 0;
        for (int pixel : pixels) {
            int red = (pixel >>> 16) & 255;
            int green = (pixel >>> 8) & 255;
            int blue = pixel & 255;
            rgb[0][red]++;
            rgb[1][green]++;
            rgb[2][blue]++;
            luminance[(54 * red + 183 * green + 19 * blue + 128) >> 8]++;
            if (isHighlight(pixel)) {
                bright++;
            }
            if (isShadow(pixel)) {
                dark++;
            }
        }
        highlights = bright;
        shadows = dark;
    }

    static boolean isHighlight(int pixel) {
        return (pixel & 0xff0000) == 0xff0000 || (pixel & 0xff00) == 0xff00 || (pixel & 255) == 255;
    }

    static boolean isShadow(int pixel) {
        return (pixel & 0xffffff) == 0;
    }
}

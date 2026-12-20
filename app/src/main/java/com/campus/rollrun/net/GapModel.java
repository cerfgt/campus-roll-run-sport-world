package com.campus.rollrun.net;

import android.graphics.Bitmap;

/** Local template matcher: RGB pixels under the opaque part of the official puzzle slice. */
public final class GapModel implements GeeTestController.Model {
    @Override public int locateGap(Bitmap background) { return -1; }

    public int locateGap(Bitmap background, Bitmap slice, int expectedY) {
        if (background == null || slice == null) return -1;
        int bw = background.getWidth(), bh = background.getHeight();
        int sw = slice.getWidth(), sh = slice.getHeight();
        if (bw < 100 || bh < 60 || sw > bw || sh > bh) return -1;
        int y0 = Math.max(0, expectedY - 10), y1 = Math.min(bh - sh, expectedY + 60);
        double best = Double.MAX_VALUE;
        int bestX = -1;
        for (int y = y0; y <= y1; y++) {
            for (int x = Math.max(50, bw / 5); x <= bw - sw; x++) {
                double error = 0;
                int count = 0;
                for (int sy = 0; sy < sh; sy += 2) {
                    for (int sx = 0; sx < sw; sx += 2) {
                        int pixel = slice.getPixel(sx, sy);
                        if (((pixel >>> 24) & 255) < 220) continue;
                        int target = background.getPixel(x + sx, y + sy);
                        error += distance(pixel, target);
                        count++;
                    }
                }
                if (count < 20) return -1;
                error /= count;
                if (error < best) { best = error; bestX = x; }
            }
        }
        return best <= 60.0 ? bestX : -1;
    }

    private static int distance(int a, int b) {
        return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255))
                + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255))
                + Math.abs((a & 255) - (b & 255));
    }
}

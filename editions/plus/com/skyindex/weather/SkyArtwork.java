package com.skyindex.weather;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Shader;

import java.io.IOException;
import java.io.InputStream;

final class SkyArtwork {
    private static BitmapRegionDecoder atlas;
    private static Bitmap cachedTile;
    private static int cachedTileId = -1;
    private static Bitmap cachedWidget;
    private static int cachedWidgetTile = -1;

    static int tile(int code, boolean day) {
        if (code >= 51 && !((code >= 71 && code <= 77) || code == 85 || code == 86)) return 4;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86 || code == 45 || code == 48) return 5;
        if (!day) return 3;
        if (code == 3) return 2;
        return code == 2 ? 1 : 0;
    }

    static synchronized Bitmap picture(Context context, int tile) {
        if (tile == cachedTileId) return cachedTile;
        if (atlas == null) {
            try (InputStream stream = context.getResources().openRawResource(R.drawable.weather_atlas)) {
                atlas = BitmapRegionDecoder.newInstance(stream, false);
            } catch (IOException ignored) {
                // Full-image decoding can still work when region decoding is unavailable.
            }
        }
        Bitmap picture = atlas == null ? null
                : atlas.decodeRegion(tileBounds(atlas.getWidth(), atlas.getHeight(), tile), null);
        if (picture == null) {
            Bitmap source = BitmapFactory.decodeResource(context.getResources(), R.drawable.weather_atlas);
            if (source != null) {
                Rect bounds = tileBounds(source.getWidth(), source.getHeight(), tile);
                picture = Bitmap.createBitmap(source, bounds.left, bounds.top, bounds.width(), bounds.height());
            }
        }
        cachedTile = picture;
        cachedTileId = tile;
        return picture;
    }

    private static Rect tileBounds(int width, int height, int tile) {
        int cellWidth = width / 3;
        int cellHeight = height / 2;
        int left = tile % 3 * cellWidth;
        int top = tile / 3 * cellHeight;
        return new Rect(left + 2, top + 2, left + cellWidth - 2, top + cellHeight - 2);
    }

    static void crop(Bitmap source, int width, int height, Rect target) {
        int cellWidth = source.getWidth();
        int cellHeight = source.getHeight();
        float fit = Math.max(width / (float) cellWidth, height / (float) cellHeight);
        int cropWidth = Math.min(cellWidth, Math.round(width / fit));
        int cropHeight = Math.min(cellHeight, Math.round(height / fit));
        int x = (cellWidth - cropWidth) * 2 / 3;
        int y = (cellHeight - cropHeight) / 3;
        target.set(x, y, x + cropWidth, y + cropHeight);
    }

    static synchronized Bitmap widgetBackground(Context context, int tile) {
        if (tile == cachedWidgetTile && cachedWidget != null) return cachedWidget;
        final int width = 400;
        final int height = 300;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Path outline = new Path();
        outline.addRoundRect(0, 0, width, height, 30, 30, Path.Direction.CW);
        canvas.clipPath(outline);
        canvas.drawColor(0xff112642);
        Bitmap image = picture(context, tile);
        if (image != null) {
            Rect crop = new Rect();
            crop(image, width, height, crop);
            paint.setColor(0xffffffff);
            canvas.drawBitmap(image, crop, new Rect(0, 0, width, height), paint);
        }
        paint.setShader(new LinearGradient(0, 0, 0, height,
                new int[] {0xa5081428, 0x34081428, 0xe5081428},
                new float[] {0, .36f, 1}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(new LinearGradient(0, 0, width, 0, 0xa8091428, 0x00091428, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, paint);
        cachedWidget = bitmap;
        cachedWidgetTile = tile;
        return bitmap;
    }

    private SkyArtwork() {}
}

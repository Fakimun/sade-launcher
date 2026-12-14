package tr.sade.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

/** Bitmap yardımcıları: kırpma, hızlı bulanıklaştırma, baskın renk, basit ikonlar. */
final class Gfx {
    private Gfx() { }

    static Bitmap fromDrawable(Drawable d, int w, int h) {
        if (d == null) return null;
        if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) {
            return ((BitmapDrawable) d).getBitmap();
        }
        int iw = d.getIntrinsicWidth() > 0 ? d.getIntrinsicWidth() : w;
        int ih = d.getIntrinsicHeight() > 0 ? d.getIntrinsicHeight() : h;
        Bitmap b = Bitmap.createBitmap(iw, ih, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, iw, ih);
        d.draw(c);
        return b;
    }

    /** Kaynağı hedef en-boy oranına göre ortadan kırpıp ölçekler. */
    static Bitmap centerCrop(Bitmap src, int w, int h) {
        float sr = (float) src.getWidth() / src.getHeight();
        float tr = (float) w / h;
        int cw = src.getWidth(), ch = src.getHeight(), cx = 0, cy = 0;
        if (sr > tr) { cw = Math.round(ch * tr); cx = (src.getWidth() - cw) / 2; }
        else { ch = Math.round(cw / tr); cy = (src.getHeight() - ch) / 2; }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        c.drawBitmap(src, new Rect(cx, cy, cx + cw, cy + ch), new Rect(0, 0, w, h), p);
        return out;
    }

    /** Küçük boyuta indirip 3 geçişli kutu bulanıklığı (Gauss yaklaşımı). Ekranda büyütülünce yumuşak görünür. */
    static Bitmap blur(Bitmap src, int w, int h, int r) {
        Bitmap s = centerCrop(src, w, h);
        int[] p = new int[w * h];
        s.getPixels(p, 0, w, 0, 0, w, h);
        int[] tmp = new int[w * h];
        for (int k = 0; k < 3; k++) {
            boxH(p, tmp, w, h, r);
            boxV(tmp, p, w, h, r);
        }
        return Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888);
    }

    private static void boxH(int[] in, int[] out, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w, sr = 0, sg = 0, sb = 0;
            for (int i = -r; i <= r; i++) {
                int c = in[row + clamp(i, 0, w - 1)];
                sr += (c >> 16) & 255; sg += (c >> 8) & 255; sb += c & 255;
            }
            for (int x = 0; x < w; x++) {
                out[row + x] = 0xFF000000 | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                int a = in[row + clamp(x + r + 1, 0, w - 1)];
                int b = in[row + clamp(x - r, 0, w - 1)];
                sr += ((a >> 16) & 255) - ((b >> 16) & 255);
                sg += ((a >> 8) & 255) - ((b >> 8) & 255);
                sb += (a & 255) - (b & 255);
            }
        }
    }

    private static void boxV(int[] in, int[] out, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int x = 0; x < w; x++) {
            int sr = 0, sg = 0, sb = 0;
            for (int i = -r; i <= r; i++) {
                int c = in[clamp(i, 0, h - 1) * w + x];
                sr += (c >> 16) & 255; sg += (c >> 8) & 255; sb += c & 255;
            }
            for (int y = 0; y < h; y++) {
                out[y * w + x] = 0xFF000000 | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                int a = in[clamp(y + r + 1, 0, h - 1) * w + x];
                int b = in[clamp(y - r, 0, h - 1) * w + x];
                sr += ((a >> 16) & 255) - ((b >> 16) & 255);
                sg += ((a >> 8) & 255) - ((b >> 8) & 255);
                sb += (a & 255) - (b & 255);
            }
        }
    }

    private static int clamp(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }

    /** Doygunluğa göre ağırlıklı ortalama renk; çok koyu/soluk sonuçları canlandırır. */
    static int dominant(Bitmap b) {
        Bitmap s = Bitmap.createScaledBitmap(b, 24, 24, true);
        float[] hsv = new float[3];
        double wr = 0, wg = 0, wb = 0, wt = 0;
        for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
            int c = s.getPixel(x, y);
            Color.colorToHSV(c, hsv);
            double wgt = 0.05 + hsv[1] * hsv[2];
            wr += Color.red(c) * wgt; wg += Color.green(c) * wgt; wb += Color.blue(c) * wgt; wt += wgt;
        }
        int c = Color.rgb((int) (wr / wt), (int) (wg / wt), (int) (wb / wt));
        Color.colorToHSV(c, hsv);
        hsv[1] = Math.min(1f, hsv[1] * 1.25f + 0.1f);
        hsv[2] = Math.max(0.45f, Math.min(0.85f, hsv[2]));
        return Color.HSVToColor(hsv);
    }

    /** Siyah ekran (DRM korumalı uygulama) kontrolü. */
    static boolean isMostlyBlack(Bitmap b) {
        Bitmap s = Bitmap.createScaledBitmap(b, 16, 9, true);
        long sum = 0;
        for (int y = 0; y < 9; y++) for (int x = 0; x < 16; x++) {
            int c = s.getPixel(x, y);
            sum += Color.red(c) + Color.green(c) + Color.blue(c);
        }
        return sum / (16 * 9 * 3) < 8;
    }

    /** Basit vektör ikonlar: oynat üçgeni, 3x3 ızgara, büyüteç, bilgi. */
    static class Icon extends Drawable {
        static final int PLAY = 0, GRID = 1, SEARCH = 2, INFO = 3;
        final int type;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Icon(int type, int color) {
            this.type = type;
            p.setColor(color);
        }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float w = b.width(), h = b.height(), l = b.left, t = b.top;
            if (type == PLAY) {
                Path path = new Path();
                path.moveTo(l + w * 0.22f, t + h * 0.12f);
                path.lineTo(l + w * 0.88f, t + h * 0.5f);
                path.lineTo(l + w * 0.22f, t + h * 0.88f);
                path.close();
                p.setStyle(Paint.Style.FILL);
                c.drawPath(path, p);
            } else if (type == GRID) {
                p.setStyle(Paint.Style.FILL);
                float cell = w / 3.6f, gap = (w - cell * 3) / 2;
                for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
                    float x = l + i * (cell + gap), y = t + j * (cell + gap);
                    c.drawRoundRect(new RectF(x, y, x + cell, y + cell), cell * 0.3f, cell * 0.3f, p);
                }
            } else if (type == SEARCH) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.12f);
                p.setStrokeCap(Paint.Cap.ROUND);
                c.drawCircle(l + w * 0.42f, t + h * 0.42f, w * 0.28f, p);
                c.drawLine(l + w * 0.63f, t + h * 0.63f, l + w * 0.88f, t + h * 0.88f, p);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.1f);
                c.drawCircle(l + w / 2, t + h / 2, w * 0.42f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(l + w / 2, t + h * 0.3f, w * 0.06f, p);
                c.drawRect(l + w * 0.45f, t + h * 0.42f, l + w * 0.55f, t + h * 0.74f, p);
            }
        }

        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}

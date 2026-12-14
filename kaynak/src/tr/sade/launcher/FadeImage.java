package tr.sade.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.view.View;

/**
 * Tam ekran bir bitmap'in yalnızca alt kısmını çizer; üst kenarı yumuşakça kaybolur.
 * Kullanıcı fotoğrafında alttaki "buzlu" bant için.
 */
class FadeImage extends View {
    Bitmap bmp;
    final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
    final Paint mask = new Paint();
    final Matrix m = new Matrix();

    FadeImage(Context c) {
        super(c);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    void set(Bitmap b) { bmp = b; invalidate(); }

    @Override
    protected void onDraw(Canvas c) {
        if (bmp == null) return;
        int w = getWidth(), h = getHeight();
        View root = getRootView();
        int sw = root.getWidth(), sh = root.getHeight();
        // bitmap'i tüm ekrana göre ölçekle, bu görünümün denk geldiği alt kısmı çiz
        float sc = Math.max((float) sw / bmp.getWidth(), (float) sh / bmp.getHeight());
        m.reset();
        m.setScale(sc, sc);
        m.postTranslate((sw - bmp.getWidth() * sc) / 2f, (sh - bmp.getHeight() * sc) / 2f - (sh - h));
        int save = c.saveLayer(0, 0, w, h, null);
        c.drawBitmap(bmp, m, p);
        mask.setShader(new LinearGradient(0, 0, 0, h * 0.55f, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, mask);
        c.restoreToCount(save);
    }
}

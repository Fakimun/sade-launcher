package tr.sade.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 3D silindir çekmece: öğeler sanal bir çarkın çevresine dizilir.
 * Ortadaki öğe düz ve büyük; yanlar küçülüp içe döner. Döngüseldir (sona gelince başa sarar).
 */
class Carousel extends FrameLayout {

    interface Listener {
        void onSelect(int index);
        void onClick(int index);
        void onLongClick(int index);
        void onUp();
    }

    final List<View> items = new ArrayList<>();
    Listener listener;
    float pos = 0f;
    int target = 0;
    ValueAnimator anim;
    float radius, persp, thetaDeg = 30f;
    Integer[] order = new Integer[0];
    final float[] depth = new float[64];
    boolean longFired;
    // düz dok modu
    boolean flat;
    float spacing, extra, focusScale = 0.32f, lift;

    Carousel(Context c, float density) {
        super(c);
        radius = 540 * density;
        persp = 700 * density;
        setChildrenDrawingOrderEnabled(true);
        setClipChildren(false);
        setClipToPadding(false);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
    }

    void setItems(List<View> views, int w, int h, int keepIndex) {
        removeAllViews();
        items.clear();
        items.addAll(views);
        for (View v : views) {
            v.setCameraDistance(9000 * getResources().getDisplayMetrics().density);
            addView(v, new LayoutParams(w, h, Gravity.CENTER));
        }
        int n = Math.max(1, items.size());
        target = ((keepIndex % n) + n) % n;
        pos = target;
        layoutItems();
    }

    int count() { return items.size(); }

    int selected() {
        int n = items.size();
        return n == 0 ? 0 : ((target % n) + n) % n;
    }

    float wrap(float d) {
        int n = items.size();
        float half = n / 2f;
        while (d > half) d -= n;
        while (d < -half) d += n;
        return d;
    }

    void layoutItems() {
        int n = items.size();
        if (order.length != n) order = new Integer[n];
        double th = Math.toRadians(thetaDeg);
        for (int i = 0; i < n; i++) {
            View v = items.get(i);
            float d = wrap(i - pos);
            float ad = Math.abs(d);
            if (flat) {
                // Düz dok: odaktaki simge ortada büyür, komşular ona yer açar
                float near = Math.min(1f, ad);
                float x = d * spacing + Math.signum(d) * near * extra;
                float s = 1f + focusScale * Math.max(0f, 1f - ad);
                v.setTranslationX(x);
                v.setScaleX(s);
                v.setScaleY(s);
                v.setTranslationY(-Math.max(0f, 1f - ad) * lift);
                v.setRotationY(0);
                float alpha = ad > 4.6f ? 0f : (ad > 3.6f ? (4.6f - ad) : 1f);
                v.setAlpha(alpha);
                v.setVisibility(alpha <= 0.01f ? INVISIBLE : VISIBLE);
                View dim = v.findViewWithTag("dim");
                if (dim != null) dim.setAlpha(Math.min(0.35f, near * 0.12f + (hasFocus() ? 0f : 0.15f)));
                View ring = v.findViewWithTag("ring");
                if (ring != null) ring.setAlpha(hasFocus() ? Math.max(0f, 1f - ad * 2f) : 0f);
                depth[i] = ad;
                order[i] = i;
                continue;
            }
            double a = d * th;
            float x = (float) (Math.sin(a) * radius);
            float z = (float) ((Math.cos(a) - 1) * radius);
            float s = persp / (persp - z * 2.2f);
            v.setTranslationX(x);
            v.setScaleX(s);
            v.setScaleY(s);
            v.setRotationY(-d * thetaDeg);
            float alpha = ad > 3.4f ? 0f : (ad > 2.6f ? (3.4f - ad) / 0.8f : 1f);
            v.setAlpha(alpha);
            v.setVisibility(alpha <= 0.01f ? INVISIBLE : VISIBLE);
            View dim = v.findViewWithTag("dim");
            if (dim != null) dim.setAlpha(Math.min(0.7f, ad * 0.38f + (hasFocus() ? 0f : 0.18f)));
            View ring = v.findViewWithTag("ring");
            if (ring != null) ring.setAlpha(hasFocus() ? Math.max(0f, 1f - ad * 2f) : 0f);
            depth[i] = ad;
            order[i] = i;
        }
        Arrays.sort(order, (p, q) -> Float.compare(depth[q], depth[p]));
        invalidate();
    }

    @Override
    protected int getChildDrawingOrder(int childCount, int i) {
        if (order.length != childCount) return i;
        return order[i];
    }

    void move(int dir) {
        if (items.isEmpty()) return;
        target += dir;
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(pos, target);
        anim.setDuration(330);
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(a -> {
            pos = (float) a.getAnimatedValue();
            layoutItems();
        });
        anim.start();
        if (listener != null) listener.onSelect(selected());
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent e) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT: move(-1); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: move(1); return true;
            case KeyEvent.KEYCODE_DPAD_UP: if (listener != null) listener.onUp(); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (e.getRepeatCount() == 0) { e.startTracking(); longFired = false; }
                return true;
        }
        return super.onKeyDown(keyCode, e);
    }

    @Override
    public boolean onKeyLongPress(int keyCode, KeyEvent e) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            longFired = true;
            if (listener != null) listener.onLongClick(selected());
            return true;
        }
        return super.onKeyLongPress(keyCode, e);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent e) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (!longFired && !e.isCanceled() && listener != null) listener.onClick(selected());
            longFired = false;
            return true;
        }
        return super.onKeyUp(keyCode, e);
    }

    @Override
    protected void onFocusChanged(boolean gain, int dir, android.graphics.Rect prev) {
        super.onFocusChanged(gain, dir, prev);
        layoutItems();
    }
}

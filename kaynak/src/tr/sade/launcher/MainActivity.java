package tr.sade.launcher;

import static tr.sade.launcher.Lang.L;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.Size;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sade 3: düz simge doku + cam önizleme paneli + sinema sahnesi + ortam (boşta) ekranı.
 *
 * İki ana mod:
 *  - Varsayılan: arka plan odaktaki uygulamadan gelir. Normal uygulamalarda ortada cam bir
 *    önizleme paneli, sinema uygulamalarında tam ekran sahne + solda başlık ve düğmeler.
 *  - Kullanıcı fotoğrafı: fotoğraf net ve sabit; önizlemeler kapalı. Solda büyük saat,
 *    altta yumuşak buzlu bant ve dok.
 * Her iki modda da 60 sn hareketsizlikte arayüz sönüp büyük saatli ortam ekranı kalır.
 */
public class MainActivity extends Activity {

    static final String[] DEFAULT_FAVS = {
            "org.smarttube.stable", "com.google.android.youtube.tv", "com.apple.atve.androidtv.appletv",
            "com.instantbits.cast.receiver", "org.localsend.localsend_app", "com.android.vending",
            "com.droidlogic.FileBrower", "com.define.retro"
    };
    static final Set<String> CINEMA = new HashSet<>(Arrays.asList(
            "org.smarttube.stable", "com.google.android.youtube.tv", "com.apple.atve.androidtv.appletv",
            "com.disney.disneyplus", "com.amazon.amazonvideo.livingroom"));
    static final Map<String, String[]> DESC = new HashMap<>();
    static {
        DESC.put("org.smarttube.stable", new String[]{"Reklamsız YouTube deneyimi. SponsorBlock ve 4K desteğiyle.", "Ad-free YouTube with SponsorBlock and 4K support."});
        DESC.put("com.google.android.youtube.tv", new String[]{"Videolar, müzik, canlı yayınlar ve abonelikleriniz.", "Videos, music, live streams and your subscriptions."});
        DESC.put("com.apple.atve.androidtv.appletv", new String[]{"Apple TV+ dizi ve filmleri, kanallar ve kiralık içerikler.", "Apple TV+ shows and movies, channels and rentals."});
        DESC.put("com.disney.disneyplus", new String[]{"Disney, Pixar, Marvel, Star Wars ve National Geographic.", "Disney, Pixar, Marvel, Star Wars and National Geographic."});
        DESC.put("com.amazon.amazonvideo.livingroom", new String[]{"Prime Video orijinal dizileri ve filmleri.", "Prime Video original series and movies."});
        DESC.put("com.instantbits.cast.receiver", new String[]{"Telefonunuzdan TV'ye video ve medya yayını alın.", "Receive video and media from your phone on the TV."});
        DESC.put("org.localsend.localsend_app", new String[]{"Yerel ağda cihazlar arasında hızlı dosya paylaşımı.", "Fast file sharing between devices on your local network."});
        DESC.put("com.android.vending", new String[]{"Uygulama ve oyunları keşfedin, indirin ve güncelleyin.", "Discover, download and update apps and games."});
        DESC.put("com.droidlogic.FileBrower", new String[]{"Dahili hafıza ve USB bellekteki dosyalarınız.", "Your files on internal storage and USB drives."});
        DESC.put("com.define.retro", new String[]{"Klasik konsol oyunları için retro oyun merkezi.", "A retro hub for classic console games."});
        DESC.put("org.videolan.vlc", new String[]{"Her formatı oynatan açık kaynak medya oynatıcı.", "An open-source media player that plays every format."});
        DESC.put("com.android.tv.settings", new String[]{"Ağ, ekran, ses ve cihaz ayarları.", "Network, display, sound and device settings."});
    }
    static final String ALL = "#all";
    static final long IDLE_MS = 60_000;

    static class App {
        String pkg, label, version;
        ComponentName comp;
        Drawable icon, banner;
    }

    // ------------------------------------------------------------------ durum
    SharedPreferences prefs;
    float density;
    int W, H;
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService bg = Executors.newSingleThreadExecutor();
    final Map<String, App> apps = new LinkedHashMap<>();
    final List<String> drawer = new ArrayList<>();
    final LruCache<String, Bitmap> shotCache = new LruCache<>(6);
    final LruCache<String, Bitmap> blurCache = new LruCache<>(24);
    final Map<String, Integer> colorCache = new HashMap<>();
    Bitmap wallpaper, wallpaperBlur;
    String currentKey;
    int selectSeq;
    boolean ambient, heroVisible, panelVisible, lite;

    // ------------------------------------------------------------------ görünümler
    FrameLayout root, overlay;
    ImageView bgA, bgB;
    boolean aFront = true;
    Bitmap lastBg;
    ObjectAnimator kenBurns;
    View tint, scrimLeft, scrimBottom, scrimTop;
    FadeImage frost;
    Carousel dock;
    TextView dockLabel;
    LinearLayout pills;
    TextView pillAll, pillBg, pillSettings;
    // cam önizleme paneli
    LinearLayout panel;
    ImageView panelImg;
    TextView panelTitle, panelDesc, panelMeta;
    // sinema sahnesi
    LinearLayout hero;
    TextView heroOver, heroTitle, heroDesc;
    TextView heroOpen, heroSearch;
    // saatler
    LinearLayout topClock;
    TextView clockSmall, dateSmall;
    LinearLayout bigClockBox;
    TextView bigClock, bigDate;

    final Runnable idle = this::enterAmbient;

    final BroadcastReceiver timeRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { updateClock(); }
    };
    final BroadcastReceiver pkgRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            loadApps();
            rebuildDock(currentKey);
        }
    };

    // ================================================================== yaşam döngüsü

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("sade", MODE_PRIVATE);
        if (prefs.getInt("ver", 1) < 2) {
            prefs.edit().putString("favs", TextUtils.join(",", DEFAULT_FAVS)).putInt("ver", 2).apply();
        }
        density = getResources().getDisplayMetrics().density;
        // Düşük RAM'li cihazlarda hafif mod: sürekli animasyon yok, kısa geçişler
        lite = ((android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE)).isLowRamDevice();
        W = getResources().getDisplayMetrics().widthPixels;
        H = getResources().getDisplayMetrics().heightPixels;
        getWindow().setBackgroundDrawable(new ColorDrawable(0xFF0E1116));

        buildUi();
        loadWallpaper();
        loadApps();
        rebuildDock(null);

        IntentFilter tf = new IntentFilter();
        tf.addAction(Intent.ACTION_TIME_TICK);
        tf.addAction(Intent.ACTION_TIME_CHANGED);
        tf.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(timeRx, tf);
        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(pkgRx, pf);
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(timeRx); } catch (Exception ignored) { }
        try { unregisterReceiver(pkgRx); } catch (Exception ignored) { }
        ui.removeCallbacks(idle);
        bg.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateClock();
        long stamp = previewsStamp();
        if (stamp != prefs.getLong("pstamp", 0)) {
            prefs.edit().putLong("pstamp", stamp).apply();
            shotCache.evictAll();
            blurCache.evictAll();
            colorCache.clear();
            if (currentKey != null) select(currentKey, true);
        }
        wake();
        if (overlay.getChildCount() == 0) dock.requestFocus();
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(idle);
        super.onPause();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        closeOverlay();
        wake();
        dock.requestFocus();
    }

    @Override
    public void onBackPressed() {
        if (overlay.getChildCount() > 0) { closeOverlay(); return; }
        dock.requestFocus();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (ambient) {
            // ortam ekranından herhangi bir tuşla çık; tuşu tüket
            if (e.getAction() == KeyEvent.ACTION_UP) wake();
            return true;
        }
        ui.removeCallbacks(idle);
        ui.postDelayed(idle, IDLE_MS);
        return super.dispatchKeyEvent(e);
    }

    // ================================================================== veri

    void loadApps() {
        apps.clear();
        PackageManager pm = getPackageManager();
        addFrom(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, true);
        addFrom(pm, Intent.CATEGORY_LAUNCHER, false);
    }

    void addFrom(PackageManager pm, String cat, boolean leanback) {
        List<ResolveInfo> list = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0);
        for (ResolveInfo ri : list) {
            String p = ri.activityInfo.packageName;
            if (p.equals(getPackageName()) || apps.containsKey(p)) continue;
            App a = new App();
            a.pkg = p;
            a.label = String.valueOf(ri.loadLabel(pm));
            a.comp = new ComponentName(p, ri.activityInfo.name);
            try { a.icon = ri.activityInfo.loadIcon(pm); } catch (Exception ignored) { }
            if (leanback) try { a.banner = ri.activityInfo.loadBanner(pm); } catch (Exception ignored) { }
            try {
                PackageInfo pi = pm.getPackageInfo(p, 0);
                a.version = pi.versionName;
            } catch (Exception ignored) { }
            apps.put(p, a);
        }
    }

    List<String> favs() {
        String s = prefs.getString("favs", null);
        if (s == null) return new ArrayList<>(Arrays.asList(DEFAULT_FAVS));
        List<String> out = new ArrayList<>();
        if (s.length() > 0) out.addAll(Arrays.asList(s.split(",")));
        return out;
    }

    void saveFavs(List<String> f) { prefs.edit().putString("favs", TextUtils.join(",", f)).apply(); }

    /** Kullanıcı dok'u kendisi düzenlediğinde otomatik doldurmayı kapat. */
    void saveFavsByUser(List<String> f) {
        prefs.edit().putString("favs", TextUtils.join(",", f)).putBoolean("favsCustom", true).apply();
    }

    File previewDir() { return new File(Environment.getExternalStorageDirectory(), "Sade/previews"); }

    File previewFile(String pkg) { return new File(previewDir(), pkg + ".jpg"); }

    long previewsStamp() {
        File d = previewDir();
        if (!d.exists()) return 0;
        long s = d.lastModified();
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) s += f.lastModified() + f.length();
        return s;
    }

    /** Uygulamanın ADB ile çekilmiş ekran görüntüsü (yoksa null). Arka planda çağrılır. */
    Bitmap shot(String key) {
        if (ALL.equals(key)) return null;
        Bitmap b = shotCache.get(key);
        if (b != null) return b;
        File f = previewFile(key);
        if (!f.exists()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (b == null || Gfx.isMostlyBlack(b)) return null;
        shotCache.put(key, b);
        return b;
    }

    /** Sinema sahnesi: uygulamanın kendi üst menüsü kırpılmış, hafif yumuşatılmış içerik görüntüsü. */
    Bitmap cine(String key) {
        Bitmap c = shotCache.get("cine:" + key);
        if (c != null) return c;
        Bitmap s = shot(key);
        if (s == null) return null;
        int w = s.getWidth(), h = s.getHeight();
        Bitmap region = Bitmap.createBitmap(s, (int) (w * 0.04f), (int) (h * 0.24f), (int) (w * 0.96f), (int) (h * 0.70f));
        c = Gfx.blur(region, 640, 360, 2);
        shotCache.put("cine:" + key, c);
        return c;
    }

    Bitmap blurred(String key) {
        Bitmap b = blurCache.get(key);
        if (b != null) return b;
        Bitmap s = shot(key);
        if (s == null) {
            App a = apps.get(key);
            if (a != null && a.banner != null) s = Gfx.fromDrawable(a.banner, 320, 180);
            else if (a != null) s = Gfx.fromDrawable(a.icon, 192, 192);
        }
        if (s == null) {
            b = Gfx.blur(Gfx.fromDrawable(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFF2B3A55, 0xFF1A1F2B, 0xFF3A2B4A}), 64, 36), 64, 36, 3);
        } else {
            b = Gfx.blur(s, 96, 54, 5);
            if (!colorCache.containsKey(key)) colorCache.put(key, Gfx.dominant(s));
        }
        blurCache.put(key, b);
        return b;
    }

    boolean previewsOn() { return wallpaper == null; }

    boolean cinema(String key) { return previewsOn() && CINEMA.contains(key); }

    // ================================================================== arayüz iskeleti

    void buildUi() {
        root = new FrameLayout(this);
        root.setClipChildren(false);

        bgA = bgImage();
        bgB = bgImage();
        bgB.setAlpha(0f);
        root.addView(bgA, full());
        root.addView(bgB, full());

        tint = new View(this);
        tint.setBackgroundColor(0x66000000);
        root.addView(tint, full());

        scrimLeft = new View(this);
        scrimLeft.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xE6000000, 0x99000000, 0x00000000}));
        scrimLeft.setAlpha(0f);
        root.addView(scrimLeft, new FrameLayout.LayoutParams((int) (W * 0.72f), -1, Gravity.START));

        scrimTop = new View(this);
        scrimTop.setBackground(grad(GradientDrawable.Orientation.TOP_BOTTOM, 0x66000000, 0x00000000));
        root.addView(scrimTop, new FrameLayout.LayoutParams(-1, (int) (H * 0.22f), Gravity.TOP));

        // kullanıcı fotoğrafında altta yumuşak buzlu bant
        frost = new FadeImage(this);
        frost.setAlpha(0f);
        root.addView(frost, new FrameLayout.LayoutParams(-1, dp(230), Gravity.BOTTOM));

        scrimBottom = new View(this);
        scrimBottom.setBackground(grad(GradientDrawable.Orientation.BOTTOM_TOP, 0xB3000000, 0x00000000));
        root.addView(scrimBottom, new FrameLayout.LayoutParams(-1, (int) (H * 0.55f), Gravity.BOTTOM));

        buildPanel();
        buildHero();
        buildClocks();
        buildDock();

        overlay = new FrameLayout(this);
        root.addView(overlay, full());
        setContentView(root);
        wireFocus();
    }

    /** Alttaki düz simge doku + etiket + üstündeki küçük cam düğmeler. */
    void buildDock() {
        dock = new Carousel(this, density);
        dock.flat = true;
        dock.spacing = dp(96);
        dock.extra = dp(16);
        dock.focusScale = 0.34f;
        dock.lift = dp(6);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, dp(120), Gravity.BOTTOM);
        lp.bottomMargin = dp(40);
        root.addView(dock, lp);
        dock.listener = new Carousel.Listener() {
            @Override public void onSelect(int i) { if (i < drawer.size()) select(drawer.get(i), false); }
            @Override public void onClick(int i) { if (i < drawer.size()) open(drawer.get(i)); }
            @Override public void onLongClick(int i) { if (i < drawer.size()) showItemMenu(drawer.get(i)); }
            @Override public void onUp() { pillAll.requestFocus(); }
        };

        dockLabel = text(15, 0xFFFFFFFF, "sans-serif-medium");
        dockLabel.setGravity(Gravity.CENTER);
        shadow(dockLabel);
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        llp.bottomMargin = dp(22);
        root.addView(dockLabel, llp);

        pills = new LinearLayout(this);
        pills.setGravity(Gravity.CENTER);
        pills.setClipChildren(false);
        pillAll = pill(L("Tüm uygulamalar", "All apps"), new Gfx.Icon(Gfx.Icon.GRID, 0xFFFFFFFF));
        pillBg = pill(L("Arka plan", "Background"), null);
        pillSettings = pill(L("Ayarlar", "Settings"), null);
        pills.addView(pillAll);
        pills.addView(pillBg);
        pills.addView(pillSettings);
        pillAll.setOnClickListener(v -> showAllApps());
        pillBg.setOnClickListener(v -> showWallpaperPicker());
        pillSettings.setOnClickListener(v -> settings(Settings.ACTION_SETTINGS));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        plp.bottomMargin = dp(168);
        root.addView(pills, plp);
    }

    /** Ortada cam önizleme paneli: solda uygulamanın ekran görüntüsü, sağda bilgi. */
    void buildPanel() {
        panel = new LinearLayout(this);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(dp(14), dp(14), dp(22), dp(14));
        GradientDrawable g = round(0x40FFFFFF, 30);
        g.setStroke(Math.max(1, dp(1)), 0x40FFFFFF);
        panel.setBackground(g);
        panel.setAlpha(0f);

        panelImg = new ImageView(this);
        panelImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        panelImg.setBackground(round(0xFF1C2028, 20));
        panelImg.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        panelImg.setClipToOutline(true);
        panel.addView(panelImg, new LinearLayout.LayoutParams(dp(384), dp(216)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(22), 0, 0, 0);
        panelMeta = text(11, 0xB3FFFFFF, "sans-serif-medium");
        panelMeta.setLetterSpacing(0.08f);
        panelTitle = text(22, 0xFFFFFFFF, "sans-serif-medium");
        panelTitle.setSingleLine(false);
        panelTitle.setMaxLines(2);
        panelTitle.setPadding(0, dp(8), 0, 0);
        panelDesc = text(14, 0xD9FFFFFF, "sans-serif");
        panelDesc.setSingleLine(false);
        panelDesc.setMaxLines(4);
        panelDesc.setPadding(0, dp(8), 0, 0);
        TextView hint = text(12, 0x8CFFFFFF, "sans-serif");
        hint.setText(L("OK ile aç\nUzun bas: seçenekler", "OK: open\nHold OK: options"));
        hint.setSingleLine(false);
        hint.setMaxLines(2);
        hint.setPadding(0, dp(18), 0, 0);
        col.addView(panelMeta);
        col.addView(panelTitle);
        col.addView(panelDesc);
        col.addView(hint);
        panel.addView(col, new LinearLayout.LayoutParams(dp(196), -2));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(214);
        root.addView(panel, lp);
    }

    /** Sinema uygulamaları için solda başlık, açıklama ve düğmeler. */
    void buildHero() {
        hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setClipChildren(false);
        hero.setAlpha(0f);
        hero.setVisibility(View.GONE);

        heroOver = text(13, 0xCCFFFFFF, "sans-serif-medium");
        heroOver.setLetterSpacing(0.08f);
        shadow(heroOver);
        hero.addView(heroOver);
        heroTitle = text(52, 0xFFFFFFFF, "sans-serif-black");
        heroTitle.setPadding(0, dp(6), 0, 0);
        shadow(heroTitle);
        hero.addView(heroTitle);
        heroDesc = text(16, 0xE6FFFFFF, "sans-serif");
        heroDesc.setSingleLine(false);
        heroDesc.setMaxLines(2);
        heroDesc.setPadding(0, dp(8), 0, 0);
        shadow(heroDesc);
        hero.addView(heroDesc, new LinearLayout.LayoutParams(dp(470), -2));

        LinearLayout btns = new LinearLayout(this);
        btns.setClipChildren(false);
        btns.setPadding(dp(12), dp(18), dp(12), dp(6));
        heroOpen = button(L("Aç", "Open"), new Gfx.Icon(Gfx.Icon.PLAY, 0xFF111111), true);
        heroSearch = button(L("Ara", "Search"), new Gfx.Icon(Gfx.Icon.SEARCH, 0xFFFFFFFF), false);
        btns.addView(heroOpen);
        btns.addView(heroSearch);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.leftMargin = -dp(12);
        hero.addView(btns, bp);
        heroOpen.setOnClickListener(v -> open(currentKey));
        heroSearch.setOnClickListener(v -> searchIn(currentKey));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        lp.leftMargin = dp(64);
        lp.bottomMargin = dp(222);
        root.addView(hero, lp);
    }

    void buildClocks() {
        topClock = new LinearLayout(this);
        topClock.setOrientation(LinearLayout.VERTICAL);
        topClock.setGravity(Gravity.END);
        clockSmall = text(30, 0xFFFFFFFF, "sans-serif-medium");
        shadow(clockSmall);
        dateSmall = text(12, 0xCCFFFFFF, "sans-serif-medium");
        shadow(dateSmall);
        topClock.addView(clockSmall);
        topClock.addView(dateSmall);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        tlp.topMargin = dp(28);
        tlp.rightMargin = dp(56);
        root.addView(topClock, tlp);

        // büyük saat: kullanıcı fotoğrafında ve ortam ekranında sol altta
        bigClockBox = new LinearLayout(this);
        bigClockBox.setOrientation(LinearLayout.VERTICAL);
        bigClockBox.setAlpha(0f);
        bigClock = text(96, 0xFFFFFFFF, "sans-serif-black");
        bigClock.setShadowLayer(dp(14), 0, dp(2), 0x80000000);
        bigDate = text(18, 0xE6FFFFFF, "sans-serif-medium");
        bigDate.setPadding(dp(4), 0, 0, 0);
        shadow(bigDate);
        bigClockBox.addView(bigClock);
        bigClockBox.addView(bigDate);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        blp.leftMargin = dp(60);
        blp.bottomMargin = dp(220);
        root.addView(bigClockBox, blp);
    }

    void wireFocus() {
        int dockId = View.generateViewId();
        dock.setId(dockId);
        for (TextView p : new TextView[]{pillAll, pillBg, pillSettings}) {
            p.setId(View.generateViewId());
            p.setNextFocusDownId(dockId);
            p.setNextFocusUpId(p.getId());
        }
        for (TextView b : new TextView[]{heroOpen, heroSearch}) {
            b.setId(View.generateViewId());
            b.setNextFocusDownId(pillAll.getId());
            b.setNextFocusUpId(b.getId());
        }
    }

    // ================================================================== dok

    void rebuildDock(String keepKey) {
        drawer.clear();
        for (String p : favs()) if (apps.containsKey(p)) drawer.add(p);
        if (!prefs.getBoolean("favsCustom", false) && drawer.size() < 6) {
            // Bu cihazda varsayılan favorilerin çoğu yok: dok'u yüklü TV uygulamalarıyla doldur
            List<App> rest = new ArrayList<>(apps.values());
            final Collator c = Collator.getInstance(Lang.locale());
            Collections.sort(rest, (x, y) -> c.compare(x.label, y.label));
            for (App a : rest) {
                if (drawer.size() >= 8) break;
                if (drawer.contains(a.pkg) || a.pkg.contains("settings") || a.pkg.startsWith("com.android.")) continue;
                drawer.add(a.pkg);
            }
            saveFavs(new ArrayList<>(drawer));
        }
        drawer.add(ALL);
        int keep = keepKey == null ? 0 : Math.max(0, drawer.indexOf(keepKey));
        List<View> views = new ArrayList<>();
        for (String k : drawer) views.add(dockItem(k));
        dock.setItems(views, dp(70), dp(70), keep);
        select(drawer.get(dock.selected()), true);
        dock.requestFocus();
        final List<String> keys = new ArrayList<>(drawer);
        bg.execute(() -> { for (String k : keys) blurred(k); });
    }

    View dockItem(String key) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable glass = round(0x2EFFFFFF, 18);
        glass.setStroke(Math.max(1, dp(1)), 0x33FFFFFF);
        f.setBackground(glass);
        f.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        f.setClipToOutline(true);
        if (ALL.equals(key)) {
            View ic = new View(this);
            ic.setBackground(new Gfx.Icon(Gfx.Icon.GRID, 0xFFFFFFFF));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER);
            f.addView(ic, lp);
        } else {
            App a = apps.get(key);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a != null ? a.icon : null);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            int pad = dp(5);
            iv.setPadding(pad, pad, pad, pad);
        }
        View dim = new View(this);
        dim.setBackgroundColor(0xFF06080C);
        dim.setTag("dim");
        f.addView(dim, full());
        View ring = new View(this);
        GradientDrawable rg = round(0x00000000, 18);
        rg.setStroke(dp(2), 0xFFFFFFFF);
        ring.setBackground(rg);
        ring.setTag("ring");
        f.addView(ring, full());
        f.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        return f;
    }

    // ================================================================== seçim

    void select(final String key, boolean immediate) {
        currentKey = key;
        final int seq = ++selectSeq;
        App a = apps.get(key);
        dockLabel.setText(ALL.equals(key) ? L("Tüm uygulamalar", "All apps") : (a != null ? a.label : ""));

        if (!previewsOn()) {
            // kullanıcı fotoğrafı: önizlemeler kapalı, yalnızca fotoğraf + büyük saat
            showPanel(false);
            showHero(false);
            applyWallpaperLook();
            return;
        }
        final boolean cin = cinema(key);
        if (!cin) showHero(false);
        if (cin || ALL.equals(key)) showPanel(false);
        else panel.animate().alpha(0.0f).setDuration(100).start();

        ui.postDelayed(() -> {
            if (seq != selectSeq) return;
            bg.execute(() -> {
                final Bitmap blur = blurred(key);
                final Bitmap cineBmp = cin ? cine(key) : null;
                final Bitmap shotBmp = (!cin && !ALL.equals(key)) ? shot(key) : null;
                ui.post(() -> {
                    if (seq != selectSeq || !previewsOn()) return;
                    if (cin) {
                        setBg(cineBmp != null ? cineBmp : blur, cineBmp != null);
                        tint.animate().alpha(cineBmp != null ? 0.35f : 0.8f).setDuration(400).start();
                        scrimLeft.animate().alpha(1f).setDuration(400).start();
                        fillHero(key);
                        showHero(true);
                    } else {
                        setBg(blur, false);
                        tint.animate().alpha(1f).setDuration(400).start();
                        scrimLeft.animate().alpha(0f).setDuration(400).start();
                        if (!ALL.equals(key)) fillPanel(key, shotBmp);
                    }
                    frost.animate().alpha(0f).setDuration(300).start();
                    scrimBottom.animate().alpha(1f).setDuration(300).start();
                    bigClockBox.animate().alpha(0f).setDuration(200).start();
                    topClock.animate().alpha(1f).setDuration(300).start();
                });
            });
        }, immediate ? 0 : 150);
    }

    void applyWallpaperLook() {
        setBg(wallpaper, false);
        frost.set(wallpaperBlur);
        frost.animate().alpha(1f).setDuration(400).start();
        tint.animate().alpha(0f).setDuration(400).start();
        scrimLeft.animate().alpha(0f).setDuration(300).start();
        scrimBottom.animate().alpha(0.45f).setDuration(300).start();
        topClock.animate().alpha(0f).setDuration(300).start();
        bigClockBox.animate().alpha(1f).setDuration(400).start();
    }

    void setBg(Bitmap b, boolean kenBurnsOn) {
        if (b == null || b == lastBg) return;
        lastBg = b;
        final ImageView front = aFront ? bgA : bgB;
        final ImageView back = aFront ? bgB : bgA;
        if (kenBurns != null) kenBurns.cancel();
        back.setImageBitmap(b);
        back.setScaleX(1f);
        back.setScaleY(1f);
        back.setAlpha(0f);
        int dur = lite ? 220 : 450;
        back.animate().alpha(1f).setDuration(dur).start();
        front.animate().alpha(0f).setDuration(dur).withEndAction(() -> front.setImageDrawable(null)).start();
        aFront = !aFront;
        if (kenBurnsOn && !lite) {
            kenBurns = ObjectAnimator.ofPropertyValuesHolder(back,
                    PropertyValuesHolder.ofFloat("scaleX", 1f, 1.08f),
                    PropertyValuesHolder.ofFloat("scaleY", 1f, 1.08f));
            kenBurns.setDuration(22000);
            kenBurns.setInterpolator(new LinearInterpolator());
            kenBurns.setRepeatMode(ObjectAnimator.REVERSE);
            kenBurns.setRepeatCount(ObjectAnimator.INFINITE);
            kenBurns.start();
        }
    }

    void fillPanel(String key, Bitmap shotBmp) {
        App a = apps.get(key);
        if (a == null) return;
        panelMeta.setText((favs().contains(key) ? L("FAVORİ", "FAVORITE") : L("UYGULAMA", "APP"))
                + (a.version != null ? "  ·  " + a.version : ""));
        panelTitle.setText(a.label);
        panelDesc.setText(desc(a));
        if (shotBmp != null) panelImg.setImageBitmap(shotBmp);
        else if (a.banner != null) panelImg.setImageDrawable(a.banner);
        else panelImg.setImageDrawable(a.icon);
        showPanel(true);
    }

    void showPanel(boolean show) {
        panelVisible = show;
        panel.animate().cancel();
        if (show) {
            panel.setTranslationY(dp(12));
            panel.animate().alpha(1f).translationY(0).setDuration(240).start();
        } else {
            panel.animate().alpha(0f).setDuration(150).start();
        }
    }

    void fillHero(String key) {
        App a = apps.get(key);
        if (a == null) return;
        heroOver.setText(a.label.toUpperCase(Lang.locale()) + L("  ·  SİNEMA", "  ·  CINEMA"));
        heroTitle.setText(a.label);
        heroDesc.setText(desc(a));
    }

    void showHero(boolean show) {
        if (show == heroVisible) return;
        heroVisible = show;
        hero.animate().cancel();
        if (show) {
            hero.setVisibility(View.VISIBLE);
            hero.setTranslationX(-dp(24));
            hero.animate().alpha(1f).translationX(0).setDuration(320).start();
            for (TextView p : new TextView[]{pillAll, pillBg, pillSettings}) p.setNextFocusUpId(heroOpen.getId());
        } else {
            hero.animate().alpha(0f).translationX(-dp(16)).setDuration(180)
                    .withEndAction(() -> { if (!heroVisible) hero.setVisibility(View.GONE); }).start();
            for (TextView p : new TextView[]{pillAll, pillBg, pillSettings}) p.setNextFocusUpId(p.getId());
            if (hero.hasFocus()) pillAll.requestFocus();
        }
    }

    String desc(App a) {
        String[] d = DESC.get(a.pkg);
        return d != null ? L(d[0], d[1]) : L("Uygulamayı açmak için OK tuşuna basın.", "Press OK to open the app.");
    }

    // ================================================================== ortam (boşta) ekranı

    void enterAmbient() {
        if (ambient || overlay.getChildCount() > 0 || !hasWindowFocus()) return;
        ambient = true;
        for (View v : new View[]{dock, dockLabel, pills, panel, hero, topClock, scrimLeft}) {
            v.animate().alpha(0f).setDuration(900).start();
        }
        tint.animate().alpha(previewsOn() ? 0.25f : 0f).setDuration(900).start();
        frost.animate().alpha(0f).setDuration(900).start();
        bigClockBox.animate().alpha(1f).translationY(dp(150)).setDuration(900).start();
    }

    void wake() {
        ui.removeCallbacks(idle);
        ui.postDelayed(idle, IDLE_MS);
        if (!ambient) return;
        ambient = false;
        for (View v : new View[]{dock, dockLabel, pills}) v.animate().alpha(1f).setDuration(300).start();
        bigClockBox.animate().translationY(0).setDuration(300).start();
        if (currentKey != null) {
            // görünüm durumunu seçime göre geri yükle
            boolean wasPanel = panelVisible, wasHero = heroVisible;
            heroVisible = false;
            if (wasHero) hero.setAlpha(0f);
            if (wasPanel) panel.setAlpha(0f);
            select(currentKey, true);
        }
        dock.requestFocus();
    }

    // ================================================================== eylemler

    void open(String key) {
        if (ALL.equals(key)) { showAllApps(); return; }
        App a = apps.get(key);
        if (a == null) return;
        PackageManager pm = getPackageManager();
        Intent i = null;
        try { i = pm.getLeanbackLaunchIntentForPackage(a.pkg); } catch (Exception ignored) { }
        if (i == null) i = pm.getLaunchIntentForPackage(a.pkg);
        if (i == null) i = new Intent(Intent.ACTION_MAIN).setComponent(a.comp);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); } catch (Exception e) { toast(a.label + L(" açılamadı", " could not be opened")); }
    }

    void searchIn(String key) {
        try {
            startActivity(new Intent(Intent.ACTION_SEARCH).setPackage(key)
                    .putExtra(android.app.SearchManager.QUERY, "")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            toast(L("Bu uygulama doğrudan aramayı desteklemiyor, uygulama açılıyor", "This app doesn't support direct search, opening the app"));
            open(key);
        }
    }

    void appDetails(String key) {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + key))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) { toast(L("Uygulama bilgisi açılamadı", "Could not open app info")); }
    }

    void settings(String action) {
        try { startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { toast(L("Ayarlar açılamadı", "Could not open Settings")); }
    }

    // ================================================================== katman pencereler

    FrameLayout openOverlay(String title, String subtitle) {
        closeOverlay();
        setMainFocusable(false);
        FrameLayout o = new FrameLayout(this);
        o.setClickable(true);
        ImageView back = new ImageView(this);
        back.setScaleType(ImageView.ScaleType.CENTER_CROP);
        back.setImageBitmap(wallpaper != null ? wallpaperBlur : (currentKey != null ? blurred(currentKey) : null));
        o.addView(back, full());
        View shade = new View(this);
        shade.setBackgroundColor(0xB30B0E14);
        o.addView(shade, full());
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(64), dp(36), dp(64), 0);
        TextView t = text(30, 0xFFFFFFFF, "sans-serif-medium");
        t.setText(title);
        head.addView(t);
        if (subtitle != null) {
            TextView s = text(14, 0xA6FFFFFF, "sans-serif");
            s.setText(subtitle);
            s.setPadding(0, dp(6), 0, 0);
            head.addView(s);
        }
        o.addView(head, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        overlay.addView(o, full());
        o.setAlpha(0f);
        o.animate().alpha(1f).setDuration(200).start();
        return o;
    }

    void closeOverlay() {
        if (overlay.getChildCount() == 0) return;
        overlay.removeAllViews();
        setMainFocusable(true);
        dock.requestFocus();
    }

    /**
     * Katman pencere (Tüm uygulamalar, arka plan seçici, menü) açıkken arkadaki dok, düğmeler ve
     * sinema düğmeleri odak alamasın. Aksi halde kumanda odağı görünmeyen arka ekrana kaçıyor ve
     * seçici "kayboluyor".
     */
    void setMainFocusable(boolean on) {
        dock.setFocusable(on);
        for (View v : new View[]{pillAll, pillBg, pillSettings, heroOpen, heroSearch}) v.setFocusable(on);
    }

    ScrollView grid(FrameLayout o, List<View> tiles, int cols, int tileH, int gap) {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipChildren(false);
        sv.setClipToPadding(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(64), dp(16), dp(64), dp(48));
        col.setClipChildren(false);
        col.setClipToPadding(false);
        sv.addView(col);
        int tileW = (W - dp(128) - gap * (cols - 1)) / cols;
        LinearLayout row = null;
        for (int i = 0; i < tiles.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                rp.bottomMargin = gap;
                col.addView(row, rp);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tileW, tileH);
            if (i % cols != cols - 1) lp.rightMargin = gap;
            row.addView(tiles.get(i), lp);
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -1);
        lp.topMargin = dp(110);
        o.addView(sv, lp);
        return sv;
    }

    void showAllApps() {
        FrameLayout o = openOverlay(L("Tüm uygulamalar", "All apps"), L("OK: aç   ·   Uzun bas: doka ekle / çıkar", "OK: open   ·   Hold OK: add to / remove from dock"));
        List<App> all = new ArrayList<>(apps.values());
        final Collator c = Collator.getInstance(Lang.locale());
        Collections.sort(all, (x, y) -> c.compare(x.label, y.label));
        final List<View> tiles = new ArrayList<>();
        final List<String> f = favs();
        for (final App a : all) {
            LinearLayout t = glassTile();
            t.setGravity(Gravity.CENTER);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon);
            t.addView(iv, new LinearLayout.LayoutParams(dp(48), dp(48)));
            TextView l = text(13, 0xFFFFFFFF, "sans-serif-medium");
            l.setText(a.label);
            l.setGravity(Gravity.CENTER);
            l.setPadding(dp(6), dp(10), dp(6), 0);
            t.addView(l, new LinearLayout.LayoutParams(-1, -2));
            if (f.contains(a.pkg)) {
                TextView star = text(10, 0xFF111111, "sans-serif-medium");
                star.setText(L("DOKTA", "IN DOCK"));
                star.setBackground(round(0xE6FFFFFF, 8));
                star.setPadding(dp(6), dp(1), dp(6), dp(1));
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
                sp.topMargin = dp(6);
                t.addView(star, sp);
            }
            t.setOnClickListener(v -> { closeOverlay(); open(a.pkg); });
            t.setOnLongClickListener(v -> {
                List<String> fs = favs();
                if (fs.contains(a.pkg)) { fs.remove(a.pkg); toast(a.label + L(" doktan çıkarıldı", " removed from the dock")); }
                else { fs.add(a.pkg); toast(a.label + L(" doka eklendi", " added to the dock")); }
                saveFavsByUser(fs);
                rebuildDock(currentKey);
                showAllApps();
                return true;
            });
            tiles.add(t);
        }
        grid(o, tiles, 6, dp(112), dp(16));
        if (!tiles.isEmpty()) tiles.get(0).post(() -> tiles.get(0).requestFocus());
    }

    void showItemMenu(final String key) {
        if (ALL.equals(key)) return;
        final App a = apps.get(key);
        if (a == null) return;
        FrameLayout o = openOverlay(a.label, L("Dok seçenekleri", "Dock options"));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = round(0xB3161A22, 22);
        g.setStroke(Math.max(1, dp(1)), 0x2EFFFFFF);
        list.setBackground(g);
        list.setPadding(dp(10), dp(10), dp(10), dp(10));
        String[] labels = {L("Aç", "Open"), L("Sola taşı", "Move left"), L("Sağa taşı", "Move right"), L("Doktan çıkar", "Remove from dock"), L("Uygulama bilgisi", "App info"), L("Vazgeç", "Cancel")};
        View first = null;
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView b = text(16, 0xFFFFFFFF, "sans-serif-medium");
            b.setText(labels[i]);
            b.setPadding(dp(22), dp(12), dp(22), dp(12));
            b.setFocusable(true);
            b.setClickable(true);
            b.setBackground(round(0x00000000, 14));
            b.setOnFocusChangeListener((v, has) -> {
                v.setBackground(round(has ? 0xF2FFFFFF : 0x00000000, 14));
                ((TextView) v).setTextColor(has ? 0xFF111111 : 0xFFFFFFFF);
            });
            b.setOnClickListener(v -> {
                List<String> f = favs();
                int p = f.indexOf(key);
                switch (idx) {
                    case 0: closeOverlay(); open(key); return;
                    case 1: if (p > 0) { Collections.swap(f, p, p - 1); saveFavsByUser(f); } break;
                    case 2: if (p >= 0 && p < f.size() - 1) { Collections.swap(f, p, p + 1); saveFavsByUser(f); } break;
                    case 3: f.remove(key); saveFavsByUser(f); toast(a.label + L(" doktan çıkarıldı", " removed from the dock")); break;
                    case 4: closeOverlay(); appDetails(key); return;
                    default: break;
                }
                closeOverlay();
                rebuildDock(idx == 3 ? null : key);
            });
            list.addView(b, new LinearLayout.LayoutParams(dp(300), -2));
            if (first == null) first = b;
        }
        o.addView(list, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        final View f0 = first;
        f0.post(f0::requestFocus);
    }

    // ------------------------------------------------------------------ arka plan seçici

    void showWallpaperPicker() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, 7);
            return;
        }
        final FrameLayout o = openOverlay(L("Arka plan", "Background"),
                L("Kendi fotoğrafınızı seçince uygulama önizlemeleri kapanır. Fotoğrafları LocalSend ile gönderin ya da USB belleğin ana dizinine koyun.", "Choosing your own photo turns off app previews. Send photos with LocalSend or put them in the top folder of a USB drive."));
        final List<View> tiles = new ArrayList<>();
        LinearLayout def = glassTile();
        def.setGravity(Gravity.CENTER);
        TextView dt = text(15, 0xFFFFFFFF, "sans-serif-medium");
        dt.setText(L("Varsayılan", "Default"));
        dt.setGravity(Gravity.CENTER);
        TextView ds = text(12, 0xB3FFFFFF, "sans-serif");
        ds.setText(L("Uygulama önizlemeleri", "App previews"));
        ds.setGravity(Gravity.CENTER);
        def.addView(dt);
        def.addView(ds);
        def.setOnClickListener(v -> { resetUserWallpaper(); closeOverlay(); });
        tiles.add(def);

        bg.execute(() -> {
            final List<Uri> uris = queryImages();
            ui.post(() -> {
                for (final Uri u : uris) {
                    final FrameLayout t = new FrameLayout(this);
                    t.setBackground(round(0x33FFFFFF, 16));
                    t.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
                    t.setClipToOutline(true);
                    t.setFocusable(true);
                    t.setClickable(true);
                    final ImageView iv = new ImageView(this);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    t.addView(iv, full());
                    final View ring = new View(this);
                    GradientDrawable rg = round(0x00000000, 16);
                    rg.setStroke(dp(3), 0xF2FFFFFF);
                    ring.setBackground(rg);
                    ring.setAlpha(0f);
                    t.addView(ring, full());
                    t.setOnFocusChangeListener((v, has) -> {
                        ring.setAlpha(has ? 1f : 0f);
                        float s = has ? 1.06f : 1f;
                        v.animate().scaleX(s).scaleY(s).setDuration(140).start();
                    });
                    t.setOnClickListener(v -> applyUserWallpaper(u));
                    tiles.add(t);
                    bg.execute(() -> {
                        Bitmap th = thumb(u);
                        if (th != null) ui.post(() -> iv.setImageBitmap(th));
                    });
                }
                if (uris.isEmpty()) {
                    TextView none = text(15, 0xCCFFFFFF, "sans-serif");
                    none.setText(L("Fotoğraf klasörlerinde resim bulunamadı.", "No pictures found in the photo folders."));
                    o.addView(none, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
                }
                grid(o, tiles, 5, dp(118), dp(18));
                tiles.get(0).post(() -> tiles.get(0).requestFocus());
            });
        });
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code == 7 && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) showWallpaperPicker();
        else if (code == 7) toast(L("Fotoğraflara erişim izni gerekli", "Permission to access photos is required"));
    }

    static final String[] PHOTO_EXT = {".jpg", ".jpeg", ".png", ".webp", ".heic", ".heif"};

    /**
     * Fotoğrafları iki yoldan toplar:
     *  1) Android'in medya kütüphanesi (MediaStore)
     *  2) Fotoğraf klasörlerinin doğrudan taranması: bazı uygulamalar (dosya yöneticileri,
     *     "Send files to TV") indirdikleri resmi kütüphaneye eklemiyor, bu yüzden 1. yol onları görmez.
     */
    List<Uri> queryImages() {
        final List<File> files = new ArrayList<>();
        final Set<String> seen = new HashSet<>();
        final List<Uri> out = new ArrayList<>();

        // 1) MediaStore (artık var olmayan kayıtları atla)
        List<String> vols = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 29) vols.addAll(MediaStore.getExternalVolumeNames(this));
        else vols.add("external");
        for (String vol : vols) {
            Uri base = MediaStore.Images.Media.getContentUri(vol);
            try (Cursor c = getContentResolver().query(base,
                    new String[]{MediaStore.Images.Media._ID, MediaStore.Images.Media.DATA},
                    MediaStore.Images.Media.WIDTH + " >= 960", null,
                    MediaStore.Images.Media.DATE_MODIFIED + " DESC")) {
                if (c == null) continue;
                while (c.moveToNext() && out.size() < 120) {
                    String path = c.getString(1);
                    if (path == null || !isPhotoFolder(path) || !new File(path).exists()) continue;
                    if (seen.add(path)) out.add(ContentUris.withAppendedId(base, c.getLong(0)));
                }
            } catch (Exception ignored) { }
        }

        // 2) Klasörleri doğrudan tara: dahili depolama + takılı USB bellekler
        List<File> roots = new ArrayList<>();
        roots.add(Environment.getExternalStorageDirectory());
        File[] storages = new File("/storage").listFiles();
        if (storages != null) for (File s : storages) {
            String n = s.getName();
            if (!n.equals("emulated") && !n.equals("self") && s.canRead()) roots.add(s);
        }
        for (File root : roots) {
            collectImages(root, files, 0, false);
        }
        Collections.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File f : files) {
            if (out.size() >= 160) break;
            if (!seen.add(f.getAbsolutePath())) continue;
            if (!bigEnough(f)) continue;
            out.add(Uri.fromFile(f));
        }
        return out;
    }

    /** Kök dizinde sadece fotoğraf klasörlerine iner; o klasörlerin içinde 3 seviyeye kadar tarar. */
    void collectImages(File dir, List<File> out, int depth, boolean inPhotoFolder) {
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            if (out.size() > 400) return;
            String name = f.getName();
            if (name.startsWith(".")) continue;
            if (f.isDirectory()) {
                if (inPhotoFolder) {
                    if (depth < 3) collectImages(f, out, depth + 1, true);
                } else if (depth == 0 && isPhotoFolder("/storage/x/" + name + "/a.jpg") && !name.equalsIgnoreCase("Android")) {
                    collectImages(f, out, depth + 1, true);
                }
            } else if (inPhotoFolder || depth == 0) {
                String low = name.toLowerCase(Locale.ROOT);
                for (String ext : PHOTO_EXT) if (low.endsWith(ext)) { out.add(f); break; }
            }
        }
    }

    /** Fotoğraf boyutunda mı (genişlik ≥ 960)? Küçük ikon/kapak görsellerini eler. */
    static boolean bigEnough(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        return o.outWidth >= 960 || o.outWidth <= 0 && f.length() > 150_000; // HEIC gibi okunamayan başlıklarda boyuta bak
    }

    /** Sadece fotoğraf klasörleri ve depolamanın / USB belleğin ana dizini. */
    static boolean isPhotoFolder(String path) {
        String[] parts = path.split("/");
        if (parts.length < 4) return false;
        int start = "emulated".equals(parts[2]) ? 4 : 3;
        if (parts.length - start == 1) return true;
        if (parts.length <= start) return false;
        String top = parts[start].toLowerCase(Locale.ROOT);
        if (top.equals("sade")) return false;
        return top.equals("dcim") || top.equals("pictures") || top.equals("download") || top.equals("downloads")
                || top.equals("localsend") || top.startsWith("wallpaper") || top.startsWith("foto")
                || top.startsWith("photo") || top.equals("resimler") || top.equals("arka plan");
    }

    Bitmap thumb(Uri u) {
        try {
            if (Build.VERSION.SDK_INT >= 29 && "content".equals(u.getScheme()))
                return getContentResolver().loadThumbnail(u, new Size(384, 216), null);
            return decodeSampled(u, 384);
        } catch (Exception e) { return null; }
    }

    Bitmap decodeSampled(Uri u, int targetW) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
        int s = 1;
        while (o.outWidth / (s * 2) >= targetW) s *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = s;
        try (InputStream in = getContentResolver().openInputStream(u)) { return BitmapFactory.decodeStream(in, null, o2); }
    }

    void applyUserWallpaper(final Uri u) {
        toast(L("Arka plan ayarlanıyor…", "Setting the background…"));
        bg.execute(() -> {
            try {
                Bitmap src = decodeSampled(u, W);
                Bitmap fit = Gfx.centerCrop(src, W, H);
                File f = new File(getFilesDir(), "wallpaper.jpg");
                try (FileOutputStream out = new FileOutputStream(f)) { fit.compress(Bitmap.CompressFormat.JPEG, 92, out); }
                final Bitmap blur = Gfx.blur(fit, 192, 108, 7);
                ui.post(() -> {
                    wallpaper = fit;
                    wallpaperBlur = blur;
                    lastBg = null;
                    if (kenBurns != null) kenBurns.cancel();
                    closeOverlay();
                    select(currentKey, true);
                });
            } catch (Exception e) {
                ui.post(() -> toast(L("Fotoğraf açılamadı", "Could not open the photo")));
            }
        });
    }

    void loadWallpaper() {
        File f = new File(getFilesDir(), "wallpaper.jpg");
        if (!f.exists()) return;
        Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
        if (b == null) return;
        wallpaper = b;
        wallpaperBlur = Gfx.blur(b, 192, 108, 7);
    }

    void resetUserWallpaper() {
        new File(getFilesDir(), "wallpaper.jpg").delete();
        wallpaper = null;
        wallpaperBlur = null;
        lastBg = null;
        select(currentKey, true);
    }

    // ================================================================== saat

    void updateClock() {
        if (clockSmall == null) return;
        Date now = new Date();
        String hm = new SimpleDateFormat("HH:mm", Lang.locale()).format(now);
        clockSmall.setText(hm);
        bigClock.setText(hm);
        dateSmall.setText(new SimpleDateFormat("EEE d MMM", Lang.locale()).format(now));
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String greet = h >= 5 && h < 12 ? L("Günaydın", "Good morning") : h >= 12 && h < 18 ? L("İyi günler", "Good afternoon")
                : h >= 18 && h < 22 ? L("İyi akşamlar", "Good evening") : L("İyi geceler", "Good night");
        bigDate.setText(new SimpleDateFormat(L("d MMMM EEEE", "EEEE, d MMMM"), Lang.locale()).format(now) + "   ·   " + greet);
    }

    // ================================================================== yardımcılar

    ImageView bgImage() {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        return iv;
    }

    LinearLayout glassTile() {
        final LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(8), dp(10), dp(8), dp(8));
        final GradientDrawable n = round(0x1FFFFFFF, 18);
        n.setStroke(Math.max(1, dp(1)), 0x24FFFFFF);
        final GradientDrawable f = round(0x40FFFFFF, 18);
        f.setStroke(dp(3), 0xF2FFFFFF);
        t.setBackground(n);
        t.setFocusable(true);
        t.setClickable(true);
        t.setOnFocusChangeListener((v, has) -> {
            v.setBackground(has ? f : n);
            float s = has ? 1.07f : 1f;
            v.animate().scaleX(s).scaleY(s).setDuration(140).start();
        });
        return t;
    }

    TextView pill(String s, final Gfx.Icon icon) {
        final TextView t = text(13, 0xFFFFFFFF, "sans-serif-medium");
        t.setText(s);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(16), dp(7), dp(16), dp(7));
        if (icon != null) {
            icon.setBounds(0, 0, dp(12), dp(12));
            t.setCompoundDrawables(icon, null, null, null);
            t.setCompoundDrawablePadding(dp(8));
        }
        final GradientDrawable n = round(0x33FFFFFF, 18);
        n.setStroke(Math.max(1, dp(1)), 0x40FFFFFF);
        t.setBackground(n);
        t.setFocusable(true);
        t.setClickable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(6);
        lp.rightMargin = dp(6);
        t.setLayoutParams(lp);
        t.setOnFocusChangeListener((v, has) -> {
            t.setBackground(has ? round(0xF2FFFFFF, 18) : n);
            t.setTextColor(has ? 0xFF111111 : 0xFFFFFFFF);
            if (icon != null) icon.p.setColor(has ? 0xFF111111 : 0xFFFFFFFF);
            float sc = has ? 1.08f : 1f;
            t.animate().scaleX(sc).scaleY(sc).setDuration(130).start();
        });
        return t;
    }

    TextView button(String s, final Gfx.Icon icon, final boolean primary) {
        final TextView t = text(16, primary ? 0xFF111111 : 0xFFFFFFFF, "sans-serif-medium");
        t.setText(s);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(20), dp(11), dp(24), dp(11));
        icon.setBounds(0, 0, dp(16), dp(16));
        t.setCompoundDrawables(icon, null, null, null);
        t.setCompoundDrawablePadding(dp(10));
        final GradientDrawable n = primary ? round(0xE6FFFFFF, 24) : round(0x33FFFFFF, 24);
        if (!primary) n.setStroke(Math.max(1, dp(1)), 0x40FFFFFF);
        t.setBackground(n);
        t.setFocusable(true);
        t.setClickable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = dp(12);
        t.setLayoutParams(lp);
        t.setOnFocusChangeListener((v, has) -> {
            if (!primary) {
                t.setBackground(has ? round(0xF2FFFFFF, 24) : n);
                t.setTextColor(has ? 0xFF111111 : 0xFFFFFFFF);
                icon.p.setColor(has ? 0xFF111111 : 0xFFFFFFFF);
            } else {
                t.setBackground(round(has ? 0xFFFFFFFF : 0xE6FFFFFF, 24));
            }
            float sc = has ? 1.08f : 1f;
            t.animate().scaleX(sc).scaleY(sc).setDuration(130).start();
        });
        return t;
    }

    TextView text(int sp, int color, String family) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(family, Typeface.NORMAL));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        return t;
    }

    void shadow(TextView t) { t.setShadowLayer(dp(6), 0, dp(1), 0x80000000); }

    GradientDrawable round(int color, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    GradientDrawable grad(GradientDrawable.Orientation o, int a, int b) {
        return new GradientDrawable(o, new int[]{a, b});
    }

    FrameLayout.LayoutParams full() { return new FrameLayout.LayoutParams(-1, -1); }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    int dp(float v) { return Math.round(v * density); }
}

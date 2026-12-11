package kg.yaoverlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.GeolocationPermissions;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Собственное окно поверх всех приложений (плавающие окна на магнитоле не поддерживаются):
 * сверху — Яндекс Карты (веб), снизу — мини-плеер текущей музыки (Яндекс Музыка и др.).
 * Окно можно двигать за заголовок и менять размер за уголок «⤡».
 * Кнопка «Я» сбоку — показать/скрыть окно, долгое нажатие — настройки.
 */
public class OverlayService extends Service {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private int type;

    private LinearLayout panel;
    private WindowManager.LayoutParams plp;
    private boolean shown;
    private WebView web;

    private TextView bubble;

    // мини-плеер
    private ImageView art;
    private TextView mTitle, mArtist, btnPlay;
    private MediaSessionManager msm;
    private MediaController mc;
    private ComponentName listener;
    private boolean musicAccess;
    private final MediaController.Callback mcb = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) { renderMusic(); }
        @Override public void onMetadataChanged(MediaMetadata m) { renderMusic(); }
        @Override public void onSessionDestroyed() { mc = null; renderMusic(); }
    };
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = this::pick;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startAsForeground();
        if (!canOverlay()) { stopSelf(); return START_NOT_STICKY; }
        if (wm == null) init();

        String cmd = intent == null ? null : intent.getStringExtra("cmd");
        if (intent != null && intent.getBooleanExtra("boot", false)) {
            int delay = Prefs.get(this).getInt("delay", 15);
            ui.postDelayed(this::show, delay * 1000L);
        } else if ("toggle".equals(cmd)) {
            if (shown) hide(); else show();
        } else if ("reset".equals(cmd)) {
            hide();
            applyGeometry();
            show();
        } else {
            show();
        }
        return START_STICKY;
    }

    private boolean canOverlay() {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
    }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private void init() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        buildPanel();
        buildBubble();
        initMusic();
    }

    // ---------- окно ----------

    private void buildPanel() {
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF01C2230);
        bg.setCornerRadius(dp(18));
        panel.setBackground(bg);
        panel.setClipToOutline(true);
        panel.setPadding(dp(6), 0, dp(6), dp(6));

        // заголовок: за него окно перетаскивается
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("  ✥  Яндекс Карты", 16, 0xFFFFFFFF);
        head.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
        TextView navi = chip("Навигатор");
        navi.setOnClickListener(v -> Launcher.open(this, Prefs.NAVI_PKG));
        head.addView(navi);
        TextView home = chip("⟲");
        home.setOnClickListener(v -> web.loadUrl(Prefs.get(this).getString("url", Prefs.DEFAULT_URL)));
        head.addView(home);
        TextView min = chip("—");
        min.setOnClickListener(v -> hide());
        head.addView(min);
        panel.addView(head);
        title.setOnTouchListener(new Mover());

        // карта
        web = new WebView(this);
        setupWeb();
        panel.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));

        // мини-плеер
        LinearLayout mus = new LinearLayout(this);
        mus.setGravity(Gravity.CENTER_VERTICAL);
        mus.setPadding(dp(6), dp(6), 0, 0);
        art = new ImageView(this);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable artBg = new GradientDrawable();
        artBg.setColor(0xFF1E88E5);
        artBg.setCornerRadius(dp(10));
        art.setBackground(artBg);
        art.setClipToOutline(true);
        mus.addView(art, new LinearLayout.LayoutParams(dp(56), dp(56)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, dp(6), 0);
        mTitle = label("Яндекс Музыка", 16, 0xFFFFFFFF);
        mArtist = label("", 13, 0xB3FFFFFF);
        mTitle.setSingleLine(true);
        mArtist.setSingleLine(true);
        texts.addView(mTitle);
        texts.addView(mArtist);
        texts.setOnClickListener(v -> Launcher.open(this, Prefs.MUSIC_PKG));
        mus.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

        TextView prev = control("⏮");
        btnPlay = control("▶");
        TextView next = control("⏭");
        prev.setOnClickListener(v -> { if (mc != null) mc.getTransportControls().skipToPrevious(); });
        next.setOnClickListener(v -> { if (mc != null) mc.getTransportControls().skipToNext(); });
        btnPlay.setOnClickListener(v -> {
            if (mc == null) { Launcher.open(this, Prefs.MUSIC_PKG); return; }
            PlaybackState s = mc.getPlaybackState();
            if (s != null && s.getState() == PlaybackState.STATE_PLAYING) mc.getTransportControls().pause();
            else mc.getTransportControls().play();
        });
        mus.addView(prev);
        mus.addView(btnPlay);
        mus.addView(next);

        TextView resize = label("⤡", 22, 0x99FFFFFF);
        resize.setGravity(Gravity.CENTER);
        resize.setOnTouchListener(new Resizer());
        mus.addView(resize, new LinearLayout.LayoutParams(dp(40), dp(56)));
        panel.addView(mus);

        // Клавиатура: окно берёт фокус, когда тапнули в карту (для поиска),
        // и отдаёт его, когда тапнули мимо окна.
        web.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) setFocusable(true);
            return false;
        });
        panel.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_OUTSIDE) setFocusable(false);
            return false;
        });

        plp = new WindowManager.LayoutParams(1, 1, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        plp.gravity = Gravity.TOP | Gravity.START;
        applyGeometry();
    }

    /** Положение/размер из настроек; по умолчанию — левая колонка, где китайские виджеты. */
    private void applyGeometry() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int W = dm.widthPixels, H = dm.heightPixels;
        SharedPreferences p = Prefs.get(this);
        plp.x = p.getInt("win_x", (int) (W * 0.02f));
        plp.y = p.getInt("win_y", (int) (H * 0.07f));
        plp.width = p.getInt("win_w", (int) (W * 0.37f));
        plp.height = p.getInt("win_h", (int) (H * 0.86f));
    }

    private void saveGeometry() {
        Prefs.get(this).edit().putInt("win_x", plp.x).putInt("win_y", plp.y)
                .putInt("win_w", plp.width).putInt("win_h", plp.height).apply();
    }

    private void setFocusable(boolean f) {
        int old = plp.flags;
        if (f) plp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        else plp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        if (old != plp.flags && shown) wm.updateViewLayout(panel, plp);
    }

    private void setupWeb() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setGeolocationEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString("Mozilla/5.0 (Linux; Android 12; Pixel 6) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("http://") || u.startsWith("https://")) return false;
                // ссылки вида yandexnavi://, intent:// — открыть в приложении
                try {
                    Intent i = u.startsWith("intent:")
                            ? Intent.parseUri(u, Intent.URI_INTENT_SCHEME)
                            : new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Exception ignored) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                cb.invoke(origin, true, true);
            }
        });
        web.loadUrl(Prefs.get(this).getString("url", Prefs.DEFAULT_URL));
    }

    private void show() {
        if (wm == null || shown) return;
        wm.addView(panel, plp);
        shown = true;
        web.onResume();
        if (!musicAccess) initMusic();
    }

    private void hide() {
        if (!shown) return;
        setFocusable(false);
        wm.removeView(panel);
        shown = false;
    }

    // ---------- кнопка «Я» ----------

    private void buildBubble() {
        bubble = label("Я", 22, 0xFFFFFFFF);
        bubble.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xCCFC3F1D);
        bubble.setBackground(bg);

        int size = dp(56);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(size, size, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        lp.x = Prefs.get(this).getInt("bubble_x", (int) (dm.widthPixels * 0.40f));
        lp.y = Prefs.get(this).getInt("bubble_y", (int) (dm.heightPixels * 0.07f));

        bubble.setOnTouchListener(new View.OnTouchListener() {
            int sx, sy; float tx, ty; boolean moved;
            final Runnable longPress = () -> {
                if (!moved) startActivity(new Intent(OverlayService.this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                moved = true;
            };
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = lp.x; sy = lp.y; tx = e.getRawX(); ty = e.getRawY(); moved = false;
                        ui.postDelayed(longPress, 700);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dx = e.getRawX() - tx, dy = e.getRawY() - ty;
                        if (Math.abs(dx) > 15 || Math.abs(dy) > 15) { moved = true; ui.removeCallbacks(longPress); }
                        if (moved) { lp.x = sx + (int) dx; lp.y = sy + (int) dy; wm.updateViewLayout(bubble, lp); }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                        ui.removeCallbacks(longPress);
                        if (!moved) { if (shown) hide(); else show(); }
                        else Prefs.get(OverlayService.this).edit()
                                .putInt("bubble_x", lp.x).putInt("bubble_y", lp.y).apply();
                        return true;
                }
                return false;
            }
        });
        wm.addView(bubble, lp);
    }

    /** Перетаскивание окна за заголовок. */
    private class Mover implements View.OnTouchListener {
        int sx, sy; float tx, ty;
        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    sx = plp.x; sy = plp.y; tx = e.getRawX(); ty = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    plp.x = sx + (int) (e.getRawX() - tx);
                    plp.y = sy + (int) (e.getRawY() - ty);
                    wm.updateViewLayout(panel, plp);
                    return true;
                case MotionEvent.ACTION_UP:
                    saveGeometry();
                    return true;
            }
            return false;
        }
    }

    /** Изменение размера за уголок. */
    private class Resizer implements View.OnTouchListener {
        int sw, sh; float tx, ty;
        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    sw = plp.width; sh = plp.height; tx = e.getRawX(); ty = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    plp.width = Math.max(dp(280), sw + (int) (e.getRawX() - tx));
                    plp.height = Math.max(dp(240), sh + (int) (e.getRawY() - ty));
                    wm.updateViewLayout(panel, plp);
                    return true;
                case MotionEvent.ACTION_UP:
                    saveGeometry();
                    return true;
            }
            return false;
        }
    }

    // ---------- музыка ----------

    private void initMusic() {
        msm = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
        listener = new ComponentName(this, MediaListener.class);
        try {
            msm.addOnActiveSessionsChangedListener(sessions, listener);
            musicAccess = true;
            pick(msm.getActiveSessions(listener));
        } catch (SecurityException e) {
            musicAccess = false;
            renderMusic();
        }
    }

    private void pick(List<MediaController> list) {
        MediaController best = null;
        if (list != null) {
            for (MediaController c : list) if (Prefs.MUSIC_PKG.equals(c.getPackageName())) { best = c; break; }
            if (best == null) for (MediaController c : list) {
                PlaybackState s = c.getPlaybackState();
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) { best = c; break; }
            }
            if (best == null && !list.isEmpty()) best = list.get(0);
        }
        if (mc != null && best != null && mc.getSessionToken().equals(best.getSessionToken())) {
            renderMusic();
            return;
        }
        if (mc != null) mc.unregisterCallback(mcb);
        mc = best;
        if (mc != null) mc.registerCallback(mcb, ui);
        renderMusic();
    }

    private void renderMusic() {
        if (mTitle == null) return;
        if (!musicAccess) {
            mTitle.setText("Музыка: нужен доступ");
            mArtist.setText("Долгое нажатие на «Я» → настройки");
            return;
        }
        if (mc == null) {
            mTitle.setText("Яндекс Музыка");
            mArtist.setText("Нажмите, чтобы открыть");
            art.setImageBitmap(null);
            btnPlay.setText("▶");
            return;
        }
        MediaMetadata m = mc.getMetadata();
        String t = null, a = null;
        Bitmap b = null;
        if (m != null) {
            t = m.getString(MediaMetadata.METADATA_KEY_TITLE);
            if (t == null) t = m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            a = m.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (a == null) a = m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
            b = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        }
        mTitle.setText(t != null ? t : "—");
        mArtist.setText(a != null ? a : "");
        art.setImageBitmap(b);
        PlaybackState s = mc.getPlaybackState();
        boolean playing = s != null && s.getState() == PlaybackState.STATE_PLAYING;
        btnPlay.setText(playing ? "⏸" : "▶");
    }

    // ---------- мелочи ----------

    private TextView label(String text, float sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setGravity(Gravity.CENTER_VERTICAL);
        return tv;
    }

    private TextView chip(String text) {
        TextView tv = label(text, 15, 0xFFFFFFFF);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x33FFFFFF);
        bg.setCornerRadius(dp(16));
        tv.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
        lp.setMargins(dp(6), 0, 0, 0);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView control(String text) {
        TextView tv = label(text, 24, 0xFFFFFFFF);
        tv.setGravity(Gravity.CENTER);
        tv.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(56)));
        return tv;
    }

    private void startAsForeground() {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("ov", "Оверлей", NotificationManager.IMPORTANCE_MIN);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
            b = new Notification.Builder(this, "ov");
        } else {
            b = new Notification.Builder(this);
        }
        startForeground(1, b.setContentTitle("Я.Оверлей работает")
                .setSmallIcon(android.R.drawable.ic_dialog_map).build());
    }

    @Override
    public void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        if (msm != null && musicAccess) msm.removeOnActiveSessionsChangedListener(sessions);
        if (mc != null) mc.unregisterCallback(mcb);
        if (wm != null) {
            if (shown) wm.removeView(panel);
            if (bubble != null) wm.removeView(bubble);
        }
        if (web != null) web.destroy();
        super.onDestroy();
    }
}

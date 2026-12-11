package kg.yaoverlay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * Держит поверх всего маленькую плавающую кнопку «Я».
 * Тап — заново открыть окна Навигатора и Музыки, долгое нажатие — настройки.
 * При загрузке ждёт N секунд (пока прогрузится китайский рабочий стол) и открывает окна сам.
 */
public class OverlayService extends Service {
    private WindowManager wm;
    private TextView bubble;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startAsForeground();
        if (bubble == null && canOverlay()) addBubble();

        boolean boot = intent != null && intent.getBooleanExtra("boot", false);
        if (boot) {
            int delay = Prefs.get(this).getInt("delay", 15);
            new Handler(Looper.getMainLooper()).postDelayed(() -> Launcher.launchAll(this), delay * 1000L);
        }
        return START_STICKY;
    }

    private boolean canOverlay() {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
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
        Notification n = b.setContentTitle("Я.Оверлей работает")
                .setSmallIcon(android.R.drawable.ic_dialog_map).build();
        startForeground(1, n);
    }

    private void addBubble() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        bubble = new TextView(this);
        bubble.setText("Я");
        bubble.setTextSize(22);
        bubble.setTextColor(0xFFFFFFFF);
        bubble.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xCCFC3F1D); // красный Яндекса, полупрозрачный
        bubble.setBackground(bg);

        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        int size = (int) (64 * getResources().getDisplayMetrics().density);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(size, size, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Prefs.get(this).getInt("bubble_x", 20);
        lp.y = Prefs.get(this).getInt("bubble_y", 300);

        bubble.setOnTouchListener(new android.view.View.OnTouchListener() {
            int sx, sy; float tx, ty; long down; boolean moved;
            final Handler h = new Handler(Looper.getMainLooper());
            final Runnable longPress = () -> {
                if (!moved) startActivity(new Intent(OverlayService.this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                moved = true;
            };
            @Override public boolean onTouch(android.view.View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = lp.x; sy = lp.y; tx = e.getRawX(); ty = e.getRawY();
                        moved = false; down = System.currentTimeMillis();
                        h.postDelayed(longPress, 700);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - tx, dy = e.getRawY() - ty;
                        if (Math.abs(dx) > 15 || Math.abs(dy) > 15) { moved = true; h.removeCallbacks(longPress); }
                        if (moved) { lp.x = sx + (int) dx; lp.y = sy + (int) dy; wm.updateViewLayout(bubble, lp); }
                        return true;
                    case MotionEvent.ACTION_UP:
                        h.removeCallbacks(longPress);
                        if (!moved) Launcher.launchAll(OverlayService.this);
                        else Prefs.get(OverlayService.this).edit()
                                .putInt("bubble_x", lp.x).putInt("bubble_y", lp.y).apply();
                        return true;
                }
                return false;
            }
        });
        wm.addView(bubble, lp);
    }

    @Override
    public void onDestroy() {
        if (bubble != null && wm != null) wm.removeView(bubble);
        super.onDestroy();
    }
}

package kg.yaoverlay;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.lang.reflect.Method;

/** Открывает настоящие приложения Яндекса в плавающих окнах (freeform) нужного размера. */
public final class Launcher {
    private static final int WINDOWING_MODE_FREEFORM = 5;

    private Launcher() {}

    public static void launchAll(Context c) {
        SharedPreferences p = Prefs.get(c);
        Handler h = new Handler(Looper.getMainLooper());
        // Музыку первой, навигатор вторым — чтобы навигатор оказался сверху.
        if (p.getBoolean("music_on", true)) launch(c, Prefs.MUSIC_PKG, "music");
        if (p.getBoolean("navi_on", true)) h.postDelayed(() -> launch(c, Prefs.NAVI_PKG, "navi"), 1500);
    }

    public static void launch(Context c, String pkg, String key) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Toast.makeText(c, "Не установлено: " + pkg, Toast.LENGTH_LONG).show();
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);

        SharedPreferences p = Prefs.get(c);
        int[] d = Prefs.defaults(key);
        int x = p.getInt(key + "_x", d[0]), y = p.getInt(key + "_y", d[1]);
        int w = p.getInt(key + "_w", d[2]), hgt = p.getInt(key + "_h", d[3]);

        ActivityOptions opts = ActivityOptions.makeBasic();
        opts.setLaunchBounds(new Rect(x, y, x + w, y + hgt));
        try {
            // Скрытый API: режим плавающего окна. Работает, если на магнитоле включён freeform.
            Method m = ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
            m.invoke(opts, WINDOWING_MODE_FREEFORM);
        } catch (Throwable ignored) { }

        try {
            c.startActivity(i, opts.toBundle());
        } catch (Throwable t) {
            c.startActivity(i); // запасной вариант — просто открыть
        }
    }
}

package kg.yaoverlay;

import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** Открыть приложение (Навигатор, Яндекс Музыку) на весь экран. */
public final class Launcher {
    private Launcher() {}

    public static void open(Context c, String pkg) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Toast.makeText(c, "Не установлено: " + pkg, Toast.LENGTH_LONG).show();
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(c, "Не удалось открыть: " + pkg, Toast.LENGTH_LONG).show();
        }
    }
}

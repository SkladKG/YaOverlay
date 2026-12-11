package kg.yaoverlay;

import android.content.Context;
import android.content.SharedPreferences;

/** Все настройки: какие приложения, где и какого размера окна. */
public final class Prefs {
    public static final String NAVI_PKG = "ru.yandex.yandexnavi";
    public static final String MUSIC_PKG = "ru.yandex.music";

    private Prefs() {}

    public static SharedPreferences get(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    // Значения по умолчанию под экран ~1920x1080: навигатор слева, музыка внизу слева.
    // Подгоняются в настройках приложения.
    public static int[] defaults(String key) {
        switch (key) {
            case "navi": return new int[]{40, 90, 1000, 620};   // x, y, ширина, высота
            case "music": return new int[]{40, 730, 1000, 260};
            default: return new int[]{0, 0, 800, 600};
        }
    }
}

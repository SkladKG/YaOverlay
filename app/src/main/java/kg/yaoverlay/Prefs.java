package kg.yaoverlay;

import android.content.Context;
import android.content.SharedPreferences;

/** Общие настройки приложения. */
public final class Prefs {
    public static final String NAVI_PKG = "ru.yandex.yandexnavi";
    public static final String MUSIC_PKG = "ru.yandex.music";
    public static final String DEFAULT_URL = "https://yandex.ru/maps/";

    private Prefs() {}

    public static SharedPreferences get(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }
}

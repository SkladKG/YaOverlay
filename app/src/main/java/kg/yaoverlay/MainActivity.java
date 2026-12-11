package kg.yaoverlay;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Настройки: разрешения, автозапуск, адрес карты, сброс окна. */
public class MainActivity extends Activity {
    private SharedPreferences p;
    private LinearLayout root;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Prefs.get(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(40, 30, 40, 30);
        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);

        title("Я.Оверлей — Яндекс Карты и Музыка поверх экрана");

        button("1. Разрешить показ поверх других окон", v -> {
            if (Build.VERSION.SDK_INT >= 23)
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
        });
        button("2. Разрешить геолокацию (для карты)", v -> {
            if (Build.VERSION.SDK_INT >= 23)
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
        });
        button("3. Доступ к музыке (уведомления)", v -> {
            try {
                startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
            } catch (Exception e) {
                Toast.makeText(this, "На магнитоле нет этого экрана — используйте команду ADB ниже",
                        Toast.LENGTH_LONG).show();
            }
        });

        title("Запуск");
        check("Показывать окно при включении", "autostart");
        number("Задержка после загрузки, сек", "delay", 15);

        title("Адрес карты");
        EditText url = new EditText(this);
        url.setSingleLine(true);
        url.setText(p.getString("url", Prefs.DEFAULT_URL));
        root.addView(url);

        button("Показать окно сейчас", v -> {
            p.edit().putString("url", url.getText().toString().trim()).apply();
            startSvc("show");
        });
        button("Вернуть окно на место и стандартный размер", v -> {
            p.edit().remove("win_x").remove("win_y").remove("win_w").remove("win_h").apply();
            startSvc("reset");
        });
        button("Остановить", v -> stopService(new Intent(this, OverlayService.class)));

        TextView hint = new TextView(this);
        hint.setTextIsSelectable(true);
        hint.setText("\nОкно двигается за заголовок «✥ Яндекс Карты», размер меняется за уголок ⤡. "
                + "Кнопка «—» прячет окно, красная «Я» — показывает/прячет, долгое нажатие на «Я» — эти настройки.\n\n"
                + "Если пункты 1–3 не открываются на магнитоле, выдайте разрешения через ADB:\n"
                + "adb shell appops set kg.yaoverlay SYSTEM_ALERT_WINDOW allow\n"
                + "adb shell pm grant kg.yaoverlay android.permission.ACCESS_FINE_LOCATION\n"
                + "adb shell cmd notification allow_listener kg.yaoverlay/kg.yaoverlay.MediaListener");
        root.addView(hint);
    }

    private void startSvc(String cmd) {
        Intent s = new Intent(this, OverlayService.class).putExtra("cmd", cmd);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(s); else startService(s);
    }

    private void title(String t) {
        TextView tv = new TextView(this);
        tv.setText("\n" + t);
        tv.setTextSize(20);
        root.addView(tv);
    }

    private void button(String t, android.view.View.OnClickListener l) {
        Button btn = new Button(this);
        btn.setText(t);
        btn.setOnClickListener(l);
        root.addView(btn);
    }

    private void check(String t, String key) {
        CheckBox cb = new CheckBox(this);
        cb.setText(t);
        cb.setChecked(p.getBoolean(key, true));
        cb.setOnCheckedChangeListener((v, on) -> p.edit().putBoolean(key, on).apply());
        root.addView(cb);
    }

    private void number(String label, String key, int def) {
        LinearLayout row = new LinearLayout(this);
        TextView tv = new TextView(this);
        tv.setText(label + "  ");
        EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setText(String.valueOf(p.getInt(key, def)));
        et.setMinWidth(160);
        et.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) {
                try { p.edit().putInt(key, Integer.parseInt(s.toString().trim())).apply(); }
                catch (NumberFormatException ignored) { }
            }
        });
        row.addView(tv);
        row.addView(et);
        root.addView(row);
    }
}

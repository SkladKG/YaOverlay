package kg.yaoverlay;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Экран настроек: размеры окон, задержка, автозапуск, кнопка «Проверить». */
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

        title("Я.Оверлей — Навигатор и Музыка поверх экрана");

        button("1. Разрешить показ поверх других окон", v -> {
            if (Build.VERSION.SDK_INT >= 23)
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
        });

        check("Автозапуск при включении", "autostart");
        number("Задержка после загрузки, сек", "delay", 15);

        title("Яндекс Навигатор");
        check("Открывать", "navi_on");
        rect("navi");

        title("Яндекс Музыка");
        check("Открывать", "music_on");
        rect("music");

        button("Сохранить и проверить сейчас", v -> {
            startSvc();
            Launcher.launchAll(this);
        });
        button("Запустить плавающую кнопку", v -> startSvc());
        button("Остановить", v -> stopService(new Intent(this, OverlayService.class)));

        TextView hint = new TextView(this);
        hint.setText("\nКнопка «Я» поверх экрана: тап — открыть окна заново, "
                + "долгое нажатие — эти настройки, перетаскивание — переместить.\n\n"
                + "Если приложения открываются на весь экран — на магнитоле выключен режим "
                + "плавающих окон, его включают через ADB (см. README).");
        root.addView(hint);
    }

    private void startSvc() {
        Intent s = new Intent(this, OverlayService.class);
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
        et.setOnFocusChangeListener((v, f) -> {
            if (!f) save(key, et);
        });
        et.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) { save(key, et); }
        });
        row.addView(tv);
        row.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(row);
    }

    private void rect(String key) {
        int[] d = Prefs.defaults(key);
        number("X (отступ слева)", key + "_x", d[0]);
        number("Y (отступ сверху)", key + "_y", d[1]);
        number("Ширина", key + "_w", d[2]);
        number("Высота", key + "_h", d[3]);
    }

    private void save(String key, EditText et) {
        try {
            p.edit().putInt(key, Integer.parseInt(et.getText().toString().trim())).apply();
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Нужно число", Toast.LENGTH_SHORT).show();
        }
    }
}

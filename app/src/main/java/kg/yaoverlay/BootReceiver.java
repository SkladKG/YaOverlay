package kg.yaoverlay;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Автозапуск при включении зажигания / загрузке магнитолы. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (!Prefs.get(c).getBoolean("autostart", true)) return;
        Intent s = new Intent(c, OverlayService.class).putExtra("boot", true);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s);
    }
}

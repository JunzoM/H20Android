package com.bestdelight.h20home;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import java.util.Calendar;

/**
 * 毎日決まった時刻に端末を再起動する（長時間運用でのメモリ漏れ・熱による不調をリセット）。
 * 再起動は root(su) で実行。初回は SuperSU の許可ダイアログが出るので「許可」を選ぶ。
 */
public class DailyReboot extends BroadcastReceiver {
    static final int HOUR = 4;   // 再起動する時刻（時）
    static final int MINUTE = 0;
    static final String ACTION_REBOOT = "com.bestdelight.h20home.DAILY_REBOOT";
    static final String ACTION_TEST = "com.bestdelight.h20home.TEST_REBOOT"; // adb からの動作確認用
    private static final String TAG = "H20Home";

    /** 次の再起動を予約（何度呼んでもOK） */
    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Calendar next = Calendar.getInstance();
        next.set(Calendar.HOUR_OF_DAY, HOUR);
        next.set(Calendar.MINUTE, MINUTE);
        next.set(Calendar.SECOND, 0);
        next.set(Calendar.MILLISECOND, 0);
        if (next.getTimeInMillis() <= System.currentTimeMillis() + 60_000L) next.add(Calendar.DAY_OF_MONTH, 1);

        Intent i = new Intent(c, DailyReboot.class).setAction(ACTION_REBOOT);
        PendingIntent pi = PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT);
        if (Build.VERSION.SDK_INT >= 23) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pi);
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, next.getTimeInMillis(), pi);
        }
        Log.i(TAG, "次の再起動: " + next.getTime());
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent.getAction();
        if (ACTION_REBOOT.equals(a)) {
            // 時刻合わせ前などで起動直後に鳴った場合は再起動しない（再起動ループ防止）
            if (SystemClock.elapsedRealtime() < 60L * 60 * 1000) { schedule(c); return; }
            reboot(c);
        } else if (ACTION_TEST.equals(a)) {
            reboot(c);
        }
    }

    private static void reboot(Context c) {
        Log.i(TAG, "再起動します");
        try {
            Process p = Runtime.getRuntime().exec(new String[] { "su", "-c", "reboot" });
            p.waitFor();
        } catch (Exception e) {
            Log.e(TAG, "再起動に失敗（root権限がない？）", e);
        }
        schedule(c); // 失敗した時のために翌日分を予約
    }
}

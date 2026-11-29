package com.bestdelight.h20home;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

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
        Intent i0 = new Intent(c, DailyReboot.class).setAction(ACTION_REBOOT);
        if (Calendar.getInstance().get(Calendar.YEAR) < 2024) {
            // 起動直後で時計が合っていない（01/01 等）→ 予約しない。時刻が合ったら TIME_SET で予約し直す
            am.cancel(PendingIntent.getBroadcast(c, 0, i0, PendingIntent.FLAG_UPDATE_CURRENT));
            record("時計が未設定のため予約を保留");
            return;
        }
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
        record("予約: " + new SimpleDateFormat("MM/dd HH:mm", Locale.JAPAN).format(next.getTime()));
    }

    /** 再起動まわりの記録を本体のファイルに残す（再起動してもログが消えないように） */
    static void record(String msg) {
        try {
            File f = new File(UsbVideos.internalDir(), "h20home-log.txt");
            f.getParentFile().mkdirs();
            if (f.length() > 200 * 1024) f.delete(); // 大きくなりすぎたら作り直し
            FileWriter w = new FileWriter(f, true);
            w.write(new SimpleDateFormat("MM/dd HH:mm:ss", Locale.JAPAN).format(new Date())
                    + " up=" + (SystemClock.elapsedRealtime() / 60000) + "分 " + msg + "\n");
            w.close();
        } catch (Exception ignored) {}
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent.getAction();
        if (ACTION_REBOOT.equals(a)) {
            record("アラーム受信");
            // 時刻合わせ前などで起動直後に鳴った場合は再起動しない（再起動ループ防止）
            if (SystemClock.elapsedRealtime() < 60L * 60 * 1000) { record("起動から1時間以内のためスキップ"); schedule(c); return; }
            Calendar now = Calendar.getInstance();
            if (now.get(Calendar.HOUR_OF_DAY) != HOUR || now.get(Calendar.MINUTE) >= 30) {
                record("予定時刻（" + HOUR + "時台）ではないためスキップ"); schedule(c); return;
            }
            reboot(c);
        } else if (ACTION_TEST.equals(a)) {
            reboot(c);
        }
    }

    private static void reboot(Context c) {
        Log.i(TAG, "再起動します");
        // 1) システムアプリとして入っていれば、Android標準の再起動（root不要）
        try {
            android.os.PowerManager pm = (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
            record("再起動を実行（PowerManager）");
            pm.reboot("h20home-daily");
            return;
        } catch (Throwable t) {
            record("PowerManager不可: " + t.getClass().getSimpleName() + "（システムアプリ化されていない）");
        }
        // 2) だめなら su
        record("再起動を実行（su）");
        try {
            Process p = Runtime.getRuntime().exec(new String[] { "su", "-c", "reboot" });
            int code = p.waitFor();
            record("su 終了コード=" + code + (code != 0 ? "（SuperSUで許可されていない可能性）" : ""));
        } catch (Exception e) {
            Log.e(TAG, "再起動に失敗（root権限がない？）", e);
            record("失敗: " + e);
        }
        schedule(c); // 失敗した時のために翌日分を予約
    }
}

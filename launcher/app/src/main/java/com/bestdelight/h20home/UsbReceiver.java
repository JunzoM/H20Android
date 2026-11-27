package com.bestdelight.h20home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** USBの抜き差しを受け取る */
public class UsbReceiver extends BroadcastReceiver {
    static final String ACTION_USB_GONE = "com.bestdelight.h20home.USB_GONE";

    @Override
    public void onReceive(Context context, Intent intent) {
        String a = intent.getAction();
        if (Intent.ACTION_MEDIA_MOUNTED.equals(a)) {
            // 挿された → 抑止を解除して再生画面へ（動画が無ければ再生画面が自分で閉じる）
            UsbVideos.setSuppressed(context, false);
            Intent p = new Intent(context, PlayerActivity.class);
            p.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            p.putExtra(PlayerActivity.EXTRA_FROM_MOUNT, true);
            context.startActivity(p);
        } else {
            // 抜かれた → 再生画面を閉じる（ホームに戻る）
            // 抜く途中でまだファイルが見えても再起動しないよう、次に挿されるまで抑止
            UsbVideos.setSuppressed(context, true);
            Intent gone = new Intent(ACTION_USB_GONE);
            gone.setPackage(context.getPackageName());
            context.sendBroadcast(gone);
        }
    }
}

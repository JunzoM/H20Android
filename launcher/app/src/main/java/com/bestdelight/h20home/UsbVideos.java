package com.bestdelight.h20home;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** USBメモリ内の動画を探す */
final class UsbVideos {
    private static final String[] EXT = {
            ".mp4", ".m4v", ".mkv", ".mov", ".avi", ".ts", ".m2ts", ".mpg", ".mpeg", ".wmv", ".flv", ".webm", ".3gp"
    };
    private static final String[] IMG_EXT = { ".jpg", ".jpeg", ".png", ".bmp", ".gif", ".webp" };
    // USBメモリが現れる場所（Android 7 / Rockchip）
    private static final String[] ROOTS = { "/storage", "/mnt/usb_storage", "/mnt/media_rw" };
    private static final int MAX_DEPTH = 3;

    private UsbVideos() {}

    /** 挿さっている全USBの動画をファイル名順で返す（無ければ空） */
    static List<File> find() { return find(false); }

    /** 動画のみ、または動画＋写真 */
    static List<File> find(boolean withImages) {
        List<File> out = new ArrayList<>();
        String internal = Environment.getExternalStorageDirectory().getAbsolutePath();
        for (File vol : volumes()) {
            if (vol.getAbsolutePath().equals(internal)) continue;
            scan(vol, 0, out, withImages);
            if (!out.isEmpty()) break; // 最初に見つかったUSBだけ使う
        }
        Collections.sort(out, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return a.getAbsolutePath().compareToIgnoreCase(b.getAbsolutePath());
            }
        });
        return out;
    }

    /** USBのボリューム（フォルダ）一覧 */
    static List<File> volumes() {
        List<File> vols = new ArrayList<>();
        for (String r : ROOTS) {
            File[] kids = new File(r).listFiles();
            if (kids == null) continue;
            for (File k : kids) {
                String n = k.getName();
                if (n.equals("emulated") || n.equals("self") || n.equals("sdcard0") || n.startsWith(".")) continue;
                if (k.isDirectory() && k.canRead()) vols.add(k);
            }
        }
        return vols;
    }

    private static void scan(File dir, int depth, List<File> out, boolean withImages) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            String name = f.getName();
            if (name.startsWith(".") || name.equals("LOST.DIR") || name.equals("System Volume Information")) continue;
            if (f.isDirectory()) {
                if (depth < MAX_DEPTH) scan(f, depth + 1, out, withImages);
            } else if ((isVideo(name) || (withImages && isImage(name))) && f.length() > 0) {
                out.add(f);
            }
        }
    }

    static boolean isImage(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (String e : IMG_EXT) if (n.endsWith(e)) return true;
        return false;
    }

    static boolean isVideo(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (String e : EXT) if (n.endsWith(e)) return true;
        return false;
    }

    // ---- 「戻るで止めた」状態の記録（USBを挿し直すと解除） ----
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("h20home", Context.MODE_PRIVATE);
    }
    static boolean isSuppressed(Context c) { return prefs(c).getBoolean("suppressed", false); }
    static void setSuppressed(Context c, boolean v) { prefs(c).edit().putBoolean("suppressed", v).apply(); }
}

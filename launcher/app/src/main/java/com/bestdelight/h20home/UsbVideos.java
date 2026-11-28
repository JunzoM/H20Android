package com.bestdelight.h20home;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** USBメモリ内の動画を探す */
final class UsbVideos {
    private static final String[] EXT = {
            ".mp4", ".m4v", ".mkv", ".mov", ".avi", ".ts", ".m2ts", ".mpg", ".mpeg", ".wmv", ".flv", ".webm", ".3gp"
    };
    private static final String[] IMG_EXT = { ".jpg", ".jpeg", ".png", ".bmp", ".gif", ".webp" };
    // USBメモリが現れる場所（Android 7 / Rockchip）
    private static final String[] ROOTS = { "/storage", "/mnt/usb_storage", "/mnt/media_rw" };
    private static final int MAX_DEPTH = 3;
    private static final int MAX_FILES = 2000;   // ファイルが大量でも固まらないよう上限
    private static final String[] SKIP_DIRS = { "LOST.DIR", "System Volume Information", "$RECYCLE.BIN", "Android" };

    /** 探索は必ず裏のスレッドで（画面が固まらないように） */
    interface Callback { void done(List<File> files); }
    private static final ExecutorService BG = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static final int MODE_PLAYLIST = 0; // 再生用: USBの動画（無ければ本体の動画）
    static final int MODE_BROWSE = 1;   // 一覧用: USBと本体の動画・写真すべて
    static final int MODE_INTERNAL = 2; // 本体の動画のみ

    /** 本体の動画フォルダ（Macから adb push で入れる場所） */
    static File internalDir() { return new File(Environment.getExternalStorageDirectory(), "H20Videos"); }

    static boolean isInternal(String path) {
        return path != null && path.startsWith(internalDir().getAbsolutePath() + "/");
    }

    static List<File> findInternal(boolean withImages) {
        List<File> out = new ArrayList<>();
        File d = internalDir();
        if (!d.isDirectory()) d.mkdirs();
        scan(d, 0, out, withImages);
        sortByPath(out);
        return out;
    }

    static List<File> findByMode(int mode) {
        if (mode == MODE_INTERNAL) return findInternal(false);
        if (mode == MODE_BROWSE) {
            List<File> all = find(true);
            all.addAll(findInternal(true));
            return all;
        }
        List<File> usb = find(false);
        return usb.isEmpty() ? findInternal(false) : usb; // USBを優先
    }

    static void findAsync(final int mode, final Callback cb) {
        BG.execute(new Runnable() {
            @Override public void run() {
                List<File> r;
                try { r = findByMode(mode); } catch (Throwable t) { r = new ArrayList<>(); }
                final List<File> result = r;
                MAIN.post(new Runnable() { @Override public void run() { cb.done(result); } });
            }
        });
    }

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
        sortByPath(out);
        return out;
    }

    private static void sortByPath(List<File> out) {
        Collections.sort(out, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                return a.getAbsolutePath().compareToIgnoreCase(b.getAbsolutePath());
            }
        });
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
            if (out.size() >= MAX_FILES) return;
            String name = f.getName();
            if (name.startsWith(".") || skipDir(name)) continue;
            if (f.isDirectory()) {
                if (depth < MAX_DEPTH) scan(f, depth + 1, out, withImages);
            } else if ((isVideo(name) || (withImages && isImage(name))) && f.length() > 0) {
                out.add(f);
            }
        }
    }

    private static boolean skipDir(String name) {
        for (String d : SKIP_DIRS) if (d.equalsIgnoreCase(name)) return true;
        return false;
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

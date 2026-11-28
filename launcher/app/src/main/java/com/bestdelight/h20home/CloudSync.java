package com.bestdelight.h20home;

import android.app.AlarmManager;
import android.app.IntentService;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.PowerManager;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Googleドライブの共有フォルダと、本体の H20Videos/cloud フォルダを同じ中身にそろえる。
 * - 30分ごと＋起動時に確認。新しい/変わった動画をダウンロード、フォルダから消えた動画は本体からも消す
 * - フォルダは「リンクを知っている全員が閲覧可」、APIキーは Drive API を有効にしたもの
 */
public class CloudSync extends IntentService {
    static final String ACTION_UPDATED = "com.bestdelight.h20home.CLOUD_UPDATED";
    private static final String TAG = "H20Home";
    private static final long INTERVAL_MS = 30L * 60 * 1000;
    private static final long KEEP_FREE_BYTES = 300L * 1024 * 1024; // 本体に最低300MBは残す
    private static final String API = "https://www.googleapis.com/drive/v3/files";

    public CloudSync() { super("CloudSync"); }

    // ---------------- 設定・予約 ----------------
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("cloud", Context.MODE_PRIVATE); }

    static void configure(Context c, String folderId, String apiKey) {
        prefs(c).edit().putString("folder", folderId).putString("key", apiKey).apply();
    }

    static boolean isConfigured(Context c) {
        SharedPreferences p = prefs(c);
        return p.getString("folder", "").length() > 0 && p.getString("key", "").length() > 0;
    }

    static File dir() { return new File(UsbVideos.internalDir(), "cloud"); }

    /** 30分ごとの確認を予約（初回は30秒後） */
    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = PendingIntent.getService(c, 1, new Intent(c, CloudSync.class), PendingIntent.FLAG_UPDATE_CURRENT);
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + 30_000L, INTERVAL_MS, pi);
    }

    static void syncNow(Context c) { c.startService(new Intent(c, CloudSync.class)); }

    /** ホーム画面に出す一言（例: 「クラウド 12:30 ✓ 3本」） */
    static String statusText(Context c) {
        if (!isConfigured(c)) return "";
        return prefs(c).getString("status", "クラウド 未確認");
    }

    // ---------------- 本体 ----------------
    @Override
    protected void onHandleIntent(Intent intent) {
        if (!isConfigured(this)) return;
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
        if (ni == null || !ni.isConnected()) { setStatus("クラウド 未接続", false); return; }

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "h20home:sync");
        wl.acquire(2 * 60 * 60 * 1000L);
        try {
            sync();
        } catch (Exception e) {
            Log.e(TAG, "クラウド同期エラー", e);
            setStatus("クラウド " + now() + " ×", false);
        } finally {
            if (wl.isHeld()) wl.release();
        }
    }

    private void sync() throws Exception {
        SharedPreferences p = prefs(this);
        String folder = p.getString("folder", ""), key = p.getString("key", "");
        File dir = dir();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new Exception("フォルダを作れません: " + dir);

        // 1) フォルダの中身を取得
        String q = URLEncoder.encode("'" + folder + "' in parents and trashed = false", "UTF-8");
        String url = API + "?q=" + q + "&pageSize=1000&supportsAllDrives=true&includeItemsFromAllDrives=true"
                + "&fields=" + URLEncoder.encode("files(id,name,size,md5Checksum,mimeType)", "UTF-8")
                + "&key=" + URLEncoder.encode(key, "UTF-8");
        JSONArray files = new JSONObject(httpGetString(url)).getJSONArray("files");

        // 2) 動画だけ、ファイル名 → 情報
        Map<String, JSONObject> remote = new HashMap<>();
        for (int i = 0; i < files.length(); i++) {
            JSONObject f = files.getJSONObject(i);
            String name = f.optString("name", "").replace('/', '_');
            if (name.startsWith(".") || !UsbVideos.isVideo(name)) continue;
            if (remote.containsKey(name)) name = f.getString("id").substring(0, 6) + "_" + name; // 同名対策
            remote.put(name, f);
        }

        // 3) ダウンロード（無い・変わった物だけ）
        boolean changed = false;
        int failed = 0;
        SharedPreferences.Editor state = getSharedPreferences("cloud_state", MODE_PRIVATE).edit();
        SharedPreferences st = getSharedPreferences("cloud_state", MODE_PRIVATE);
        for (Map.Entry<String, JSONObject> e : remote.entrySet()) {
            String name = e.getKey();
            JSONObject f = e.getValue();
            long size = f.optLong("size", -1);
            String sig = f.optString("md5Checksum", "") + "|" + size;
            File local = new File(dir, name);
            if (local.exists() && sig.equals(st.getString(name, null)) && (size < 0 || local.length() == size)) continue;

            if (size > 0 && free(dir) - size < KEEP_FREE_BYTES) {
                Log.w(TAG, "容量不足でスキップ: " + name);
                failed++;
                continue;
            }
            setStatus("クラウド ダウンロード中: " + name, false);
            String dl = API + "/" + f.getString("id") + "?alt=media&supportsAllDrives=true&key=" + URLEncoder.encode(key, "UTF-8");
            File part = new File(dir, name + ".part");
            boolean ok = download(dl, part, size);
            if (ok) {
                if (local.exists()) local.delete();
                ok = part.renameTo(local);
            }
            if (ok) {
                state.putString(name, sig).apply();
                changed = true;
                Log.i(TAG, "ダウンロード完了: " + name);
            } else {
                part.delete();
                failed++;
            }
        }

        // 4) フォルダから消えた動画・中断した .part を本体からも削除
        Set<String> keep = new HashSet<>(remote.keySet());
        File[] locals = dir.listFiles();
        if (locals != null) {
            for (File l : locals) {
                if (!keep.contains(l.getName())) {
                    if (l.delete()) { state.remove(l.getName()).apply(); if (!l.getName().endsWith(".part")) changed = true; }
                }
            }
        }

        setStatus("クラウド " + now() + (failed == 0 ? " ✓ " : " △ ") + remote.size() + "本", changed);
    }

    private void setStatus(String s, boolean changed) {
        prefs(this).edit().putString("status", s).apply();
        Intent i = new Intent(ACTION_UPDATED);
        i.putExtra("changed", changed);
        i.setPackage(getPackageName());
        sendBroadcast(i);
    }

    private static String now() { return new SimpleDateFormat("HH:mm", Locale.JAPAN).format(new Date()); }

    private static long free(File dir) {
        StatFs s = new StatFs(dir.getAbsolutePath());
        return s.getAvailableBlocksLong() * s.getBlockSizeLong();
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(20_000);
        c.setReadTimeout(60_000);
        c.setInstanceFollowRedirects(true);
        return c;
    }

    private static String httpGetString(String url) throws Exception {
        HttpURLConnection c = open(url);
        try {
            int code = c.getResponseCode();
            InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while (in != null && (n = in.read(buf)) > 0) out.write(buf, 0, n);
            String body = out.toString("UTF-8");
            if (code >= 400) throw new Exception("HTTP " + code + ": " + body);
            return body;
        } finally { c.disconnect(); }
    }

    private static boolean download(String url, File to, long expected) {
        HttpURLConnection c = null;
        try {
            c = open(url);
            if (c.getResponseCode() != 200) { Log.e(TAG, "DL HTTP " + c.getResponseCode()); return false; }
            InputStream in = new BufferedInputStream(c.getInputStream());
            FileOutputStream out = new FileOutputStream(to);
            byte[] buf = new byte[64 * 1024];
            long total = 0;
            int n;
            try {
                while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); total += n; }
                out.getFD().sync();
            } finally { out.close(); in.close(); }
            return expected < 0 || total == expected;
        } catch (Exception e) {
            Log.e(TAG, "DL失敗", e);
            return false;
        } finally { if (c != null) c.disconnect(); }
    }
}

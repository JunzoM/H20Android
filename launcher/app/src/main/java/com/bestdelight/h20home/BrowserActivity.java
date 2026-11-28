package com.bestdelight.h20home;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** USBメモリの動画・写真の一覧（MediaCenterの代わり） */
public class BrowserActivity extends Activity {
    private ListView list;
    private TextView title, empty;
    private final List<Item> items = new ArrayList<>();
    private final ArrayList<String> imagePaths = new ArrayList<>();
    private final Handler handler = new Handler();
    private Adapter adapter;

    /** 一覧の1行。file == null は「すべてリピート再生」 */
    private static final class Item {
        final File file; final boolean video; final String label, sub;
        Item(File f, boolean v, String l, String s) { file = f; video = v; label = l; sub = s; }
    }

    private final BroadcastReceiver usbChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            handler.postDelayed(new Runnable() { @Override public void run() { reload(); } }, 1500);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_browser);
        list = (ListView) findViewById(R.id.list);
        title = (TextView) findViewById(R.id.title);
        empty = (TextView) findViewById(R.id.empty);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) { open(items.get(pos)); }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(UsbReceiver.ACTION_USB_GONE);
        registerReceiver(usbChanged, f);
        reload();
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacksAndMessages(null);
        try { unregisterReceiver(usbChanged); } catch (IllegalArgumentException ignored) {}
    }

    private int generation = 0;

    private void reload() {
        final int gen = ++generation;
        title.setText("読み込み中…");
        UsbVideos.findAsync(UsbVideos.MODE_BROWSE, new UsbVideos.Callback() {
            @Override public void done(List<File> files) {
                if (gen != generation || isFinishing()) return; // 古い結果は捨てる
                showFiles(files);
            }
        });
    }

    private void showFiles(List<File> files) {
        items.clear();
        imagePaths.clear();
        int videos = 0;
        for (File f : files) if (UsbVideos.isVideo(f.getName())) videos++;
        int images = files.size() - videos;

        if (videos > 1) items.add(new Item(null, true, "▶ すべての動画をリピート再生", "USBがあればUSB、無ければ本体の動画を順番に"));
        for (File f : files) {
            boolean v = UsbVideos.isVideo(f.getName());
            String folder = UsbVideos.isInternal(f.getAbsolutePath()) ? "本体に保存"
                    : "USB" + (f.getParentFile() == null ? "" : " / " + f.getParentFile().getName());
            items.add(new Item(f, v, f.getName(), folder));
            if (!v) imagePaths.add(f.getAbsolutePath());
        }
        adapter.notifyDataSetChanged();

        if (files.isEmpty()) {
            title.setText("動画・写真");
            empty.setVisibility(View.VISIBLE);
            list.setVisibility(View.GONE);
        } else {
            title.setText("動画・写真（動画 " + videos + " ・ 写真 " + images + "）");
            empty.setVisibility(View.GONE);
            list.setVisibility(View.VISIBLE);
            list.requestFocus();
        }
    }

    private void open(Item it) {
        if (it.video) {
            Intent i = new Intent(this, PlayerActivity.class);
            i.putExtra(PlayerActivity.EXTRA_MANUAL, true);
            if (it.file != null) i.putExtra(PlayerActivity.EXTRA_START_PATH, it.file.getAbsolutePath());
            UsbVideos.setSuppressed(this, false);
            startActivity(i);
        } else {
            Intent i = new Intent(this, ImageViewerActivity.class);
            i.putStringArrayListExtra(ImageViewerActivity.EXTRA_PATHS, imagePaths);
            i.putExtra(ImageViewerActivity.EXTRA_INDEX, imagePaths.indexOf(it.file.getAbsolutePath()));
            startActivity(i);
        }
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int p) { return items.get(p); }
        @Override public long getItemId(int p) { return p; }
        @Override public View getView(int p, View v, ViewGroup parent) {
            if (v == null) v = LayoutInflater.from(BrowserActivity.this).inflate(R.layout.row_media, parent, false);
            Item it = items.get(p);
            ((ImageView) v.findViewById(R.id.icon)).setImageResource(it.video ? R.drawable.ic_media : R.drawable.ic_photo);
            ((TextView) v.findViewById(R.id.label)).setText(it.label);
            ((TextView) v.findViewById(R.id.sub)).setText(it.sub);
            return v;
        }
    }
}

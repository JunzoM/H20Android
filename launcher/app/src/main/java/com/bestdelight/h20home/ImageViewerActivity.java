package com.bestdelight.h20home;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;

/** 写真の全画面表示（◀▶で前後）。画面サイズに縮小して読むのでメモリは少なめ */
public class ImageViewerActivity extends Activity {
    static final String EXTRA_PATHS = "paths";
    static final String EXTRA_INDEX = "index";
    private static final int MAX_W = 1920, MAX_H = 1080;

    private ImageView image;
    private TextView caption;
    private ArrayList<String> paths;
    private int index;
    private Bitmap current;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_image);
        image = (ImageView) findViewById(R.id.image);
        caption = (TextView) findViewById(R.id.caption);
        paths = getIntent().getStringArrayListExtra(EXTRA_PATHS);
        index = Math.max(0, getIntent().getIntExtra(EXTRA_INDEX, 0));
        if (paths == null || paths.isEmpty()) { finish(); return; }
        show();
    }

    private void show() {
        String path = paths.get(index);
        Bitmap bmp = decode(path);
        image.setImageBitmap(bmp);
        if (current != null && current != bmp) current.recycle();
        current = bmp;
        String name = path.substring(path.lastIndexOf('/') + 1);
        caption.setText((index + 1) + " / " + paths.size() + "　" + name);
        caption.setVisibility(View.VISIBLE);
        caption.removeCallbacks(hideCaption);
        caption.postDelayed(hideCaption, 3000);
    }

    private final Runnable hideCaption = new Runnable() {
        @Override public void run() { caption.setVisibility(View.GONE); }
    };

    private static Bitmap decode(String path) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= MAX_W || o.outHeight / (sample * 2) >= MAX_H) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.RGB_565; // メモリ半分
            Bitmap bmp = BitmapFactory.decodeFile(path, o);
            if (bmp == null) return null;

            // スマホ写真の向き（縦撮り）を補正
            int deg = 0;
            try {
                int ori = new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                if (ori == ExifInterface.ORIENTATION_ROTATE_90) deg = 90;
                else if (ori == ExifInterface.ORIENTATION_ROTATE_180) deg = 180;
                else if (ori == ExifInterface.ORIENTATION_ROTATE_270) deg = 270;
            } catch (Exception ignored) {}
            if (deg != 0) {
                Matrix m = new Matrix();
                m.postRotate(deg);
                Bitmap r = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
                if (r != bmp) bmp.recycle();
                bmp = r;
            }
            return bmp;
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) {
            index = (index + 1) % paths.size(); show(); return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
            index = (index - 1 + paths.size()) % paths.size(); show(); return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            caption.setVisibility(caption.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        image.setImageDrawable(null);
        if (current != null) current.recycle();
        super.onDestroy();
    }
}

package com.gillani.retv.launcher;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.tv.TvContract;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * "Top picks": reads the suggestions apps (e.g. YouTube) publish to Android's TV provider,
 * plus a tiny image loader. Everything fails quietly: no permission = empty list.
 */
final class Picks {
    static final class Pick {
        String pkg, title, desc, poster, intentUri;
    }

    private static final ExecutorService IO = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    // ~6 MB of decoded images max: safe on a 512 MB TV.
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(6 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    static String lastError = "";

    private Picks() {}

    interface Done<T> { void got(T value); }

    /** All suggestions (Watch Next first, then preview channels), on a background thread. */
    static void load(Context c, Done<List<Pick>> done) {
        Context app = c.getApplicationContext();
        IO.execute(() -> {
            List<Pick> out = new ArrayList<>();
            ContentResolver cr = app.getContentResolver();
            lastError = "";
            try {
                readPrograms(cr, TvContract.WatchNextPrograms.CONTENT_URI, null, out);
            } catch (Exception e) { lastError = "watch next: " + e.getClass().getSimpleName(); }
            try {
                Map<Long, String> channelPkg = new HashMap<>();
                try (Cursor ch = cr.query(TvContract.Channels.CONTENT_URI,
                        new String[]{TvContract.Channels._ID, TvContract.Channels.COLUMN_PACKAGE_NAME}, null, null, null)) {
                    while (ch != null && ch.moveToNext()) channelPkg.put(ch.getLong(0), ch.getString(1));
                }
                readPrograms(cr, TvContract.PreviewPrograms.CONTENT_URI, channelPkg, out);
            } catch (Exception e) { lastError += " preview: " + e.getClass().getSimpleName(); }
            MAIN.post(() -> done.got(out));
        });
    }

    private static void readPrograms(ContentResolver cr, Uri uri, Map<Long, String> channelPkg, List<Pick> out) {
        boolean preview = channelPkg != null;
        String[] cols = preview
                ? new String[]{TvContract.PreviewPrograms.COLUMN_CHANNEL_ID, TvContract.PreviewPrograms.COLUMN_TITLE,
                TvContract.PreviewPrograms.COLUMN_SHORT_DESCRIPTION, TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI,
                TvContract.PreviewPrograms.COLUMN_INTENT_URI}
                : new String[]{TvContract.WatchNextPrograms.COLUMN_PACKAGE_NAME, TvContract.WatchNextPrograms.COLUMN_TITLE,
                TvContract.WatchNextPrograms.COLUMN_SHORT_DESCRIPTION, TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI,
                TvContract.WatchNextPrograms.COLUMN_INTENT_URI};
        try (Cursor c = cr.query(uri, cols, null, null, null)) {
            int n = 0;
            while (c != null && c.moveToNext() && n < 60) {
                Pick p = new Pick();
                p.pkg = preview ? channelPkg.get(c.getLong(0)) : c.getString(0);
                p.title = c.getString(1);
                p.desc = c.getString(2);
                p.poster = c.getString(3);
                p.intentUri = c.getString(4);
                if (p.title == null || p.intentUri == null) continue;
                out.add(p);
                n++;
            }
        }
    }

    /** Load an image (http/https/content/android.resource) scaled to about maxW pixels wide. */
    static void image(Context c, String uri, int maxW, Done<Bitmap> done) {
        if (uri == null) return;
        String key = uri + "#" + maxW;
        Bitmap hit = CACHE.get(key);
        if (hit != null) { done.got(hit); return; }
        Context app = c.getApplicationContext();
        IO.execute(() -> {
            Bitmap b = null;
            try {
                byte[] data = read(app, uri);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, o);
                int s = 1;
                while (o.outWidth / (s * 2) >= maxW) s *= 2;
                o = new BitmapFactory.Options();
                o.inSampleSize = s;
                o.inPreferredConfig = Bitmap.Config.RGB_565; // half the memory
                b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
            } catch (Throwable ignored) {}
            if (b != null) CACHE.put(key, b);
            Bitmap fb = b;
            if (fb != null) MAIN.post(() -> done.got(fb));
        });
    }

    private static byte[] read(Context c, String uri) throws Exception {
        InputStream in;
        if (uri.startsWith("http")) {
            HttpURLConnection h = (HttpURLConnection) new URL(uri).openConnection();
            h.setConnectTimeout(6000);
            h.setReadTimeout(8000);
            in = h.getInputStream();
        } else {
            in = c.getContentResolver().openInputStream(Uri.parse(uri));
        }
        try (InputStream is = in) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int r, total = 0;
            while ((r = is.read(buf)) > 0) {
                bo.write(buf, 0, r);
                total += r;
                if (total > 6 * 1024 * 1024) break; // never load huge files
            }
            return bo.toByteArray();
        }
    }
}

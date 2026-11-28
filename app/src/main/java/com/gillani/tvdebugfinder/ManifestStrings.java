package com.gillani.tvdebugfinder;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Reads the string pool of an APK's binary AndroidManifest.xml (action names, class names, etc.). */
final class ManifestStrings {
    private ManifestStrings() {}

    static List<String> read(String apkPath) {
        List<String> out = new ArrayList<>();
        try (ZipFile zip = new ZipFile(apkPath)) {
            ZipEntry e = zip.getEntry("AndroidManifest.xml");
            if (e == null) return out;
            byte[] data;
            try (InputStream in = zip.getInputStream(e)) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                data = bos.toByteArray();
            }
            ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
            // XML chunk header is 8 bytes; string pool chunk follows.
            int pool = 8;
            if (data.length < pool + 28 || (b.getShort(pool) & 0xFFFF) != 0x0001) return out;
            int count = b.getInt(pool + 8);
            int flags = b.getInt(pool + 16);
            int stringsStart = b.getInt(pool + 20);
            boolean utf8 = (flags & 0x100) != 0;
            int offsetsAt = pool + 28;
            int base = pool + stringsStart;
            for (int i = 0; i < count && i < 20000; i++) {
                int off = base + b.getInt(offsetsAt + i * 4);
                if (off < 0 || off >= data.length) continue;
                try {
                    out.add(utf8 ? readUtf8(data, off) : readUtf16(b, off));
                } catch (RuntimeException ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static String readUtf8(byte[] d, int off) {
        int p = off;
        // skip char length (1 or 2 bytes)
        if ((d[p] & 0x80) != 0) p += 2; else p += 1;
        int len = d[p] & 0xFF;
        if ((len & 0x80) != 0) { len = ((len & 0x7F) << 8) | (d[p + 1] & 0xFF); p += 2; } else p += 1;
        return new String(d, p, len, StandardCharsets.UTF_8);
    }

    private static String readUtf16(ByteBuffer b, int off) {
        int len = b.getShort(off) & 0xFFFF;
        int p = off + 2;
        if ((len & 0x8000) != 0) { len = ((len & 0x7FFF) << 16) | (b.getShort(p) & 0xFFFF); p += 2; }
        char[] c = new char[len];
        for (int i = 0; i < len; i++) c[i] = (char) (b.getShort(p + i * 2) & 0xFFFF);
        return new String(c);
    }
}

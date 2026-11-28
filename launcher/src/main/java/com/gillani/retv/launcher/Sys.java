package com.gillani.retv.launcher;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.widget.Toast;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

/** Everything that talks to the TV system. All calls are safe: failures show a toast, never crash. */
final class Sys {
    static final String PKG = "com.gillani.retv.launcher";
    static final String CVTE_SETTINGS = "com.cvte.settings";
    static final String STOCK_LAUNCHER = "com.cvte.tv.launcher.space";
    static final String GRANT_HELP = "Needs a one-time permission. On the Mac run:\n"
            + "adb shell pm grant " + PKG + " android.permission.WRITE_SECURE_SETTINGS\n"
            + "adb shell appops set " + PKG + " WRITE_SETTINGS allow";

    private Sys() {}

    static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_LONG).show(); }

    static boolean start(Context c, Intent i) {
        try {
            if (!(c instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean openComponent(Context c, String pkg, String cls) {
        Intent i = new Intent();
        i.setComponent(new ComponentName(pkg, cls.startsWith(".") ? pkg + cls : cls));
        if (start(c, i)) return true;
        toast(c, "Not available on this TV");
        return false;
    }

    static boolean openCvte(Context c, String cls) { return openComponent(c, CVTE_SETTINGS, cls); }

    static boolean launchPkg(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i != null && start(c, i)) return true;
        return false;
    }

    static boolean installed(Context c, String pkg) {
        try { c.getPackageManager().getApplicationInfo(pkg, 0); return true; } catch (Exception e) { return false; }
    }

    /** Launchable apps (TV + phone style), one entry per package, sorted by name. */
    static List<ResolveInfo> apps(Context c) {
        PackageManager pm = c.getPackageManager();
        List<ResolveInfo> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
                String p = r.activityInfo.packageName;
                if (p.equals(PKG) || seen.contains(p)) continue;
                seen.add(p);
                out.add(r);
            }
        }
        Collections.sort(out, (a, b) -> a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
        return out;
    }

    /** Find an installed app by package names first, then by words in its label. */
    static String findApp(Context c, String[] pkgs, String[] words) {
        for (String p : pkgs) if (installed(c, p)) return p;
        PackageManager pm = c.getPackageManager();
        for (ResolveInfo r : apps(c)) {
            String l = r.loadLabel(pm).toString().toLowerCase(Locale.ROOT);
            for (String w : words) if (l.contains(w)) return r.activityInfo.packageName;
        }
        return null;
    }

    // ---------- TV inputs ----------

    /** Try Android's TV Input Framework. Returns false if this board doesn't use it. */
    static boolean openInput(Context c, String which) {
        String saved = c.getSharedPreferences("retv", 0).getString("input_" + which, null);
        if (saved != null) {
            try { if (start(c, Intent.parseUri(saved, 0))) return true; } catch (Exception ignored) {}
        }
        try {
            TvInputManager tim = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
            if (tim != null) {
                List<TvInputInfo> list = tim.getTvInputList();
                int hdmiIndex = 0;
                int wantHdmi = which.startsWith("HDMI") ? Integer.parseInt(which.substring(4)) : 0;
                for (TvInputInfo info : list) {
                    int type = info.getType();
                    boolean match = false;
                    if (which.equals("TV")) match = type == TvInputInfo.TYPE_TUNER;
                    else if (which.equals("AV")) match = type == TvInputInfo.TYPE_COMPOSITE || type == TvInputInfo.TYPE_COMPONENT;
                    else if (type == TvInputInfo.TYPE_HDMI) { hdmiIndex++; match = hdmiIndex == wantHdmi; }
                    if (match) {
                        Uri u = info.isPassthroughInput()
                                ? TvContract.buildChannelUriForPassthroughInput(info.getId())
                                : TvContract.buildChannelsUriForInput(info.getId());
                        if (start(c, new Intent(Intent.ACTION_VIEW, u))) return true;
                    }
                }
            }
        } catch (Exception ignored) {}
        // CVTE boards: the full-screen TV player plays the last input; SOURCE on the remote switches.
        Intent tv = new Intent(Intent.ACTION_MAIN);
        tv.setComponent(new ComponentName("com.cvte.tv.setting", "com.cvte.tv.setting.TvSettingActivity"));
        tv.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (start(c, tv)) return true;
        toast(c, "Press SOURCE on the remote to choose " + which);
        return false;
    }

    static String tifSummary(Context c) {
        try {
            TvInputManager tim = (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
            if (tim == null) return "No TV input service";
            List<TvInputInfo> list = tim.getTvInputList();
            if (list.isEmpty()) return "0 inputs (board uses its own system)";
            return list.size() + " inputs";
        } catch (Exception e) {
            return "Unavailable";
        }
    }

    // ---------- settings ----------

    static float globalFloat(Context c, String key, float def) {
        try { return Settings.Global.getFloat(c.getContentResolver(), key, def); } catch (Exception e) { return def; }
    }

    static int globalInt(Context c, String key, int def) {
        try { return Settings.Global.getInt(c.getContentResolver(), key, def); } catch (Exception e) { return def; }
    }

    static int systemInt(Context c, String key, int def) {
        try { return Settings.System.getInt(c.getContentResolver(), key, def); } catch (Exception e) { return def; }
    }

    static boolean putGlobal(Context c, String key, String value) {
        try {
            return Settings.Global.putString(c.getContentResolver(), key, value);
        } catch (Exception e) {
            toast(c, GRANT_HELP);
            return false;
        }
    }

    static boolean putSystem(Context c, String key, String value) {
        try {
            return Settings.System.putString(c.getContentResolver(), key, value);
        } catch (Exception e) {
            toast(c, GRANT_HELP);
            return false;
        }
    }

    static String prop(String key) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            return (String) sp.getMethod("get", String.class).invoke(null, key);
        } catch (Exception e) {
            return "";
        }
    }

    // ---------- memory / storage / network ----------

    static ActivityManager.MemoryInfo mem(Context c) {
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi;
    }

    static String mb(long bytes) { return (bytes / (1024 * 1024)) + " MB"; }

    static String gb(long bytes) { return String.format(Locale.US, "%.1f GB", bytes / 1073741824.0); }

    /** Closes background apps to free RAM. Returns MB freed. */
    static long cleanRam(Context c) {
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        long before = mem(c).availMem;
        for (ApplicationInfo ai : c.getPackageManager().getInstalledApplications(0)) {
            if (ai.packageName.equals(PKG)) continue;
            try { am.killBackgroundProcesses(ai.packageName); } catch (Exception ignored) {}
        }
        long after = mem(c).availMem;
        return Math.max(0, (after - before) / (1024 * 1024));
    }

    static String storage() {
        try {
            StatFs s = new StatFs(Environment.getDataDirectory().getPath());
            return gb(s.getAvailableBytes()) + " free of " + gb(s.getTotalBytes());
        } catch (Exception e) {
            return "Unknown";
        }
    }

    static String ip() {
        try {
            for (Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces(); en.hasMoreElements(); ) {
                NetworkInterface ni = en.nextElement();
                for (Enumeration<InetAddress> a = ni.getInetAddresses(); a.hasMoreElements(); ) {
                    InetAddress ad = a.nextElement();
                    if (!ad.isLoopbackAddress() && ad instanceof Inet4Address) return ad.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return "Not connected";
    }

    @SuppressWarnings("deprecation")
    static String networkLabel(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo n = cm.getActiveNetworkInfo();
            if (n == null || !n.isConnected()) return "Offline";
            if (n.getType() == ConnectivityManager.TYPE_ETHERNET) return "Ethernet";
            if (n.getType() == ConnectivityManager.TYPE_WIFI) {
                WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                String ssid = wm.getConnectionInfo().getSSID();
                if (ssid != null && !ssid.contains("unknown")) return "Wi-Fi " + ssid.replace("\"", "");
                return "Wi-Fi";
            }
            return "Online";
        } catch (Exception e) {
            return "Online";
        }
    }

    static String model() {
        String board = prop("ro.product.name");
        return Build.MANUFACTURER + " " + Build.MODEL + (board.isEmpty() ? "" : " (" + board + ")");
    }

    static void appDetails(Context c, String pkg) {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
        if (start(c, i)) return;
        if (launchPkg(c, "io.github.muntashirakon.AppManager")) return;
        toast(c, "Install App Manager (F-Droid) for full app controls");
    }

    static void uninstall(Context c, String pkg) {
        if (!start(c, new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg))))
            toast(c, "Uninstall not available. Use: adb uninstall " + pkg);
    }

    static void openStore(Context c) {
        if (launchPkg(c, "com.aurora.store")) return;
        // F-Droid handles market:// links: opens the Aurora Store page to install it.
        if (start(c, new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.aurora.store")))) return;
        if (launchPkg(c, "org.fdroid.fdroid")) { toast(c, "Search \"Aurora Store\" in F-Droid"); return; }
        toast(c, "Install F-Droid first, then Aurora Store");
    }
}

package com.gillani.tvdebugfinder;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    // ---- what counts as "interesting" ----
    private static final Pattern KEYWORDS = Pattern.compile(
            "develop|debug|adb|usb|factory|facmenu|fac_|\\.fac\\b|engineer|engmode|eng_mode|"
                    + "design|hidden|secret|maint|aging|burn|production|pmode|mmode|customer|"
                    + "remotedebug|test|devmode|superuser|toolbox",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TOP_PRIORITY = Pattern.compile(
            "adb|debug|develop|usb", Pattern.CASE_INSENSITIVE);
    /** Never offer these: they could wipe, reset or reflash the TV. */
    private static final Pattern DANGEROUS = Pattern.compile(
            "reset|clear|wipe|format|reboot|shutdown|power_?off|upgrade|update|recovery|ota|"
                    + "flash|erase|delete|uninstall|restore|master",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ACTION_LIKE = Pattern.compile("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+){2,}$");

    private static final int HEADER = 0, ACTION = 1, INFO = 2;

    static final class Item {
        final int kind;
        final String title;
        final String sub;
        final Runnable run;
        final boolean dim;

        Item(int kind, String title, String sub, Runnable run, boolean dim) {
            this.kind = kind;
            this.title = title;
            this.sub = sub;
            this.run = run;
            this.dim = dim;
        }
    }

    static final class Hit {
        String pkg, cls, label;
        boolean launchable, enabled;
        int score;
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Item> items = new ArrayList<>();
    private final List<Item> shown = new ArrayList<>();
    private ItemAdapter adapter;
    private TextView status;
    private EditText filter;
    private ListView list;

    private final List<Hit> hits = new ArrayList<>();
    private final List<Hit> everything = new ArrayList<>();
    private final List<String[]> actionHits = new ArrayList<>(); // {pkg, action, kind}
    private final List<String> propLines = new ArrayList<>();
    private boolean scanned = false;
    private boolean showAll = false;
    private volatile String report = "Still scanning, refresh in a few seconds.\n";
    private ServerSocket server;

    // ------------------------------------------------------------------ UI

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(32), dp(20), dp(32), dp(12));
        root.setBackgroundColor(Color.rgb(18, 22, 30));

        TextView title = new TextView(this);
        title.setText("TV Debug Finder");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(17);
        status.setTextColor(Color.rgb(255, 214, 102));
        status.setPadding(0, dp(6), 0, dp(6));
        root.addView(status);

        filter = new EditText(this);
        filter.setHint("Type to filter (e.g. adb, factory)…");
        filter.setSingleLine(true);
        filter.setTextColor(Color.WHITE);
        filter.setHintTextColor(Color.GRAY);
        filter.setTextSize(16);
        filter.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { applyFilter(); }
        });
        root.addView(filter);

        list = new ListView(this);
        list.setItemsCanFocus(false);
        list.setDividerHeight(dp(1));
        adapter = new ItemAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Item it = shown.get(pos);
            if (it.run != null) it.run.run();
        });
        root.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        list.requestFocus();

        rebuild();
        startServer();
        new Thread(this::scan, "scan").start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { if (server != null) server.close(); } catch (Exception ignored) {}
    }

    private void refreshStatus() {
        boolean adbOn = "1".equals(globalSetting("adb_enabled"));
        String ip = ipAddress();
        StringBuilder s = new StringBuilder();
        if (adbOn) {
            s.append("✅ ADB is ON!  On your Mac run:  adb connect ").append(ip).append(":5555");
        } else {
            s.append("ADB is OFF. Open the screens below one by one and look for a "
                    + "\"USB debugging\" / \"ADB\" switch.");
        }
        s.append("\nTV address: ").append(ip)
                .append("   •   Full report in a Mac browser: http://").append(ip).append(":8080");
        if (!scanned) s.append("\nScanning every app on the TV…");
        status.setText(s);
        status.setTextColor(adbOn ? Color.rgb(120, 230, 140) : Color.rgb(255, 214, 102));
    }

    private void rebuild() {
        items.clear();
        PackageManager pm = getPackageManager();

        header("1. TV details");
        info("Model", Build.MANUFACTURER + " " + Build.MODEL + "  (brand " + Build.BRAND + ")");
        info("Board / chip", Build.BOARD + " / " + Build.HARDWARE + " / " + Build.PRODUCT);
        info("Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")  build "
                + Build.DISPLAY);
        info("RAM", ramText());
        info("ADB switch now", "adb_enabled=" + globalSetting("adb_enabled")
                + "   developer_options=" + globalSetting("development_settings_enabled"));

        header("2. Quick tries: standard Developer options shortcuts");
        quickAction("Developer options (standard Android shortcut)",
                new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        quickAction("Developer options (old Settings shortcut)",
                new Intent("com.android.settings.APPLICATION_DEVELOPMENT_SETTINGS"));
        quickComponent("Android TV Settings → Developer options",
                "com.android.tv.settings", "com.android.tv.settings.system.development.DevelopmentActivity");
        quickComponent("Android Settings → Developer options (A)",
                "com.android.settings", "com.android.settings.Settings$DevelopmentSettingsDashboardActivity");
        quickComponent("Android Settings → Developer options (B)",
                "com.android.settings", "com.android.settings.Settings$DevelopmentSettingsActivity");
        quickComponent("Android Settings → Developer options (C)",
                "com.android.settings", "com.android.settings.DevelopmentSettings");
        quickComponent("CVTE Settings → Developer options (A)",
                "com.cvte.settings", "com.cvte.settings.Settings$DevelopmentSettingsDashboardActivity");
        quickComponent("CVTE Settings → Developer options (B)",
                "com.cvte.settings", "com.cvte.settings.Settings$DevelopmentSettingsActivity");
        quickAction("About this TV (tap Build number 7 times)",
                new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS));
        quickAction("Full Android Settings", new Intent(Settings.ACTION_SETTINGS));

        header("3. Try switching ADB on directly");
        action("Switch ADB on now", "Works only if this TV's firmware allows it. Safe to try.",
                this::tryDirectAdb, false);

        if (!scanned) {
            header("4. Hidden screens");
            info("Scanning…", "Looking through every app on the TV. This takes a few seconds.");
        } else {
            header("4. Hidden debug / factory screens found (" + hits.size() + ")");
            if (hits.isEmpty()) info("None found", "No screen names matched debug/factory words.");
            for (Hit h : hits) addHit(h, pm);

            header("5. Hidden signals found inside app files (" + actionHits.size() + ")");
            if (actionHits.isEmpty()) info("None found", "");
            for (String[] a : actionHits) addActionHit(a);

            header("6. Everything else");
            action(showAll ? "Hide the full list of every screen" :
                            "Show EVERY screen of every app, A to Z (" + everything.size() + ")",
                    "Use the filter box above to search it.", () -> {
                        showAll = !showAll;
                        rebuild();
                    }, false);
            if (showAll) for (Hit h : everything) addHit(h, pm);
        }

        header("Report");
        action("Save report to the memory card / TV storage",
                "Then send the file to Claude, or open http://" + ipAddress() + ":8080 on your Mac.",
                this::saveReport, false);

        applyFilter();
        refreshStatus();
    }

    private void addHit(Hit h, PackageManager pm) {
        String sub = h.pkg + "\n" + shortCls(h) + (h.launchable ? "" : "    🔒 private (may not open)")
                + (h.enabled ? "" : "    ⛔ disabled");
        action((h.label == null ? "" : h.label + "  ·  ") + simpleName(h.cls), sub,
                () -> launchComponent(h.pkg, h.cls), !h.launchable || !h.enabled);
    }

    private void addActionHit(String[] a) {
        final String pkg = a[0], act = a[1], kind = a[2];
        if ("screen".equals(kind)) {
            action("Open: " + act, "from " + pkg + "  ·  opens a screen",
                    () -> launchIntent(new Intent(act)), false);
        } else {
            action("Signal: " + act, "from " + pkg + "  ·  hidden system signal (asks first)",
                    () -> confirmBroadcast(pkg, act), true);
        }
    }

    private void header(String t) { items.add(new Item(HEADER, t, null, null, false)); }
    private void info(String t, String s) { items.add(new Item(INFO, t, s, null, false)); }
    private void action(String t, String s, Runnable r, boolean dim) {
        items.add(new Item(ACTION, t, s, r, dim));
    }

    private void quickAction(String label, Intent intent) {
        boolean exists = !getPackageManager().queryIntentActivities(intent, 0).isEmpty();
        action(label, exists ? "Found on this TV, press OK to open" : "Not present on this TV",
                () -> launchIntent(intent), !exists);
    }

    private void quickComponent(String label, String pkg, String cls) {
        boolean exists;
        try {
            getPackageManager().getActivityInfo(new android.content.ComponentName(pkg, cls), 0);
            exists = true;
        } catch (Exception e) {
            exists = false;
        }
        action(label, exists ? "Found on this TV, press OK to open" : "Not present on this TV",
                () -> launchComponent(pkg, cls), !exists);
    }

    private void applyFilter() {
        String q = filter == null ? "" : filter.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (Item it : items) {
            if (q.isEmpty() || it.kind == HEADER) { shown.add(it); continue; }
            String hay = (it.title + " " + (it.sub == null ? "" : it.sub)).toLowerCase(Locale.ROOT);
            if (hay.contains(q)) shown.add(it);
        }
        adapter.notifyDataSetChanged();
    }

    // ------------------------------------------------------------------ actions

    private void launchComponent(String pkg, String cls) {
        Intent i = new Intent();
        i.setClassName(pkg, cls);
        launchIntent(i);
    }

    private void launchIntent(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            toast("Opened. Look for \"USB debugging\" / \"ADB\". Press Back to return here.");
        } catch (SecurityException e) {
            toast("🔒 Locked: this screen is private to its app and can't be opened from outside.");
        } catch (ActivityNotFoundException e) {
            toast("Not on this TV.");
        } catch (Exception e) {
            toast("Couldn't open: " + e.getClass().getSimpleName());
        }
    }

    private void confirmBroadcast(String pkg, String act) {
        new AlertDialog.Builder(this)
                .setTitle("Send hidden signal?")
                .setMessage(act + "\n\nfrom " + pkg + "\n\nThis is an internal system signal. "
                        + "Anything that looks like reset/wipe/update has already been removed from "
                        + "this list, but only send it if you're OK with experimenting.")
                .setPositiveButton("Send", (d, w) -> {
                    try {
                        Intent i = new Intent(act);
                        i.setPackage(pkg);
                        sendBroadcast(i);
                        toast("Sent. Checking ADB in 2 seconds…");
                        ui.postDelayed(this::refreshStatus, 2000);
                    } catch (Exception e) {
                        toast("Blocked: " + e.getClass().getSimpleName());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void tryDirectAdb() {
        ContentResolver cr = getContentResolver();
        StringBuilder r = new StringBuilder();
        try {
            Settings.Global.putInt(cr, "development_settings_enabled", 1);
            Settings.Global.putInt(cr, "adb_enabled", 1);
            r.append("Switched on! ");
        } catch (SecurityException e) {
            r.append("The TV blocked it (needs a system permission). ");
        } catch (Exception e) {
            r.append("Failed: ").append(e.getClass().getSimpleName()).append(". ");
        }
        String sp = runShell("setprop service.adb.tcp.port 5555");
        if (!sp.trim().isEmpty()) r.append("(network port: blocked)");
        toast(r.toString().trim());
        rebuild();
    }

    private void saveReport() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
            return;
        }
        writeReportFiles();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == 7) writeReportFiles();
    }

    private void writeReportFiles() {
        Set<File> dirs = new LinkedHashSet<>();
        try {
            File dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (dl != null) dirs.add(dl);
        } catch (Exception ignored) {}
        try {
            File[] ext = getExternalFilesDirs(null);
            if (ext != null) for (File f : ext) if (f != null) dirs.add(f);
        } catch (Exception ignored) {}
        List<String> ok = new ArrayList<>();
        for (File d : dirs) {
            try {
                //noinspection ResultOfMethodCallIgnored
                d.mkdirs();
                File f = new File(d, "tv-debug-report.txt");
                try (FileOutputStream o = new FileOutputStream(f)) {
                    o.write(report.getBytes(StandardCharsets.UTF_8));
                }
                ok.add(f.getAbsolutePath());
            } catch (Exception ignored) {}
        }
        String msg = ok.isEmpty() ? "Couldn't save the file. Use http://" + ipAddress() + ":8080 instead."
                : "Saved to:\n" + android.text.TextUtils.join("\n", ok);
        new AlertDialog.Builder(this).setTitle("Report").setMessage(msg)
                .setPositiveButton("OK", null).show();
    }

    // ------------------------------------------------------------------ scanning

    private void scan() {
        PackageManager pm = getPackageManager();
        int discFlag = Build.VERSION.SDK_INT >= 24 ? PackageManager.MATCH_DISABLED_COMPONENTS : 0x200;
        List<PackageInfo> pkgs;
        try {
            pkgs = pm.getInstalledPackages(discFlag);
        } catch (Exception e) {
            pkgs = new ArrayList<>();
        }
        List<Hit> found = new ArrayList<>();
        List<Hit> all = new ArrayList<>();
        List<String[]> acts = new ArrayList<>();
        Set<String> seenActions = new HashSet<>();

        for (PackageInfo p : pkgs) {
            PackageInfo full;
            try {
                full = pm.getPackageInfo(p.packageName, PackageManager.GET_ACTIVITIES | discFlag);
            } catch (Exception e) {
                continue;
            }
            Set<String> clsNames = new HashSet<>();
            boolean pkgInteresting = KEYWORDS.matcher(p.packageName).find()
                    && !p.packageName.equals(getPackageName());
            if (full.activities != null) {
                for (ActivityInfo ai : full.activities) {
                    clsNames.add(ai.name);
                    Hit h = new Hit();
                    h.pkg = ai.packageName;
                    h.cls = ai.name;
                    h.enabled = ai.enabled && (ai.applicationInfo == null || ai.applicationInfo.enabled);
                    h.launchable = ai.exported && (ai.permission == null
                            || (Build.VERSION.SDK_INT < 23
                            || checkSelfPermission(ai.permission) == PackageManager.PERMISSION_GRANTED));
                    try {
                        CharSequence l = ai.loadLabel(pm);
                        h.label = l == null ? null : l.toString();
                    } catch (Exception ignored) {}
                    if (h.pkg.equals(getPackageName())) continue;
                    all.add(h);
                    boolean nameHit = KEYWORDS.matcher(ai.name).find();
                    if (nameHit || pkgInteresting) {
                        h.score = (h.launchable ? 100 : 0) + (h.enabled ? 20 : 0)
                                + (TOP_PRIORITY.matcher(ai.name).find() ? 40 : 0)
                                + (nameHit ? 10 : 0);
                        found.add(h);
                    }
                }
            }
            // Hidden action names inside the app's manifest
            if (p.applicationInfo != null && p.applicationInfo.sourceDir != null
                    && !p.packageName.equals(getPackageName())) {
                for (String s : ManifestStrings.read(p.applicationInfo.sourceDir)) {
                    if (s == null || s.length() > 120 || !ACTION_LIKE.matcher(s).matches()) continue;
                    if (clsNames.contains(s) || !KEYWORDS.matcher(s).find() || DANGEROUS.matcher(s).find())
                        continue;
                    String last = s.substring(s.lastIndexOf('.') + 1);
                    boolean looksAction = s.contains(".action.") || s.contains(".intent.")
                            || last.equals(last.toUpperCase(Locale.ROOT));
                    if (!looksAction || s.startsWith("android.permission") || s.contains(".permission."))
                        continue;
                    if (!seenActions.add(p.packageName + "|" + s)) continue;
                    Intent probe = new Intent(s);
                    boolean screen = !pm.queryIntentActivities(probe, 0).isEmpty();
                    probe.setPackage(p.packageName);
                    boolean receiver = !pm.queryBroadcastReceivers(probe, 0).isEmpty();
                    if (screen) acts.add(new String[]{p.packageName, s, "screen"});
                    else if (receiver) acts.add(new String[]{p.packageName, s, "signal"});
                }
            }
        }
        Collections.sort(found, (a, b) -> b.score != a.score ? b.score - a.score
                : (a.pkg + a.cls).compareToIgnoreCase(b.pkg + b.cls));
        Collections.sort(all, (a, b) -> (a.pkg + "/" + a.cls).compareToIgnoreCase(b.pkg + "/" + b.cls));
        Collections.sort(acts, (a, b) -> a[2].equals(b[2]) ? a[1].compareTo(b[1])
                : ("screen".equals(a[2]) ? -1 : 1));

        List<String> props = new ArrayList<>();
        for (String line : runShell("getprop").split("\n")) if (!line.trim().isEmpty()) props.add(line);

        String rep = buildReport(found, all, acts, props, pkgs.size());
        ui.post(() -> {
            hits.clear(); hits.addAll(found);
            everything.clear(); everything.addAll(all);
            actionHits.clear(); actionHits.addAll(acts);
            propLines.clear(); propLines.addAll(props);
            report = rep;
            scanned = true;
            rebuild();
        });
    }

    private String buildReport(List<Hit> found, List<Hit> all, List<String[]> acts,
                               List<String> props, int pkgCount) {
        StringBuilder r = new StringBuilder();
        r.append("TV DEBUG FINDER REPORT\n======================\n");
        r.append("Model: ").append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
                .append(" | brand ").append(Build.BRAND).append(" | device ").append(Build.DEVICE).append('\n');
        r.append("Board: ").append(Build.BOARD).append(" | hardware ").append(Build.HARDWARE)
                .append(" | product ").append(Build.PRODUCT).append('\n');
        r.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT)
                .append(") | display ").append(Build.DISPLAY).append('\n');
        r.append("Fingerprint: ").append(Build.FINGERPRINT).append('\n');
        r.append("RAM: ").append(ramText()).append('\n');
        r.append("IP: ").append(ipAddress()).append('\n');
        r.append("adb_enabled=").append(globalSetting("adb_enabled"))
                .append(" development_settings_enabled=").append(globalSetting("development_settings_enabled"))
                .append('\n');
        r.append("Packages: ").append(pkgCount).append(" | activities: ").append(all.size()).append("\n\n");

        r.append("== INTERESTING SCREENS (").append(found.size()).append(") ==\n");
        for (Hit h : found) r.append(h.launchable ? "[open]   " : "[locked] ")
                .append(h.enabled ? "" : "[disabled] ").append(h.pkg).append('/').append(h.cls)
                .append(h.label != null ? "  \"" + h.label + "\"" : "").append('\n');

        r.append("\n== HIDDEN ACTIONS (").append(acts.size()).append(") ==\n");
        for (String[] a : acts) r.append('[').append(a[2]).append("] ").append(a[0]).append("  ")
                .append(a[1]).append('\n');

        r.append("\n== SYSTEM PROPERTIES (debug/usb/adb/factory/build) ==\n");
        Pattern pp = Pattern.compile("adb|usb|debug|secure|factory|build|product|cvte|board|hardware|"
                + "platform|chip|vendor|tcp|config", Pattern.CASE_INSENSITIVE);
        for (String l : props) if (pp.matcher(l).find()) r.append(l).append('\n');

        r.append("\n== ALL SCREENS OF ALL APPS ==\n");
        String last = "";
        for (Hit h : all) {
            if (!h.pkg.equals(last)) { r.append('\n').append(h.pkg).append('\n'); last = h.pkg; }
            r.append("   ").append(h.launchable ? "" : "(private) ").append(h.cls).append('\n');
        }
        return r.toString();
    }

    // ------------------------------------------------------------------ helpers

    private void startServer() {
        new Thread(() -> {
            try {
                server = new ServerSocket(8080);
                while (!server.isClosed()) {
                    try (Socket s = server.accept()) {
                        BufferedReader in = new BufferedReader(
                                new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                        String line;
                        while ((line = in.readLine()) != null && !line.isEmpty()) { /* drain headers */ }
                        byte[] body = report.getBytes(StandardCharsets.UTF_8);
                        OutputStream o = s.getOutputStream();
                        o.write(("HTTP/1.1 200 OK\r\nContent-Type: text/plain; charset=utf-8\r\n"
                                + "Content-Length: " + body.length + "\r\nConnection: close\r\n\r\n")
                                .getBytes(StandardCharsets.UTF_8));
                        o.write(body);
                        o.flush();
                    } catch (Exception ignored) {}
                }
            } catch (Exception ignored) {}
        }, "report-server").start();
    }

    private String globalSetting(String key) {
        try {
            String v = Settings.Global.getString(getContentResolver(), key);
            return v == null ? "?" : v;
        } catch (Exception e) {
            return "?";
        }
    }

    private String ramText() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            return String.format(Locale.US, "%.1f GB total, %.1f GB free",
                    mi.totalMem / 1073741824.0, mi.availMem / 1073741824.0);
        } catch (Exception e) {
            return "?";
        }
    }

    private static String ipAddress() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) return a.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return "unknown";
    }

    private static String runShell(String cmd) {
        StringBuilder sb = new StringBuilder();
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"sh", "-c", cmd + " 2>&1"});
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String l;
                while ((l = r.readLine()) != null) sb.append(l).append('\n');
            }
            p.waitFor();
        } catch (Exception e) {
            sb.append("error: ").append(e.getMessage());
        }
        return sb.toString();
    }

    private static String simpleName(String cls) {
        int i = cls.lastIndexOf('.');
        return i >= 0 ? cls.substring(i + 1) : cls;
    }

    private static String shortCls(Hit h) {
        return h.cls.startsWith(h.pkg) ? h.cls.substring(h.pkg.length()) : h.cls;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ------------------------------------------------------------------ adapter

    private final class ItemAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int i) { return shown.get(i).kind == ACTION; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            Item it = shown.get(pos);
            TextView t = new TextView(MainActivity.this);
            t.setGravity(Gravity.CENTER_VERTICAL);
            if (it.kind == HEADER) {
                t.setText(it.title);
                t.setTextSize(20);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                t.setTextColor(Color.rgb(100, 181, 246));
                t.setPadding(dp(4), dp(18), dp(4), dp(6));
            } else {
                String body = it.title + (it.sub == null || it.sub.isEmpty() ? "" : "\n" + it.sub);
                t.setText(body);
                t.setTextSize(it.kind == ACTION ? 17 : 15);
                t.setTextColor(it.kind == INFO ? Color.LTGRAY
                        : (it.dim ? Color.rgb(150, 150, 150) : Color.WHITE));
                t.setPadding(dp(16), dp(10), dp(16), dp(10));
            }
            return t;
        }
    }
}

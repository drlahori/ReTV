package com.gillani.retvfinder;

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
import android.widget.Button;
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
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.FileInputStream;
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
    // Line-test / factory screens that freeze the TV (e.g. CvteAT "AT View").
    // Never auto-open these and keep them out of the prominent list.
    private static final Pattern TRAP = Pattern.compile(
            "com\\.cvte\\.factory\\.at|\\.factory\\.at\\.|\\.at\\.job\\.|CvteAT",
            Pattern.CASE_INSENSITIVE);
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

    // ---- auto-unlock flow ----
    static final class Step {
        final String name;
        final Intent intent;
        Step(String n, Intent i) { name = n; intent = i; }
    }
    private TextView errorBox;
    private final List<String> flowLog = new ArrayList<>();
    private List<Step> plan = new ArrayList<>();
    private int stepIdx = -1;
    private boolean running = false, waitingReturn = false;
    private String crashText = null;

    // ------------------------------------------------------------------ UI

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        installCrashCatcher();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(32), dp(20), dp(32), dp(12));
        root.setBackgroundColor(Color.rgb(18, 22, 30));

        TextView title = new TextView(this);
        title.setText("ReTV Finder");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(17);
        status.setTextColor(Color.rgb(255, 214, 102));
        status.setPadding(0, dp(6), 0, dp(6));
        root.addView(status);

        Button unlock = new Button(this);
        unlock.setText("🔓  Open USB Debugging (auto)");
        unlock.setTextSize(22);
        unlock.setAllCaps(false);
        unlock.setOnClickListener(v -> startAuto());
        root.addView(unlock, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        errorBox = new TextView(this);
        errorBox.setTextSize(15);
        errorBox.setTextColor(Color.WHITE);
        errorBox.setBackgroundColor(Color.rgb(150, 30, 30));
        errorBox.setPadding(dp(12), dp(8), dp(12), dp(8));
        errorBox.setVisibility(View.GONE);
        errorBox.setMaxLines(12);
        root.addView(errorBox);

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
        unlock.requestFocus();
        loadLastCrash();

        rebuild();
        startServer();
        new Thread(() -> {
            try {
                scan();
            } catch (Throwable t) {
                ui.post(() -> showError("Scan failed: " + t));
            }
        }, "scan").start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        if (running && waitingReturn) {
            waitingReturn = false;
            if (isAdbOn()) finishFlow(true);
            else askNext();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { if (server != null) server.close(); } catch (Exception ignored) {}
    }

    private void refreshStatus() {
        boolean adbOn = isAdbOn();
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
        action("🔑 Try CVTE RemoteDebug unlock  (try this first)",
                "Opens the CVTE RemoteDebug 'ValidateSystemData' screen and re-tries the direct ADB "
                        + "switch. On these CVTE boards this is the intended developer/ADB unlock.",
                this::tryRemoteDebugUnlock, false);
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
        String err = tryStart(i);
        if (err == null) toast("Opened. Look for \"USB debugging\" and turn it ON. Press Back to return.");
        else showError(err);
    }

    /** Returns null if the screen opened, otherwise a plain-English error. */
    private String tryStart(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String what = i.getComponent() != null ? i.getComponent().flattenToShortString() : String.valueOf(i.getAction());
        try {
            startActivity(i);
            return null;
        } catch (SecurityException e) {
            return "LOCKED: " + what + " is private to its app (SecurityException).";
        } catch (ActivityNotFoundException e) {
            return "NOT ON THIS TV: " + what;
        } catch (Exception e) {
            return "ERROR opening " + what + ": " + e;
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
        String r = directAdb();
        if (isAdbOn()) toast("✅ " + r);
        else showError("Switch ADB on directly: " + r);
        rebuild();
    }

    private void tryRemoteDebugUnlock() {
        String r = directAdb();
        if (isAdbOn()) { toast("✅ " + r); rebuild(); return; }
        String err = tryStart(comp("com.cvte.tv.remotedebug",
                "com.cvte.tv.remotedebug.ValidateSystemDataActivity"));
        if (err == null)
            toast("Opened RemoteDebug. Look for an ADB / developer unlock, then press Back.");
        else
            showError("Direct switch: " + r + "\nRemoteDebug: " + err);
    }

    private String directAdb() {
        ContentResolver cr = getContentResolver();
        String r;
        try {
            Settings.Global.putInt(cr, "development_settings_enabled", 1);
            Settings.Global.putInt(cr, "adb_enabled", 1);
            r = "switched on.";
        } catch (SecurityException e) {
            r = "BLOCKED by the TV (needs system permission WRITE_SECURE_SETTINGS).";
        } catch (Exception e) {
            r = "ERROR " + e;
        }
        String sp = runShell("setprop service.adb.tcp.port 5555").trim();
        if (!sp.isEmpty()) r += " Network port: blocked (" + firstLine(sp) + ").";
        return r;
    }

    // ------------------------------------------------------------------ auto-unlock flow

    private boolean isAdbOn() { return "1".equals(globalSetting("adb_enabled")); }

    private void startAuto() {
        if (isAdbOn()) { finishFlow(true); return; }
        if (!scanned) { showError("Still scanning the TV. Wait 5 seconds and press the button again."); return; }
        flowLog.clear();
        plan = buildPlan();
        stepIdx = -1;
        running = true;
        flow("Auto-unlock started. " + plan.size() + " screens to try.");
        flow("Step 0 · Switch ADB on directly → " + directAdb());
        if (isAdbOn()) { finishFlow(true); return; }
        nextStep();
    }

    private void nextStep() {
        while (true) {
            stepIdx++;
            if (stepIdx >= plan.size()) { finishFlow(false); return; }
            Step st = plan.get(stepIdx);
            String label = "Step " + (stepIdx + 1) + "/" + plan.size() + " · " + st.name;
            String err = tryStart(st.intent);
            if (err == null) {
                flow(label + " → opened");
                waitingReturn = true;
                toast("Look for \"USB debugging\" (or ADB) and turn it ON. Then press Back.");
                return;
            }
            flow(label + " → " + err);
        }
    }

    private void askNext() {
        Step st = plan.get(stepIdx);
        new AlertDialog.Builder(this)
                .setTitle("Step " + (stepIdx + 1) + " of " + plan.size())
                .setMessage("Did you see a \"USB debugging\" or \"ADB\" switch on that screen?\n\n" + st.name)
                .setPositiveButton("No, next screen", (d, w) -> { flow("  user: not there"); nextStep(); })
                .setNeutralButton("I turned it ON", (d, w) -> {
                    flow("  user: turned it on");
                    if (isAdbOn()) finishFlow(true);
                    else {
                        flow("  but adb_enabled still reads OFF on this TV");
                        finishFlow(false);
                    }
                })
                .setNegativeButton("Stop", (d, w) -> { flow("  user: stopped"); finishFlow(false); })
                .setCancelable(false)
                .show();
    }

    private void finishFlow(boolean ok) {
        running = false;
        waitingReturn = false;
        String ip = ipAddress();
        refreshStatus();
        if (ok) {
            flow("RESULT: ADB is ON ✅");
            errorBox.setVisibility(View.GONE);
            new AlertDialog.Builder(this).setTitle("✅ USB debugging is ON")
                    .setMessage("On your Mac, open Terminal and run:\n\nadb connect " + ip + ":5555\n\n"
                            + "Then tick \"Always allow\" on the TV popup.")
                    .setPositiveButton("OK", null).show();
        } else {
            flow("RESULT: not unlocked ❌");
            showError("Couldn't unlock automatically. Photo this box or open http://" + ip
                    + ":8080 on your Mac and send it to Claude.\n" + tail(flowLog, 10));
            new AlertDialog.Builder(this).setTitle("❌ Not unlocked yet")
                    .setMessage(tail(flowLog, 14) + "\n\nFull log: http://" + ip + ":8080 (or Save report).")
                    .setPositiveButton("OK", null).show();
        }
    }

    private List<Step> buildPlan() {
        List<Step> p = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        PackageManager pm = getPackageManager();
        Intent[] intents = {
                new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
                new Intent("com.android.settings.APPLICATION_DEVELOPMENT_SETTINGS"),
                comp("com.android.tv.settings", "com.android.tv.settings.system.development.DevelopmentActivity"),
                comp("com.android.settings", "com.android.settings.Settings$DevelopmentSettingsDashboardActivity"),
                comp("com.android.settings", "com.android.settings.Settings$DevelopmentSettingsActivity"),
                comp("com.android.settings", "com.android.settings.DevelopmentSettings"),
                comp("com.cvte.settings", "com.cvte.settings.Settings$DevelopmentSettingsDashboardActivity"),
                comp("com.cvte.settings", "com.cvte.settings.Settings$DevelopmentSettingsActivity"),
        };
        for (Intent i : intents) {
            if (pm.queryIntentActivities(i, 0).isEmpty()) {
                flow("skip (not on this TV): " + describe(i));
                continue;
            }
            if (seen.add(describe(i))) p.add(new Step("Developer options: " + describe(i), i));
        }
        int n = 0;
        for (Hit h : hits) {
            if (!h.launchable || !h.enabled) continue;
            if (TRAP.matcher(h.pkg + "/" + h.cls).find()) { flow("skip (freezes TV): " + h.pkg + "/" + shortCls(h)); continue; }
            Intent i = comp(h.pkg, h.cls);
            if (!seen.add(describe(i))) continue;
            p.add(new Step((h.label == null ? "" : h.label + " · ") + h.pkg + "/" + shortCls(h), i));
            if (++n >= 40) break;
        }
        for (String[] a : actionHits) {
            if (!"screen".equals(a[2])) continue;
            Intent i = new Intent(a[1]);
            if (seen.add(a[1])) p.add(new Step("Hidden action " + a[1], i));
        }
        return p;
    }

    private static Intent comp(String pkg, String cls) {
        Intent i = new Intent();
        i.setClassName(pkg, cls);
        return i;
    }

    private static String describe(Intent i) {
        return i.getComponent() != null ? i.getComponent().flattenToShortString() : String.valueOf(i.getAction());
    }

    private void flow(String line) {
        flowLog.add(line);
    }

    private void showError(String msg) {
        errorBox.setText("⚠  " + msg);
        errorBox.setVisibility(View.VISIBLE);
        flowLog.add("ERROR: " + msg);
    }

    private static String tail(List<String> l, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = Math.max(0, l.size() - n); i < l.size(); i++) b.append(l.get(i)).append('\n');
        return b.toString().trim();
    }

    private static String firstLine(String s) {
        int i = s.indexOf('\n');
        return i < 0 ? s : s.substring(0, i);
    }

    // ------------------------------------------------------------------ crash catcher

    private void installCrashCatcher() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                try (FileOutputStream o = new FileOutputStream(new File(getFilesDir(), "crash.txt"))) {
                    o.write(("ReTV Finder " + versionName() + " crashed on " + Build.MODEL + "\n" + sw)
                            .getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception ignored) {}
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    private void loadLastCrash() {
        File f = new File(getFilesDir(), "crash.txt");
        if (!f.exists()) return;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) Math.min(f.length(), 20000)];
            int n = in.read(b);
            crashText = new String(b, 0, Math.max(n, 0), StandardCharsets.UTF_8);
        } catch (Exception ignored) {}
        //noinspection ResultOfMethodCallIgnored
        f.renameTo(new File(getFilesDir(), "crash-old.txt"));
        if (crashText != null) showError("The app crashed last time. Send this to Claude:\n" + crashText);
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** Everything Claude needs: auto-unlock log, last crash, then the scan report. */
    private String fullReport() {
        StringBuilder b = new StringBuilder();
        b.append("ReTV Finder ").append(versionName()).append('\n');
        if (!flowLog.isEmpty()) {
            b.append("\n== AUTO-UNLOCK LOG ==\n");
            for (String l : new ArrayList<>(flowLog)) b.append(l).append('\n');
        }
        if (crashText != null) b.append("\n== LAST CRASH ==\n").append(crashText).append('\n');
        b.append('\n').append(report);
        return b.toString();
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
                File f = new File(d, "retv-report.txt");
                try (FileOutputStream o = new FileOutputStream(f)) {
                    o.write(fullReport().getBytes(StandardCharsets.UTF_8));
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
                    boolean trap = TRAP.matcher(h.pkg + "/" + ai.name).find();
                    if ((nameHit || pkgInteresting) && !trap) {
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
        r.append("ReTV FINDER REPORT\n==================\n");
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
                        byte[] body = fullReport().getBytes(StandardCharsets.UTF_8);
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

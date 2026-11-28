package com.gillani.retv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Samsung/TCL-style settings: colour-coded sections on the left, rows on the right. */
public class SettingsActivity extends Activity {

    interface Value { String get(); }
    interface Action { void run(int dir); } // dir: 0 = OK pressed, -1/+1 = left/right

    static final class Row {
        final String label; final Value value; final Action action;
        Row(String l, Value v, Action a) { label = l; value = v; action = a; }
    }

    static final class Section {
        final String name; final int color;
        Section(String n, int c) { name = n; color = c; }
    }

    private final Section[] sections = {
            new Section("Network & Internet", Ui.BLUE), new Section("Bluetooth", Ui.SKY),
            new Section("Picture & Display", Ui.RED), new Section("Sound", Ui.AMBER),
            new Section("Apps", Ui.PURPLE), new Section("Storage & RAM", Ui.GREEN),
            new Section("Date & Time", Ui.PINK), new Section("Language & Keyboard", Ui.INDIGO),
            new Section("Accessibility", Ui.TEAL), new Section("Developer", Ui.SLATE),
            new Section("About TV", Ui.GREY)};

    private LinearLayout menu, panel;
    private TextView panelTitle;
    private int current = -1;
    private final List<TextView> menuItems = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.background(this, getSharedPreferences("retv", 0).getBoolean("black_bg", false)));
        int pad = Ui.dp(this, 24);
        root.setPadding(pad, Ui.dp(this, 18), pad, Ui.dp(this, 18));
        setContentView(root);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.text(this, Ui.logo(), 26, Ui.TEXT, true));
        TextView st = Ui.text(this, "  Settings", 20, 0xFFC8CDDC, true);
        top.addView(st);
        root.addView(top);

        LinearLayout body = new LinearLayout(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, 0, 1);
        blp.topMargin = Ui.dp(this, 14);
        root.addView(body, blp);

        ScrollView menuScroll = new ScrollView(this);
        menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menuScroll.addView(menu);
        body.addView(menuScroll, new LinearLayout.LayoutParams(Ui.dp(this, 260), -1));
        for (int i = 0; i < sections.length; i++) menu.addView(menuItem(i));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackground(Ui.rounded(Ui.PANEL, Ui.dp(this, 18)));
        right.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, -1, 1);
        rlp.leftMargin = Ui.dp(this, 22);
        body.addView(right, rlp);
        panelTitle = Ui.text(this, "", 22, Ui.TEXT, true);
        right.addView(panelTitle);
        ScrollView ps = new ScrollView(this);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(0, Ui.dp(this, 10), 0, 0);
        ps.addView(panel);
        right.addView(ps, new LinearLayout.LayoutParams(-1, -1));

        int start = Math.max(0, Math.min(sections.length - 1, getIntent().getIntExtra("section", 0)));
        show(start);
        menuItems.get(start).requestFocus();
    }

    private TextView menuItem(int i) {
        Section s = sections[i];
        TextView t = Ui.text(this, s.name, 17, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        GradientDrawable dot = Ui.rounded(s.color, Ui.dp(this, 5));
        int sz = Ui.dp(this, 22);
        dot.setSize(sz, sz);
        t.setCompoundDrawables(null, null, null, null);
        dot.setBounds(0, 0, sz, sz);
        t.setCompoundDrawables(dot, null, null, null);
        t.setCompoundDrawablePadding(Ui.dp(this, 12));
        GradientDrawable bg = Ui.rounded(Color.TRANSPARENT, Ui.dp(this, 12));
        t.setBackground(bg);
        t.setFocusable(true);
        t.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? Color.WHITE : (i == current ? 0x33FFFFFF : Color.TRANSPARENT));
            t.setTextColor(has ? 0xFF14162A : Ui.TEXT);
            if (has) show(i);
        });
        t.setOnClickListener(v -> { if (panel.getChildCount() > 0) panel.getChildAt(0).requestFocus(); });
        t.setOnKeyListener((v, code, ev) -> {
            if (ev.getAction() == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_DPAD_RIGHT && panel.getChildCount() > 0) {
                panel.getChildAt(0).requestFocus();
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 4);
        t.setLayoutParams(lp);
        menuItems.add(t);
        return t;
    }

    private void show(int i) {
        if (i == current) return;
        int old = current;
        current = i;
        if (old >= 0 && !menuItems.get(old).hasFocus())
            ((GradientDrawable) menuItems.get(old).getBackground()).setColor(Color.TRANSPARENT);
        panelTitle.setText(sections[i].name);
        panel.removeAllViews();
        adjustables.clear();
        for (Row r : rows(i)) panel.addView(rowView(r, sections[i].color));
    }

    private void refresh() {
        int i = current;
        current = -1;
        show(i);
    }

    private View rowView(Row r, int color) {
        LinearLayout v = new LinearLayout(this);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(Ui.dp(this, 14), Ui.dp(this, 11), Ui.dp(this, 14), Ui.dp(this, 11));
        TextView l = Ui.text(this, r.label, 17, 0xFFDCE0EB, true);
        v.addView(l, new LinearLayout.LayoutParams(0, -2, 1));
        TextView val = Ui.text(this, r.value == null ? "" : r.value.get() + "  ›", 15, Ui.MUTED, true);
        v.addView(val);
        GradientDrawable bg = Ui.rounded(Color.TRANSPARENT, Ui.dp(this, 12));
        v.setBackground(bg);
        v.setFocusable(true);
        v.setOnFocusChangeListener((x, has) -> {
            bg.setColor(has ? color : Color.TRANSPARENT);
            l.setTextColor(has ? Color.WHITE : 0xFFDCE0EB);
            val.setTextColor(has ? Color.WHITE : Ui.MUTED);
        });
        Runnable update = () -> { if (r.value != null) val.setText(r.value.get() + "  ›"); };
        v.setOnClickListener(x -> { r.action.run(0); update.run(); });
        v.setOnKeyListener((x, code, ev) -> {
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                // left on a row: adjust if it's adjustable, otherwise go back to the menu
                if (r.value != null && adjustable(r)) { r.action.run(-1); update.run(); return true; }
                menuItems.get(current).requestFocus();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT && r.value != null && adjustable(r)) {
                r.action.run(1); update.run(); return true;
            }
            return false;
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = Ui.dp(this, 3);
        v.setLayoutParams(lp);
        return v;
    }

    private final List<Row> adjustables = new ArrayList<>();
    private boolean adjustable(Row r) { return adjustables.contains(r); }
    private Row adj(String l, Value v, Action a) { Row r = new Row(l, v, a); adjustables.add(r); return r; }
    private Row link(String l, String value, Runnable a) { return new Row(l, value == null ? null : () -> value, d -> a.run()); }

    // ------------------------------------------------------------------ sections

    private List<Row> rows(int i) {
        List<Row> r = new ArrayList<>();
        Context c = this;
        switch (i) {
            case 0: // Network
                r.add(link("Wi-Fi", Sys.networkLabel(c), () -> Sys.openCvte(c, ".Settings$WifiSettings")));
                r.add(link("Ethernet", null, () -> Sys.openCvte(c, ".Settings$WiredNetworkSettings")));
                r.add(link("Network settings", null, () -> Sys.openCvte(c, ".Settings$NetworkSettings")));
                r.add(link("IP address", Sys.ip(), () -> {}));
                break;
            case 1: // Bluetooth
                r.add(link("Bluetooth devices", null, () -> Sys.openCvte(c, ".Settings$BluetoothSettings")));
                break;
            case 2: // Picture & Display
                r.add(adj("Screen timeout", this::timeoutLabel, this::cycleTimeout));
                r.add(adj("Animation speed", this::animLabel, this::cycleAnim));
                r.add(adj("Font size", this::fontLabel, this::cycleFont));
                r.add(adj("Keep screen awake", () -> Sys.globalInt(c, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0) != 0 ? "ON" : "OFF",
                        d -> Sys.putGlobal(c, Settings.Global.STAY_ON_WHILE_PLUGGED_IN,
                                Sys.globalInt(c, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0) != 0 ? "0" : "7")));
                r.add(adj("Background", () -> getSharedPreferences("retv", 0).getBoolean("black_bg", false) ? "Black" : "ReTV gradient",
                        d -> { boolean bl = getSharedPreferences("retv", 0).getBoolean("black_bg", false);
                               getSharedPreferences("retv", 0).edit().putBoolean("black_bg", !bl).apply(); }));
                r.add(adj("Start on", () -> getSharedPreferences("retv", 0).getBoolean("boot_to_home", true) ? "ReTV home" : "TV / HDMI",
                        d -> { boolean h = getSharedPreferences("retv", 0).getBoolean("boot_to_home", true);
                               getSharedPreferences("retv", 0).edit().putBoolean("boot_to_home", !h).apply(); }));
                r.add(link("Boot video", bootLabel(), () -> Sys.toast(c,
                        "Change the boot video from the Mac (see the ReTV README on GitHub)")));
                r.add(link("Wallpaper (stock)", null, () -> Sys.openCvte(c, ".wallpaper.statical.activity.StaticalWpActivity")));
                break;
            case 3: // Sound
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                r.add(adj("Volume", () -> am.getStreamVolume(AudioManager.STREAM_MUSIC) + " / " + am.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                        d -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, d < 0 ? AudioManager.ADJUST_LOWER : AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)));
                r.add(link("Mute / unmute", null, () -> am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)));
                r.add(adj("Button sounds", () -> Sys.systemInt(c, Settings.System.SOUND_EFFECTS_ENABLED, 1) != 0 ? "ON" : "OFF",
                        d -> Sys.putSystem(c, Settings.System.SOUND_EFFECTS_ENABLED,
                                Sys.systemInt(c, Settings.System.SOUND_EFFECTS_ENABLED, 1) != 0 ? "0" : "1")));
                break;
            case 4: // Apps
                PackageManager pm = getPackageManager();
                for (ResolveInfo ri : Sys.apps(c)) {
                    String pkg = ri.activityInfo.packageName;
                    String name = ri.loadLabel(pm).toString();
                    r.add(link(name, version(pkg), () -> appMenu(pkg, name)));
                }
                break;
            case 5: // Storage & RAM
                r.add(link("Storage", Sys.storage(), () -> {}));
                r.add(link("RAM", Sys.mb(Sys.mem(c).availMem) + " free of " + Sys.mb(Sys.mem(c).totalMem), () -> {}));
                r.add(link("Clean RAM now", null, () -> { Sys.toast(c, "Freed " + Sys.cleanRam(c) + " MB"); refresh(); }));
                break;
            case 6: // Date & Time
                r.add(link("Date & time", null, () -> Sys.openCvte(c, ".Settings$DateSettings")));
                break;
            case 7: // Language & Keyboard
                r.add(link("Language", Locale.getDefault().getDisplayName(), () -> Sys.openCvte(c, ".Settings$LocaleSettings")));
                r.add(link("Keyboard", null, () -> Sys.openCvte(c, ".InputMethodLanguageActivity")));
                break;
            case 8: // Accessibility
                r.add(link("Accessibility", null, () -> Sys.openCvte(c, ".Settings$AccessibilitySettings")));
                break;
            case 9: // Developer
                r.add(new Row("ADB debugging", () -> Sys.globalInt(c, Settings.Global.ADB_ENABLED, 0) != 0 ? "ON" : "OFF", d -> toggleAdb()));
                r.add(adj("Animation speed", this::animLabel, this::cycleAnim));
                r.add(link("Permissions", hasSecure() ? "Granted" : "Not granted", () -> Sys.toast(c, Sys.GRANT_HELP)));
                r.add(link("Open ReTV Finder", null, () -> { if (!Sys.launchPkg(c, "com.gillani.retvfinder")) Sys.toast(c, "ReTV Finder not installed"); }));
                r.add(link("Stock Nobel settings", null, () -> Sys.openCvte(c, ".Settings")));
                break;
            case 10: // About
                r.add(link("Model", Sys.model(), () -> {}));
                r.add(link("Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")", () -> {}));
                r.add(link("Chip", Sys.prop("ro.product.device") + " / " + Build.HARDWARE, () -> {}));
                r.add(link("RAM", Sys.mb(Sys.mem(c).totalMem), () -> {}));
                r.add(link("IP address", Sys.ip(), () -> {}));
                r.add(link("TV inputs (TIF)", Sys.tifSummary(c), () -> {}));
                r.add(link("ReTV Launcher", "v" + version(getPackageName()), () -> {}));
                r.add(link("Device info (stock)", null, () -> Sys.openCvte(c, ".Settings$DeviceInfoSettings")));
                r.add(link("Back to stock home screen", null, () -> Sys.launchPkg(c, Sys.STOCK_LAUNCHER)));
                break;
        }
        return r;
    }

    // ------------------------------------------------------------------ helpers

    private String version(String pkg) {
        try { PackageInfo p = getPackageManager().getPackageInfo(pkg, 0); return p.versionName == null ? "" : p.versionName; }
        catch (Exception e) { return ""; }
    }

    private boolean hasSecure() {
        return checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED;
    }

    private static final int[] TIMEOUTS = {5 * 60000, 15 * 60000, 30 * 60000, 60 * 60000, Integer.MAX_VALUE};
    private static final String[] TIMEOUT_NAMES = {"5 min", "15 min", "30 min", "1 hour", "Never"};

    private String timeoutLabel() {
        int v = Sys.systemInt(this, Settings.System.SCREEN_OFF_TIMEOUT, 0);
        for (int k = 0; k < TIMEOUTS.length; k++) if (TIMEOUTS[k] == v) return TIMEOUT_NAMES[k];
        return v >= 24 * 3600000 ? "Never" : (v / 60000) + " min";
    }

    private void cycleTimeout(int d) {
        int v = Sys.systemInt(this, Settings.System.SCREEN_OFF_TIMEOUT, 0), idx = 0;
        for (int k = 0; k < TIMEOUTS.length; k++) if (TIMEOUTS[k] == v) idx = k;
        idx = (idx + (d < 0 ? -1 : 1) + TIMEOUTS.length) % TIMEOUTS.length;
        Sys.putSystem(this, Settings.System.SCREEN_OFF_TIMEOUT, String.valueOf(TIMEOUTS[idx]));
    }

    private static final float[] ANIMS = {1f, 0.5f, 0f};

    private String animLabel() {
        float a = Sys.globalFloat(this, Settings.Global.WINDOW_ANIMATION_SCALE, 1f);
        if (a == 0f) return "Off (fastest)";
        if (a == 1f) return "1x (normal)";
        return a + "x (faster)";
    }

    private void cycleAnim(int d) {
        float a = Sys.globalFloat(this, Settings.Global.WINDOW_ANIMATION_SCALE, 1f);
        int idx = 0;
        for (int k = 0; k < ANIMS.length; k++) if (ANIMS[k] == a) idx = k;
        idx = (idx + (d < 0 ? -1 : 1) + ANIMS.length) % ANIMS.length;
        String v = String.valueOf(ANIMS[idx]);
        if (Sys.putGlobal(this, Settings.Global.WINDOW_ANIMATION_SCALE, v)) {
            Sys.putGlobal(this, Settings.Global.TRANSITION_ANIMATION_SCALE, v);
            Sys.putGlobal(this, Settings.Global.ANIMATOR_DURATION_SCALE, v);
        }
    }

    private static final float[] FONTS = {0.85f, 1f, 1.15f, 1.3f};
    private static final String[] FONT_NAMES = {"Small", "Normal", "Large", "Huge"};

    private String fontLabel() {
        float f = getResources().getConfiguration().fontScale;
        for (int k = 0; k < FONTS.length; k++) if (Math.abs(FONTS[k] - f) < 0.01f) return FONT_NAMES[k];
        return f + "x";
    }

    private void cycleFont(int d) {
        float f = getResources().getConfiguration().fontScale;
        int idx = 1;
        for (int k = 0; k < FONTS.length; k++) if (Math.abs(FONTS[k] - f) < 0.01f) idx = k;
        idx = (idx + (d < 0 ? -1 : 1) + FONTS.length) % FONTS.length;
        if (Sys.putSystem(this, Settings.System.FONT_SCALE, String.valueOf(FONTS[idx])))
            Sys.toast(this, "Font: " + FONT_NAMES[idx] + " (applies when apps reopen)");
    }

    private String bootLabel() {
        String p = Sys.prop("persist.sys.bootvideo.path"), t = Sys.prop("persist.sys.bootvideo.time");
        String name = p.contains("retv") ? "ReTV intro" : "Stock";
        return name + (t.isEmpty() ? "" : " · " + t + "s");
    }

    private void toggleAdb() {
        boolean on = Sys.globalInt(this, Settings.Global.ADB_ENABLED, 0) != 0;
        if (!on) { Sys.putGlobal(this, Settings.Global.ADB_ENABLED, "1"); refresh(); return; }
        new AlertDialog.Builder(this)
                .setTitle("Turn ADB off?")
                .setMessage("The Mac will lose its connection to the TV. You can turn it back on here.")
                .setPositiveButton("Turn off", (dlg, w) -> { Sys.putGlobal(this, Settings.Global.ADB_ENABLED, "0"); refresh(); })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void appMenu(String pkg, String name) {
        String[] items = {"Open", "Close app (free RAM)", "App details", "Uninstall"};
        new AlertDialog.Builder(this)
                .setTitle(name)
                .setItems(items, (dlg, w) -> {
                    if (w == 0) { if (!Sys.launchPkg(this, pkg)) Sys.toast(this, "Can't open " + name); }
                    else if (w == 1) {
                        ((android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE)).killBackgroundProcesses(pkg);
                        Sys.toast(this, name + " closed");
                    }
                    else if (w == 2) Sys.appDetails(this, pkg);
                    else Sys.uninstall(this, pkg);
                })
                .show();
    }
}

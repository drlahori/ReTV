package com.gillani.retv.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/** ReTV home screen: Watch (inputs) / Apps / Quick settings. */
public class HomeActivity extends Activity {
    private FrameLayout root;
    private TextView net;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        root = new FrameLayout(this);
        setContentView(root);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        root.setBackground(Ui.background(this, getSharedPreferences("retv", 0).getBoolean("black_bg", false)));
        if (net != null) net.setText(Sys.networkLabel(this));
    }

    private void build() {
        int pad = Ui.dp(this, 28);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, Ui.dp(this, 20), pad, Ui.dp(this, 16));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // --- top bar ---
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.text(this, Ui.logo(), 26, Ui.TEXT, true));
        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        net = Ui.text(this, "", 13, Ui.MUTED, true);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
        nlp.rightMargin = Ui.dp(this, 18);
        top.addView(net, nlp);
        LinearLayout clockCol = new LinearLayout(this);
        clockCol.setOrientation(LinearLayout.VERTICAL);
        clockCol.setGravity(Gravity.END);
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(24);
        clock.setTextColor(Ui.TEXT);
        clock.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        clockCol.addView(clock);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEE d MMM");
        date.setFormat24Hour("EEE d MMM");
        date.setTextSize(12);
        date.setTextColor(Ui.MUTED);
        date.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        clockCol.addView(date);
        top.addView(clockCol);
        col.addView(top);

        // --- Watch ---
        col.addView(label("Watch"));
        LinearLayout watch = row();
        addTile(watch, Ui.tile(this, "TV", Ui.RED, "tv", null, 46), 1.4f, 130, v -> Sys.openInput(this, "TV"));
        addTile(watch, Ui.tile(this, "HDMI 1", Ui.BLUE, "hdmi", null, 46), 1.4f, 130, v -> Sys.openInput(this, "HDMI1"));
        addTile(watch, Ui.tile(this, "HDMI 2", Ui.GREEN, "hdmi", null, 46), 1.4f, 130, v -> Sys.openInput(this, "HDMI2"));
        addTile(watch, Ui.tile(this, "AV", Ui.AMBER, "hdmi", null, 46), 1.4f, 130, v -> Sys.openInput(this, "AV"));
        col.addView(watch);

        // --- Apps ---
        col.addView(label("Apps"));
        LinearLayout apps = row();
        String yt = Sys.findApp(this, new String[]{"com.google.android.youtube.tv", "com.google.android.youtube",
                "com.liskovsoft.smarttubetv.beta", "com.liskovsoft.smarttubetv"}, new String[]{"youtube", "smarttube"});
        String browser = Sys.findApp(this, new String[]{"com.seraphic.openinet.cvte"}, new String[]{"browser"});
        String files = Sys.findApp(this, new String[]{"com.rhmsoft.fm"}, new String[]{"file", "explorer"});
        addTile(apps, Ui.tile(this, "YouTube", Ui.YT, "play", null, 40), 1f, 100, v -> open(yt, "YouTube"));
        addTile(apps, Ui.tile(this, "Browser", Ui.BROWSER, "globe", null, 40), 1f, 100, v -> open(browser, "Browser"));
        addTile(apps, Ui.tile(this, "Files", Ui.FILES, "folder", null, 40), 1f, 100, v -> open(files, "File manager"));
        addTile(apps, Ui.tile(this, "Aurora Store", Ui.STORE, "store", null, 40), 1f, 100, v -> Sys.openStore(this));
        addTile(apps, Ui.tile(this, "All apps", Ui.PURPLE, "grid", null, 40), 1f, 100,
                v -> startActivity(new Intent(this, AllAppsActivity.class)));
        addTile(apps, Ui.tile(this, "Settings", Ui.SLATE, "gear", null, 40), 1f, 100, v -> settings(0));
        col.addView(apps);

        // --- Quick settings ---
        col.addView(label("Quick settings"));
        LinearLayout chips = new LinearLayout(this);
        chips.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), 0, Ui.dp(this, 6));
        chips.setClipChildren(false);
        chip(chips, "Wi-Fi", v -> Sys.openCvte(this, ".Settings$WifiSettings"));
        chip(chips, "Bluetooth", v -> Sys.openCvte(this, ".Settings$BluetoothSettings"));
        chip(chips, "Picture", v -> settings(2));
        chip(chips, "Sound", v -> settings(3));
        chip(chips, "Clean RAM", v -> Sys.toast(this, "Freed " + Sys.cleanRam(this) + " MB · "
                + Sys.mb(Sys.mem(this).availMem) + " free"));
        chip(chips, "Stock home", v -> Sys.launchPkg(this, Sys.STOCK_LAUNCHER));
        col.addView(chips);

        col.setClipChildren(false);
        root.setClipChildren(false);
        watch.getChildAt(0).requestFocus();
    }

    private void open(String pkg, String name) {
        if (pkg == null || !Sys.launchPkg(this, pkg)) Sys.toast(this, name + " is not installed");
    }

    private void settings(int section) {
        startActivity(new Intent(this, SettingsActivity.class).putExtra("section", section));
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, s, 14, Ui.MUTED, true);
        t.setPadding(Ui.dp(this, 4), Ui.dp(this, 16), 0, Ui.dp(this, 8));
        return t;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setClipChildren(false);
        r.setClipToPadding(false);
        r.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        return r;
    }

    private void addTile(LinearLayout row, View tile, float weight, int heightDp, View.OnClickListener l) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, heightDp), weight);
        lp.rightMargin = Ui.dp(this, 16);
        tile.setOnClickListener(l);
        row.addView(tile, lp);
    }

    private void chip(LinearLayout row, String s, View.OnClickListener l) {
        TextView t = Ui.text(this, s, 14, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 18), Ui.dp(this, 8), Ui.dp(this, 18), Ui.dp(this, 8));
        Ui.focusable(t, Ui.CHIP, Ui.dp(this, 20));
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.dp(this, 12);
        row.addView(t, lp);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) return true; // home screen: nothing behind it
        return super.onKeyDown(keyCode, event);
    }

    @SuppressWarnings("unused")
    private static Drawable none() { return null; }
}

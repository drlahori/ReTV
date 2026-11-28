package com.gillani.retv.launcher;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/**
 * ReTV premium home (Android TV "immersive list" pattern):
 * the background glow, title and description follow whatever the remote is on.
 */
public class HomeActivity extends Activity {
    private FrameLayout root;
    private GradientDrawable glow;
    private int glowColor = 0xFF1E3A5F;
    private ValueAnimator glowAnim;
    private TextView kicker, title, desc, net;
    private Ui.IconView heroIcon;
    private FrameLayout heroIconBox;

    /** One thing on the home screen. */
    private static final class Item {
        final String kicker, title, desc, icon; final int accent; final Runnable open;
        Item(String k, String t, String d, String i, int a, Runnable o) { kicker = k; title = t; desc = d; icon = i; accent = a; open = o; }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.PREMIUM_BG);
        setContentView(root);

        // Soft colour glow in the top-right that changes with focus.
        View glowView = new View(this);
        glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientCenter(0.78f, 0.18f);
        glow.setGradientRadius(getResources().getDisplayMetrics().widthPixels * 0.62f);
        glow.setColors(new int[]{glowColor, Ui.PREMIUM_BG});
        glowView.setBackground(glow);
        root.addView(glowView, new FrameLayout.LayoutParams(-1, -1));

        // Bottom fade so the rows sit on solid black.
        View fade = new View(this);
        fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0xCC09090C, 0xFF09090C}));
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(-1, -1);
        root.addView(fade, flp);

        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (net != null) net.setText(Sys.networkLabel(this));
    }

    private void build() {
        int side = Ui.dp(this, 48), top = Ui.dp(this, 27);   // TV safe area
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(side, top, side, Ui.dp(this, 22));
        col.setClipChildren(false);
        col.setClipToPadding(false);
        root.setClipChildren(false);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // --- top bar ---
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(Ui.text(this, Ui.logo(), 24, Ui.TEXT, true));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        net = Ui.text(this, "", 13, Ui.MUTED, true);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.rightMargin = Ui.dp(this, 18);
        bar.addView(net, nl);
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(22);
        clock.setTextColor(Ui.TEXT);
        clock.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(clock);
        col.addView(bar);

        // --- hero (follows focus) ---
        FrameLayout hero = new FrameLayout(this);
        LinearLayout heroText = new LinearLayout(this);
        heroText.setOrientation(LinearLayout.VERTICAL);
        kicker = Ui.text(this, "", 13, 0xFFB8C4D9, true);
        kicker.setLetterSpacing(0.12f);
        title = Ui.text(this, "", 44, Color.WHITE, true);
        desc = Ui.text(this, "", 16, 0xFFD5D9E4, false);
        desc.setSingleLine(false);
        desc.setMaxLines(2);
        desc.setLineSpacing(0, 1.15f);
        heroText.addView(kicker);
        heroText.addView(title);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(Ui.dp(this, 460), -2);
        dl.topMargin = Ui.dp(this, 4);
        heroText.addView(desc, dl);
        FrameLayout.LayoutParams htl = new FrameLayout.LayoutParams(-2, -2, Gravity.START | Gravity.CENTER_VERTICAL);
        hero.addView(heroText, htl);
        heroIconBox = new FrameLayout(this);
        heroIcon = new Ui.IconView(this, "play");
        heroIcon.setAlpha(0.92f);
        heroIconBox.addView(heroIcon, new FrameLayout.LayoutParams(-1, -1));
        int ic = Ui.dp(this, 150);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(ic, ic, Gravity.END | Gravity.CENTER_VERTICAL);
        il.rightMargin = Ui.dp(this, 90);
        hero.addView(heroIconBox, il);
        col.addView(hero, new LinearLayout.LayoutParams(-1, 0, 1));

        // --- items ---
        String yt = Sys.findApp(this, new String[]{"com.google.android.youtube.tv", "com.google.android.youtube",
                "com.liskovsoft.smarttubetv.beta", "com.liskovsoft.smarttubetv"}, new String[]{"youtube", "smarttube"});
        String browser = Sys.findApp(this, new String[]{"com.seraphic.openinet.cvte"}, new String[]{"browser"});
        String files = Sys.findApp(this, new String[]{"com.rhmsoft.fm"}, new String[]{"file", "explorer"});

        Item[] apps = {
                new Item("APP", "YouTube", "Videos, music and live streams.", "play", 0xFFB91C1C, () -> open(yt, "YouTube")),
                new Item("APP", "Browser", "Search and browse the web.", "globe", 0xFF1D4ED8, () -> open(browser, "Browser")),
                new Item("APP", "Files", "USB drives, SD card and downloads.", "folder", 0xFFA16207, () -> open(files, "File manager")),
                new Item("STORE", "Aurora Store", "Install apps from Google Play. No account needed.", "store", 0xFF047857, () -> Sys.openStore(this)),
                new Item("LIBRARY", "All apps", "Everything installed on this TV.", "grid", 0xFF6D28D9,
                        () -> startActivity(new Intent(this, AllAppsActivity.class))),
                new Item("SYSTEM", "Settings", "Picture, sound, network, apps and more.", "gear", 0xFF475569,
                        () -> startActivity(new Intent(this, SettingsActivity.class)))};
        Item[] watch = {
                new Item("LIVE TV", "TV", "Antenna and cable channels. Press SOURCE to switch input.", "tv", 0xFF9F1239, () -> Sys.openInput(this, "TV")),
                new Item("INPUT", "HDMI 1", "Opens the TV player. Press SOURCE to switch input.", "hdmi", 0xFF1E40AF, () -> Sys.openInput(this, "HDMI1")),
                new Item("INPUT", "HDMI 2", "Opens the TV player. Press SOURCE to switch input.", "hdmi", 0xFF0F766E, () -> Sys.openInput(this, "HDMI2")),
                new Item("INPUT", "AV", "Opens the TV player. Press SOURCE to switch input.", "hdmi", 0xFFB45309, () -> Sys.openInput(this, "AV"))};

        col.addView(label("Apps"));
        LinearLayout appRow = row();
        for (Item it : apps) appRow.addView(card(it, 104), weighted(1));
        col.addView(appRow);

        col.addView(label("Watch"));
        LinearLayout watchRow = row();
        for (Item it : watch) watchRow.addView(pill(it), weighted(1));
        col.addView(watchRow);

        View first = appRow.getChildAt(0);
        first.requestFocus();
        show(apps[0], false);
    }

    // ---------------------------------------------------------------- views

    private View card(Item it, int heightDp) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setMinimumHeight(Ui.dp(this, heightDp));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Ui.mix(it.accent, Ui.CARD, 0.55f), Ui.CARD});
        bg.setCornerRadius(Ui.dp(this, 14));
        c.setBackground(bg);
        Ui.IconView iv = new Ui.IconView(this, it.icon);
        c.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 38)));
        TextView t = Ui.text(this, it.title, 14, Color.WHITE, true);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = Ui.dp(this, 8);
        c.addView(t, tl);
        wire(c, bg, it);
        return c;
    }

    private View pill(Item it) {
        LinearLayout p = new LinearLayout(this);
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 12), 0);
        p.setMinimumHeight(Ui.dp(this, 54));
        GradientDrawable bg = Ui.rounded(Ui.CARD, Ui.dp(this, 12));
        p.setBackground(bg);
        Ui.IconView iv = new Ui.IconView(this, it.icon);
        iv.setAlpha(0.85f);
        p.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));
        TextView t = Ui.text(this, it.title, 16, Color.WHITE, true);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.leftMargin = Ui.dp(this, 14);
        p.addView(t, tl);
        wire(p, bg, it);
        return p;
    }

    private void wire(View v, GradientDrawable bg, Item it) {
        v.setFocusable(true);
        v.setClickable(true);
        int stroke = Ui.dp(this, 3);
        v.setOnFocusChangeListener((view, has) -> {
            bg.setStroke(has ? stroke : 0, Color.WHITE);
            view.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f).setDuration(140).start();
            view.setElevation(has ? Ui.dp(this, 10) : 0);
            if (has) show(it, true);
        });
        v.setOnClickListener(view -> it.open.run());
    }

    private void show(Item it, boolean animate) {
        kicker.setText(it.kicker);
        title.setText(it.title);
        desc.setText(it.desc);
        heroIconBox.removeAllViews();
        heroIcon = new Ui.IconView(this, it.icon);
        heroIcon.setAlpha(0f);
        heroIconBox.addView(heroIcon, new FrameLayout.LayoutParams(-1, -1));
        heroIcon.animate().alpha(0.92f).setDuration(animate ? 220 : 0).start();
        int target = it.accent;
        if (glowAnim != null) glowAnim.cancel();
        if (!animate) { glowColor = target; glow.setColors(new int[]{glowColor, Ui.PREMIUM_BG}); return; }
        int from = glowColor;
        glowAnim = ValueAnimator.ofObject(new ArgbEvaluator(), from, target);
        glowAnim.setDuration(320);
        glowAnim.addUpdateListener(a -> {
            glowColor = (int) a.getAnimatedValue();
            glow.setColors(new int[]{glowColor, Ui.PREMIUM_BG});
        });
        glowAnim.start();
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, s, 15, 0xFFE5E8EF, true);
        t.setPadding(Ui.dp(this, 2), Ui.dp(this, 14), 0, Ui.dp(this, 8));
        return t;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setClipChildren(false);
        r.setClipToPadding(false);
        return r;
    }

    private LinearLayout.LayoutParams weighted(float w) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, w);
        lp.rightMargin = Ui.dp(this, 20);
        return lp;
    }

    private void open(String pkg, String name) {
        if (pkg == null || !Sys.launchPkg(this, pkg)) Sys.toast(this, name + " is not installed");
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) return true; // home screen: nothing behind it
        return super.onKeyDown(keyCode, event);
    }
}

package com.gillani.retv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * ReTV home, Google TV layout: tabs, a big backdrop + title for whatever is focused,
 * a "Top picks" row (TV inputs + suggestions apps publish) and every app as a round icon.
 */
public class HomeActivity extends Activity {
    private View colorLayer;
    private ImageView backdrop;
    private TextView kicker, title, desc, picksLabel;
    private LinearLayout picksRow, appsRow;
    private String backdropKey = "";
    private List<Picks.Pick> allPicks = new ArrayList<>();
    private String picksForPkg = null;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.PREMIUM_BG);
        setContentView(root);

        colorLayer = new View(this);
        root.addView(colorLayer, new FrameLayout.LayoutParams(-1, -1));
        backdrop = new ImageView(this);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));

        View left = new View(this);
        left.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xF209090C, 0xB309090C, 0x0009090C}));
        root.addView(left, new FrameLayout.LayoutParams(-1, -1));
        View bottom = new View(this);
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x0009090C, 0x0009090C, 0xD909090C, 0xFA09090C}));
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -1));

        root.addView(buildContent(), new FrameLayout.LayoutParams(-1, -1));
        CvteTv.connect(this); // ready the TV input service so HDMI/TV switch instantly
        setColor(0xFF1E3A5F);
    }

    @Override
    protected void onResume() {
        super.onResume();
        fillApps();
        Picks.load(this, list -> { allPicks = list; fillPicks(picksForPkg); });
    }

    // ---------------------------------------------------------------- layout

    private View buildContent() {
        int side = Ui.dp(this, 48);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(side, Ui.dp(this, 24), 0, Ui.dp(this, 18));
        col.setClipChildren(false);
        col.setClipToPadding(false);

        // top bar: tabs + clock
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, 0, side, 0);
        bar.addView(Ui.text(this, Ui.logo(), 22, Ui.TEXT, true));
        View gap = new View(this);
        bar.addView(gap, new LinearLayout.LayoutParams(Ui.dp(this, 24), 1));
        bar.addView(tab("For you", true, null));
        bar.addView(tab("Live", false, v -> Sys.openInput(this, "HDMI1")));
        bar.addView(tab("Apps", false, v -> startActivity(new Intent(this, AllAppsActivity.class))));
        bar.addView(tab("Settings", false, v -> startActivity(new Intent(this, SettingsActivity.class))));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextSize(20);
        clock.setTextColor(Ui.TEXT);
        clock.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(clock);
        col.addView(bar);

        // hero text (bottom-aligned in the free space)
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.BOTTOM);
        kicker = Ui.text(this, "", 13, 0xFFC9D1E0, true);
        kicker.setLetterSpacing(0.08f);
        title = Ui.text(this, "", 36, Color.WHITE, true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        desc = Ui.text(this, "", 15, 0xFFD5D9E4, false);
        desc.setSingleLine(false);
        desc.setMaxLines(2);
        desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hero.addView(kicker);
        hero.addView(title, new LinearLayout.LayoutParams(Ui.dp(this, 620), -2));
        hero.addView(desc, new LinearLayout.LayoutParams(Ui.dp(this, 560), -2));
        col.addView(hero, new LinearLayout.LayoutParams(-1, 0, 1));

        picksLabel = label("Top picks for you");
        col.addView(picksLabel);
        picksRow = scrollRow(col, 112);
        col.addView(label("Your apps"));
        appsRow = scrollRow(col, 90);
        return col;
    }

    private TextView tab(String s, boolean selected, View.OnClickListener l) {
        TextView t = Ui.text(this, s, 15, selected ? 0xFF111318 : 0xFFD7DBE5, true);
        t.setPadding(Ui.dp(this, 16), Ui.dp(this, 7), Ui.dp(this, 16), Ui.dp(this, 7));
        GradientDrawable bg = Ui.rounded(selected ? 0xFFEDEFF4 : Color.TRANSPARENT, Ui.dp(this, 18));
        t.setBackground(bg);
        t.setFocusable(true);
        t.setOnFocusChangeListener((v, has) -> {
            if (!selected) {
                bg.setColor(has ? 0x33FFFFFF : Color.TRANSPARENT);
            } else bg.setStroke(has ? Ui.dp(this, 2) : 0, Ui.CYAN);
        });
        if (l != null) t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.dp(this, 6);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, s, 14, 0xFFE5E8EF, true);
        t.setPadding(Ui.dp(this, 2), Ui.dp(this, 14), 0, Ui.dp(this, 8));
        return t;
    }

    private LinearLayout scrollRow(LinearLayout parent, int heightDp) {
        HorizontalScrollView sv = new HorizontalScrollView(this);
        sv.setHorizontalScrollBarEnabled(false);
        sv.setClipChildren(false);
        sv.setClipToPadding(false);
        sv.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 48), Ui.dp(this, 6));
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        sv.addView(row);
        parent.addView(sv, new LinearLayout.LayoutParams(-1, Ui.dp(this, heightDp + 12)));
        return row;
    }

    // ---------------------------------------------------------------- rows

    private final java.util.Set<String> installed = new java.util.HashSet<>();

    private void fillApps() {
        appsRow.removeAllViews();
        installed.clear();
        PackageManager pm = getPackageManager();
        for (ResolveInfo ri : Sys.apps(this)) {
            String pkg = ri.activityInfo.packageName;
            installed.add(pkg);
            String name = ri.loadLabel(pm).toString();
            Drawable icon = ri.loadIcon(pm);
            Drawable banner = null;
            try { banner = ri.activityInfo.loadBanner(pm); } catch (Exception ignored) {}
            if (banner == null) try { banner = pm.getApplicationBanner(pkg); } catch (Exception ignored) {}
            int accent = dominant(icon);
            View card = appCard(name, icon, banner, accent);
            int dark = Ui.mix(accent, 0xFF000000, 0.75f);
            focusRing(card, (GradientDrawable) card.getBackground(), 1.10f, () -> showApp(pkg, name, dark));
            card.setOnClickListener(v -> { if (!Sys.launchPkg(this, pkg)) Sys.toast(this, "Can't open " + name); });
            card.setOnLongClickListener(v -> { appMenu(pkg, name); return true; });
            card.setOnKeyListener((v, code, ev) -> {
                if (ev.getAction() == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_MENU) { appMenu(pkg, name); return true; }
                return false;
            });
            appsRow.addView(card, appParams());
        }
        // ReTV Settings at the end
        View gear = appCard("Settings", null, null, 0xFF475569);
        focusRing(gear, (GradientDrawable) gear.getBackground(), 1.10f,
                () -> showInfo("SYSTEM", "Settings", "Picture, sound, network, apps and more.", 0xFF334155));
        gear.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        appsRow.addView(gear, appParams());

        if (getCurrentFocus() == null && appsRow.getChildCount() > 0) {
            View first = picksRow.getChildCount() > 0 ? picksRow.getChildAt(0) : appsRow.getChildAt(0);
            first.requestFocus();
        }
    }

    /** 16:9 app card: the app's own TV banner edge-to-edge, or its icon on a colour card. */
    private View appCard(String name, Drawable icon, Drawable banner, int accent) {
        FrameLayout card = new FrameLayout(this);
        float r = Ui.dp(this, 10);
        GradientDrawable bg;
        if (banner != null) {
            bg = Ui.rounded(0xFF22252E, r);
            card.setBackground(bg);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(banner);
            iv.setScaleType(ImageView.ScaleType.FIT_XY);
            card.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        } else {
            bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{Ui.mix(accent, 0xFF22252E, 0.55f), 0xFF1A1C23});
            bg.setCornerRadius(r);
            card.setBackground(bg);
            LinearLayout in = new LinearLayout(this);
            in.setGravity(Gravity.CENTER_VERTICAL);
            in.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 10), 0);
            if (icon != null) {
                ImageView iv = new ImageView(this);
                iv.setImageDrawable(icon);
                in.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
            } else {
                in.addView(new Ui.IconView(this, "gear"), new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34)));
            }
            TextView t = Ui.text(this, name, 13, Color.WHITE, true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1);
            tl.leftMargin = Ui.dp(this, 10);
            in.addView(t, tl);
            card.addView(in, new FrameLayout.LayoutParams(-1, -1));
        }
        card.setClipToOutline(true);
        return card;
    }

    private LinearLayout.LayoutParams appParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 150), Ui.dp(this, 84));
        lp.rightMargin = Ui.dp(this, 16);
        return lp;
    }

    /** Inputs first, then suggestions (all apps, or only the focused app's if it has any). */
    private void fillPicks(String onlyPkg) {
        View focused = getCurrentFocus();
        boolean focusInPicks = focused != null && focused.getParent() == picksRow;
        picksRow.removeAllViews();
        String[][] inputs = {{"Live TV", "TV", "tv"}, {"HDMI 1", "HDMI1", "hdmi"}, {"HDMI 2", "HDMI2", "hdmi"}, {"AV", "AV", "hdmi"}};
        int[] colors = {0xFF7F1D1D, 0xFF1E3A8A, 0xFF115E59, 0xFF78350F};
        for (int i = 0; i < inputs.length; i++) {
            String[] in = inputs[i];
            int col = colors[i];
            boolean live = i == 0;
            FrameLayout card = new FrameLayout(this);
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{col, 0xFF15171D});
            bg.setCornerRadius(Ui.dp(this, 10));
            card.setBackground(bg);
            Ui.IconView iv = new Ui.IconView(this, in[2]);
            card.addView(iv, new FrameLayout.LayoutParams(Ui.dp(this, 42), Ui.dp(this, 42), Gravity.CENTER));
            TextView t = Ui.text(this, in[0], 13, Color.WHITE, true);
            FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
            tl.setMargins(Ui.dp(this, 10), 0, 0, Ui.dp(this, 8));
            card.addView(t, tl);
            String which = in[1], name = in[0];
            focusRing(card, bg, 1.08f, () -> showInfo(live ? "LIVE TV" : "INPUT", name,
                    "Opens full screen. Press SOURCE on the remote to switch input.", col));
            card.setOnClickListener(v -> Sys.openInput(this, which));
            picksRow.addView(card, cardParams());
        }
        int shown = 0;
        PackageManager pm = getPackageManager();
        for (Picks.Pick p : allPicks) {
            if (!wanted(p)) continue;
            if (onlyPkg != null && !onlyPkg.equals(p.pkg)) continue;
            if (shown++ >= 20) break;
            FrameLayout card = new FrameLayout(this);
            GradientDrawable bg = Ui.rounded(0xFF22252E, Ui.dp(this, 10));
            card.setBackground(bg);
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setClipToOutline(true);
            card.setClipToOutline(true);
            card.addView(img, new FrameLayout.LayoutParams(-1, -1));
            Picks.image(this, p.poster, 360, img::setImageBitmap);
            String appName = appLabel(pm, p.pkg);
            focusRing(card, bg, 1.08f, () -> showPick(p, appName));
            card.setOnClickListener(v -> {
                try { startActivity(Intent.parseUri(p.intentUri, Intent.URI_INTENT_SCHEME)); }
                catch (Exception e) { Sys.toast(this, "Can't open this"); }
            });
            picksRow.addView(card, cardParams());
        }
        picksLabel.setText(onlyPkg != null && shown > 0 ? "From " + appLabel(pm, onlyPkg) : "Top picks for you");
        if (focusInPicks || getCurrentFocus() == null) picksRow.getChildAt(0).requestFocus();
    }

    /** Only suggestions from apps you actually have on the home screen (no factory promo channels). */
    private boolean wanted(Picks.Pick p) {
        if (p.pkg == null || !installed.contains(p.pkg)) return false;
        return !(p.pkg.startsWith("com.cvte.") || p.pkg.startsWith("com.stark.") || p.pkg.startsWith("com.hisilicon."));
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 178), Ui.dp(this, 100));
        lp.rightMargin = Ui.dp(this, 16);
        return lp;
    }

    // ---------------------------------------------------------------- focus → hero

    interface OnFocus { void run(); }

    private void focusRing(View v, GradientDrawable bg, float scale, OnFocus onFocus) {
        v.setFocusable(true);
        v.setClickable(true);
        int stroke = Ui.dp(this, 3);
        v.setOnFocusChangeListener((view, has) -> {
            bg.setStroke(has ? stroke : 0, Color.WHITE);
            view.animate().scaleX(has ? scale : 1f).scaleY(has ? scale : 1f).setDuration(140).start();
            view.setElevation(has ? Ui.dp(this, 10) : 0);
            if (has) onFocus.run();
        });
    }

    private void showApp(String pkg, String name, int accent) {
        boolean hasOwn = false;
        for (Picks.Pick p : allPicks) if (pkg.equals(p.pkg) && wanted(p)) { hasOwn = true; break; }
        showInfo("APP", name, hasOwn ? "Press OK to open. Its suggestions are in the row above." : "Press OK to open.  MENU for options.", accent);
        String want = hasOwn ? pkg : null;
        if ((want == null && picksForPkg != null) || (want != null && !want.equals(picksForPkg))) {
            picksForPkg = want;
            fillPicks(want);
        }
    }

    private void showInfo(String k, String t, String d, int color) {
        kicker.setText(k);
        title.setText(t);
        desc.setText(d);
        backdropKey = "";
        backdrop.animate().cancel();
        backdrop.animate().alpha(0f).setDuration(200).start();
        setColor(color);
    }

    private void showPick(Picks.Pick p, String appName) {
        kicker.setText(appName.toUpperCase());
        title.setText(p.title);
        desc.setText(p.desc == null ? "" : p.desc);
        String key = p.poster == null ? "" : p.poster;
        backdropKey = key;
        Picks.image(this, p.poster, 960, bmp -> {
            if (!key.equals(backdropKey)) return; // focus moved on
            backdrop.setImageBitmap(bmp);
            backdrop.setScaleX(1f);
            backdrop.setScaleY(1f);
            backdrop.setAlpha(0f);
            backdrop.animate().alpha(1f).setDuration(300).withEndAction(() ->
                    backdrop.animate().scaleX(1.08f).scaleY(1.08f).setDuration(20000).start()).start();
        });
    }

    private void setColor(int c) {
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setGradientCenter(0.75f, 0.25f);
        g.setGradientRadius(getResources().getDisplayMetrics().widthPixels * 0.7f);
        g.setColors(new int[]{c, Ui.PREMIUM_BG});
        colorLayer.setBackground(g);
    }

    // ---------------------------------------------------------------- helpers

    private String appLabel(PackageManager pm, String pkg) {
        if (pkg == null) return "";
        try { return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) { return pkg; }
    }

    /** Average colour of an icon (8x8 sample). */
    private static int dominant(Drawable d) {
        try {
            Bitmap b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, 8, 8);
            d.draw(c);
            long r = 0, g = 0, bl = 0, n = 0;
            for (int x = 0; x < 8; x++) for (int y = 0; y < 8; y++) {
                int p = b.getPixel(x, y);
                if (Color.alpha(p) < 128) continue;
                int mx = Math.max(Color.red(p), Math.max(Color.green(p), Color.blue(p)));
                int mn = Math.min(Color.red(p), Math.min(Color.green(p), Color.blue(p)));
                int w = 1 + (mx - mn) / 16; // favour saturated pixels over white/black
                r += Color.red(p) * w; g += Color.green(p) * w; bl += Color.blue(p) * w; n += w;
            }
            b.recycle();
            if (n == 0) return 0xFF334155;
            return Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n));
        } catch (Exception e) {
            return 0xFF334155;
        }
    }

    private void appMenu(String pkg, String name) {
        String[] items = {"Open", "Close app (free RAM)", "App details", "Uninstall"};
        new AlertDialog.Builder(this)
                .setTitle(name)
                .setItems(items, (dlg, w) -> {
                    if (w == 0) Sys.launchPkg(this, pkg);
                    else if (w == 1) {
                        ((android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE)).killBackgroundProcesses(pkg);
                        Sys.toast(this, name + " closed");
                    } else if (w == 2) Sys.appDetails(this, pkg);
                    else Sys.uninstall(this, pkg);
                })
                .show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) return true; // home screen: nothing behind it
        return super.onKeyDown(keyCode, event);
    }
}

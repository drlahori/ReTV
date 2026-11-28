package com.gillani.retv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Every installed app as a colourful tile. OK = open, MENU or long-press = options. */
public class AllAppsActivity extends Activity {
    private static final int[] COLORS = {Ui.RED, Ui.BLUE, Ui.GREEN, Ui.AMBER, Ui.PURPLE, Ui.SKY, Ui.PINK, Ui.INDIGO, Ui.TEAL, Ui.SLATE};
    private static final int PER_ROW = 6;
    private LinearLayout grid;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.background(this, getSharedPreferences("retv", 0).getBoolean("black_bg", false)));
        int pad = Ui.dp(this, 28);
        root.setPadding(pad, Ui.dp(this, 20), pad, Ui.dp(this, 10));
        setContentView(root);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.text(this, Ui.logo(), 26, Ui.TEXT, true));
        top.addView(Ui.text(this, "  All apps", 20, 0xFFC8CDDC, true));
        View sp = new View(this);
        top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(Ui.text(this, "MENU = options", 13, Ui.MUTED, true));
        root.addView(top);

        ScrollView scroll = new ScrollView(this);
        scroll.setClipChildren(false);
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14));
        grid.setClipChildren(false);
        scroll.addView(grid);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
    }

    @Override
    protected void onResume() {
        super.onResume();
        fill(); // refresh after installs/uninstalls
    }

    private void fill() {
        grid.removeAllViews();
        PackageManager pm = getPackageManager();
        List<ResolveInfo> apps = Sys.apps(this);
        LinearLayout row = null;
        for (int i = 0; i < apps.size(); i++) {
            if (i % PER_ROW == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, Ui.dp(this, 110));
                rl.bottomMargin = Ui.dp(this, 16);
                grid.addView(row, rl);
            }
            ResolveInfo ri = apps.get(i);
            String pkg = ri.activityInfo.packageName;
            String name = ri.loadLabel(pm).toString();
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setGravity(Gravity.CENTER);
            Ui.focusable(t, Ui.mix(COLORS[Math.abs(pkg.hashCode()) % COLORS.length], Ui.CARD, 0.35f), Ui.dp(this, 14));
            ImageView iv = new ImageView(this);
            try { iv.setImageDrawable(ri.loadIcon(pm)); } catch (Exception ignored) {}
            t.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
            TextView tv = Ui.text(this, name, 14, 0xFFFFFFFF, true);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), 0);
            t.addView(tv, new LinearLayout.LayoutParams(-1, -2));
            t.setOnClickListener(v -> { if (!Sys.launchPkg(this, pkg)) Sys.toast(this, "Can't open " + name); });
            t.setOnLongClickListener(v -> { menu(pkg, name); return true; });
            t.setOnKeyListener((v, code, ev) -> {
                if (ev.getAction() == KeyEvent.ACTION_DOWN && code == KeyEvent.KEYCODE_MENU) { menu(pkg, name); return true; }
                return false;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.rightMargin = Ui.dp(this, 14);
            row.addView(t, lp);
        }
        // pad last row so tiles keep the same size
        if (row != null) {
            for (int k = apps.size() % PER_ROW; k != 0 && k < PER_ROW; k++) {
                View empty = new View(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
                lp.rightMargin = Ui.dp(this, 14);
                row.addView(empty, lp);
            }
        }
        if (grid.getChildCount() > 0) ((LinearLayout) grid.getChildAt(0)).getChildAt(0).requestFocus();
    }

    private void menu(String pkg, String name) {
        String[] items = {"Open", "Close app (free RAM)", "App details", "Uninstall"};
        new AlertDialog.Builder(this)
                .setTitle(name)
                .setItems(items, (d, w) -> {
                    if (w == 0) Sys.launchPkg(this, pkg);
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

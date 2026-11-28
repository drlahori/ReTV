package com.gillani.retv.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared look for ReTV (style B: colourful tiles, bold text). */
final class Ui {
    static final int BG = 0xFF121628;
    static final int BG_GLOW = 0xFF3C1E6E;
    static final int PANEL = 0xFF16181F;
    static final int CHIP = 0xFF1E2129;
    static final int PREMIUM_BG = 0xFF09090C;
    static final int CARD = 0xFF1A1C23;
    static final int CYAN = 0xFF22D3EE;
    static final int VIOLET = 0xFF8B5CF6;
    static final int TEXT = 0xFFF0F0F5;
    static final int MUTED = 0xFF969EB4;

    static final int RED = 0xFFEF4444, BLUE = 0xFF3B82F6, GREEN = 0xFF10B981, AMBER = 0xFFF59E0B,
            YT = 0xFFDC2626, BROWSER = 0xFF2563EB, FILES = 0xFFEAB308, STORE = 0xFF10B981,
            PURPLE = 0xFFA855F7, SLATE = 0xFF64748B, SKY = 0xFF0EA5E9, PINK = 0xFFEC4899,
            INDIGO = 0xFF6366F1, TEAL = 0xFF14B8A6, GREY = 0xFF94A3B8;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static Drawable background(Context c, boolean black) {
        if (black) return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF000000, 0xFF000000});
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setColors(new int[]{0xFF14263A, PREMIUM_BG});
        g.setGradientCenter(0.85f, 0.0f);
        g.setGradientRadius(c.getResources().getDisplayMetrics().widthPixels * 0.55f);
        return g;
    }

    /** Blend colour a over b (t = amount of a). */
    static int mix(int a, int b, float t) {
        int r = (int) (Color.red(a) * t + Color.red(b) * (1 - t));
        int g = (int) (Color.green(a) * t + Color.green(b) * (1 - t));
        int bl = (int) (Color.blue(a) * t + Color.blue(b) * (1 - t));
        return Color.rgb(r, g, bl);
    }

    static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setSingleLine(true);
        return t;
    }

    static CharSequence logo() {
        SpannableString s = new SpannableString("ReTV");
        s.setSpan(new ForegroundColorSpan(TEXT), 0, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new ForegroundColorSpan(CYAN), 2, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    /** Focus look: white border + slight zoom, like the preview. */
    static void focusable(View v, int fillColor, float radiusPx) {
        Context c = v.getContext();
        GradientDrawable bg = rounded(fillColor, radiusPx);
        v.setBackground(bg);
        v.setFocusable(true);
        v.setClickable(true);
        int stroke = dp(c, 3);
        v.setOnFocusChangeListener((view, has) -> {
            bg.setStroke(has ? stroke : 0, Color.WHITE);
            view.animate().scaleX(has ? 1.07f : 1f).scaleY(has ? 1.07f : 1f).setDuration(120).start();
            if (has) view.setElevation(dp(c, 8)); else view.setElevation(0);
        });
    }

    /** Big coloured tile with a drawn icon (or app icon) and bold label. */
    static LinearLayout tile(Context c, String label, int color, String icon, Drawable appIcon, float iconDp) {
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        focusable(t, color, dp(c, 14));
        if (appIcon != null && icon == null) {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(appIcon);
            t.addView(iv, new LinearLayout.LayoutParams(dp(c, iconDp), dp(c, iconDp)));
        } else {
            t.addView(new IconView(c, icon), new LinearLayout.LayoutParams(dp(c, iconDp), dp(c, iconDp)));
        }
        TextView tv = text(c, label, 15, Color.WHITE, true);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = dp(c, 6);
        t.addView(tv, lp);
        return t;
    }

    /** Simple white line icons drawn in code (no image files = tiny APK). */
    static final class IconView extends View {
        private final String kind;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);

        IconView(Context c, String kind) {
            super(c);
            this.kind = kind == null ? "" : kind;
            fill.setColor(Color.WHITE);
            line.setColor(Color.WHITE);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2, r = Math.min(w, h) / 2;
            line.setStrokeWidth(r * 0.12f);
            Path p = new Path();
            switch (kind) {
                case "play":
                    p.moveTo(cx - r * .45f, cy - r * .6f); p.lineTo(cx - r * .45f, cy + r * .6f); p.lineTo(cx + r * .6f, cy); p.close();
                    cv.drawPath(p, fill); break;
                case "globe":
                    cv.drawCircle(cx, cy, r * .7f, line);
                    cv.drawOval(new RectF(cx - r * .3f, cy - r * .7f, cx + r * .3f, cy + r * .7f), line);
                    cv.drawLine(cx - r * .7f, cy, cx + r * .7f, cy, line); break;
                case "folder":
                    cv.drawRoundRect(new RectF(cx - r * .7f, cy - r * .4f, cx + r * .7f, cy + r * .55f), r * .1f, r * .1f, fill);
                    cv.drawRoundRect(new RectF(cx - r * .7f, cy - r * .6f, cx - r * .1f, cy - r * .3f), r * .08f, r * .08f, fill); break;
                case "store":
                    cv.drawRoundRect(new RectF(cx - r * .6f, cy - r * .3f, cx + r * .6f, cy + r * .65f), r * .1f, r * .1f, fill);
                    cv.drawArc(new RectF(cx - r * .3f, cy - r * .75f, cx + r * .3f, cy - r * .05f), 180, 180, false, line); break;
                case "gear":
                    for (int a = 0; a < 360; a += 45) {
                        double rad = Math.toRadians(a);
                        cv.drawCircle(cx + (float) Math.cos(rad) * r * .6f, cy + (float) Math.sin(rad) * r * .6f, r * .16f, fill);
                    }
                    cv.drawCircle(cx, cy, r * .5f, fill); break;
                case "grid":
                    for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
                        float x = cx - r * .55f + i * r * .6f, y = cy - r * .55f + j * r * .6f;
                        cv.drawRoundRect(new RectF(x, y, x + r * .5f, y + r * .5f), r * .08f, r * .08f, fill);
                    }
                    break;
                case "hdmi":
                    p.moveTo(cx - r * .7f, cy - r * .3f); p.lineTo(cx + r * .7f, cy - r * .3f);
                    p.lineTo(cx + r * .5f, cy + r * .3f); p.lineTo(cx - r * .5f, cy + r * .3f); p.close();
                    cv.drawPath(p, line); break;
                case "tv":
                    cv.drawRoundRect(new RectF(cx - r * .7f, cy - r * .45f, cx + r * .7f, cy + r * .4f), r * .1f, r * .1f, line);
                    cv.drawLine(cx - r * .3f, cy + r * .65f, cx + r * .3f, cy + r * .65f, line); break;
                default:
                    cv.drawCircle(cx, cy, r * .5f, fill);
            }
        }
    }
}

package com.gillani.retv.launcher;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Black full-screen "TV screen" that sits behind the CVTE TV player.
 * The player is see-through where there's no picture, so without this you'd see the home screen.
 * Back from the TV player lands here and we return straight home.
 */
public class TvHostActivity extends Activity {
    private boolean launched;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String name = getIntent().getStringExtra("name");
        if (name == null) name = "TV";
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setBackgroundColor(Color.BLACK);
        TextView t = Ui.text(this, name, 30, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        col.addView(t);
        TextView s = Ui.text(this, "No signal? Check the cable, or press SOURCE on the remote to switch input.", 16, 0xFF9AA0B0, false);
        s.setGravity(Gravity.CENTER);
        s.setPadding(0, Ui.dp(this, 10), 0, 0);
        col.addView(s);
        setContentView(col);
        if (b != null) launched = b.getBoolean("launched");
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("launched", launched);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (launched) { finish(); return; } // came back from the TV player → home
        launched = true;
        String which = getIntent().getStringExtra("which");
        // Switch to the exact input (like the stock launcher), go full screen, open the TV player.
        CvteTv.switchTo(this, which == null ? "HDMI1" : which, ok -> {
            if (!ok) Sys.toast(this, "Couldn't switch input here: press SOURCE on the remote");
        });
    }
}

package com.gillani.retv.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Switches TV inputs the same way the CVTE stock launcher does:
 *   ITvApiManager (service com.cvte.tv.api.TV_API_SERVICE)
 *     -> getTVApiSystemInputSource().eventSystemInputSourceSetInputSource(id)
 *     -> getTVApiScreenWindow().eventScreenWindowSetFull()
 *   then start the TV player (MAIN + TV_HOME, extra isLauncherGoToTv=true).
 * The API classes come from the board's shared library "cn.cvte.tv.api" (see manifest), used via reflection
 * so ReTV still runs on TVs without it.
 */
final class CvteTv {
    private static final String TAG = "ReTV-CvteTv";
    private static Object manager, sourceApi, windowApi;
    private static boolean binding;
    private static final List<Runnable> waiting = new ArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    static String lastInfo = "not connected";

    static final class Input {
        int id; String name, category;
        @Override public String toString() { return name + " [" + category + " #" + id + "]"; }
    }

    private CvteTv() {}

    /** Connect early (call from Home) so switching is instant later. */
    static void connect(Context c) {
        if (manager != null || binding) return;
        binding = true;
        try {
            Intent i = new Intent("com.cvte.tv.api.TV_API_SERVICE");
            i.setPackage("com.cvte.tv.api.impl");
            boolean ok = c.getApplicationContext().bindService(i, new ServiceConnection() {
                @Override public void onServiceConnected(ComponentName n, IBinder b) {
                    try {
                        Class<?> stub = Class.forName("com.cvte.tv.api.aidl.ITvApiManager$Stub");
                        manager = stub.getMethod("asInterface", IBinder.class).invoke(null, b);
                        sourceApi = call(manager, "getTVApiSystemInputSource");
                        windowApi = call(manager, "getTVApiScreenWindow");
                        lastInfo = "connected";
                    } catch (Throwable t) {
                        lastInfo = "api error: " + t;
                        Log.w(TAG, "connect", t);
                    }
                    binding = false;
                    List<Runnable> run = new ArrayList<>(waiting);
                    waiting.clear();
                    for (Runnable r : run) r.run();
                }
                @Override public void onServiceDisconnected(ComponentName n) {
                    manager = sourceApi = windowApi = null;
                    lastInfo = "disconnected";
                }
            }, Context.BIND_AUTO_CREATE);
            if (!ok) { binding = false; lastInfo = "service not found"; }
        } catch (Throwable t) {
            binding = false;
            lastInfo = "bind error: " + t;
        }
    }

    static boolean ready() { return sourceApi != null; }

    /** The board's input list (TV, HDMI 1, HDMI 2, AV ...). Empty if unavailable. */
    static List<Input> inputs() {
        List<Input> out = new ArrayList<>();
        try {
            Object list = call(sourceApi, "eventSystemInputSourceGetList");
            if (list instanceof List) {
                for (Object e : (List<?>) list) {
                    Input in = new Input();
                    in.id = field(e, "id") instanceof Integer ? (Integer) field(e, "id") : -1;
                    Object nm = field(e, "name");
                    in.name = nm == null ? "" : nm.toString();
                    Object cat = field(e, "category");
                    in.category = cat == null ? "" : cat.toString();
                    out.add(in);
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "inputs", t);
        }
        return out;
    }

    /** Pick the board input for one of our tiles: "TV", "HDMI1", "HDMI2", "AV". */
    static Input find(String which) {
        List<Input> list = inputs();
        int wantHdmi = which.startsWith("HDMI") ? Integer.parseInt(which.substring(4)) : 0;
        int hdmiSeen = 0;
        for (Input in : list) {
            String c = in.category.toUpperCase(Locale.ROOT);
            String n = in.name.toUpperCase(Locale.ROOT);
            if (which.equals("TV")) {
                if (c.contains("ATV") || c.endsWith("_TV") || c.contains("DTV") || c.contains("DVB") || c.contains("ATSC")
                        || c.contains("DTMB") || c.contains("ISDB") || n.equals("TV") || n.startsWith("ATV")) return in;
            } else if (which.equals("AV")) {
                if (c.endsWith("_AV") || c.contains("CVBS") || n.startsWith("AV")) return in;
            } else if (c.contains("HDMI") || n.startsWith("HDMI")) {
                hdmiSeen++;
                if (hdmiSeen == wantHdmi) return in;
            }
        }
        return null;
    }

    /** Switch input + full screen, then open the TV player. done(true) if the switch call worked. */
    static void switchTo(Context c, String which, SwitchDone done) {
        Runnable job = () -> {
            boolean ok = false;
            String info;
            Input in = ready() ? find(which) : null;
            if (in != null) {
                try {
                    Method set = sourceApi.getClass().getMethod("eventSystemInputSourceSetInputSource", int.class);
                    set.setAccessible(true);
                    set.invoke(sourceApi, in.id);
                    if (windowApi != null) call(windowApi, "eventScreenWindowSetFull");
                    ok = true;
                    info = "switched to " + in;
                } catch (Throwable t) {
                    info = "switch error: " + t;
                }
            } else {
                info = ready() ? "no input matches " + which : lastInfo;
            }
            lastInfo = info;
            Log.i(TAG, info);
            openPlayer(c);
            boolean fok = ok;
            MAIN.post(() -> done.done(fok));
        };
        if (ready()) job.run();
        else {
            waiting.add(job);
            connect(c);
            if (!binding) { // could not bind at all
                waiting.remove(job);
                job.run();
            } else {
                MAIN.postDelayed(() -> { if (waiting.remove(job)) job.run(); }, 2500); // don't wait forever
            }
        }
    }

    interface SwitchDone { void done(boolean ok); }

    /** Exactly what the stock launcher does after switching. */
    static void openPlayer(Context c) {
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory("android.intent.category.TV_HOME");
        Bundle b = new Bundle();
        b.putBoolean("isLauncherGoToTv", true);
        i.putExtras(b);
        i.setComponent(new ComponentName("com.cvte.tv.setting", "com.cvte.tv.setting.TvSettingActivity"));
        Sys.start(c, i);
    }

    static String describe() {
        if (!ready()) return lastInfo;
        List<Input> l = inputs();
        if (l.isEmpty()) return "connected, 0 inputs";
        StringBuilder sb = new StringBuilder();
        for (Input in : l) { if (sb.length() > 0) sb.append(", "); sb.append(in.name.isEmpty() ? in.category : in.name); }
        return sb.toString();
    }

    private static Object call(Object target, String method) throws Exception {
        if (target == null) return null;
        Method m = target.getClass().getMethod(method);
        m.setAccessible(true); // AIDL proxy classes are private
        return m.invoke(target);
    }

    private static Object field(Object o, String name) {
        try {
            Field f = o.getClass().getField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (Throwable t) {
            return null;
        }
    }
}

package com.deflight.comfort;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;

/**
 * Basic Seat Comfort's settings: the heat and cooling temperatures and levels (Low, Medium, High),
 * the passenger seat, tests, and the outside temperature now (published by the service).
 * Saved at once, and read by the service at each start. NEMESIS only: files/settings.properties;
 * a test is a word in files/request (heat, cool, off) and the service writes files/status.txt.
 * With HMG-API: the same keys in HMG-API's saved values for the mod (Route), "request" and
 * "status" and "outside_f" included, through hmgapid (Daemon), off the UI thread.
 *
 * Looks like DeFlight's other Gen5W apps (Button Mapper, Light Studio): the car's day or night
 * colours, the cyan of the app-menu tiles, light titles and rounded cards.
 */
public final class Settings extends Activity {
    int BG_TOP, BG_BOTTOM, CARD, CARD_EDGE, ACCENT, ACCENT_PRESSED, ON_ACCENT, TEXT, TEXT_2, TEXT_3,
        CHIP, PRESS, HEAT, COOL;

    void palette(boolean night) {
        if (night) {
            BG_TOP = 0xFF0E121A; BG_BOTTOM = 0xFF06080C;
            CARD = 0xFF161C27; CARD_EDGE = 0xFF263042;
            ACCENT = 0xFF35C9DC; ACCENT_PRESSED = 0xFF5FDCEB; ON_ACCENT = 0xFF061016;
            TEXT = 0xFFF2F5F8; TEXT_2 = 0xFF9AA4B2; TEXT_3 = 0xFF677180;
            CHIP = 0x14FFFFFF; PRESS = 0x14FFFFFF;
            HEAT = 0xFFFF8A5C; COOL = 0xFF5CB8FF;
        } else {
            BG_TOP = 0xFFF1F4F8; BG_BOTTOM = 0xFFE1E6ED;
            CARD = 0xFFFFFFFF; CARD_EDGE = 0xFFD2D9E2;
            ACCENT = 0xFF087D8F; ACCENT_PRESSED = 0xFF06697A; ON_ACCENT = 0xFFFFFFFF;
            TEXT = 0xFF121821; TEXT_2 = 0xFF4A5563; TEXT_3 = 0xFF66707E;
            CHIP = 0x10000000; PRESS = 0x18000000;
            HEAT = 0xFFD9531E; COOL = 0xFF1A73C9;
        }
    }

    /** follows the car's display, like Button Mapper and Light Studio */
    boolean night() {
        return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    final Properties s = new Properties();
    final Handler ui = new Handler();
    /** the HMG-API version's calls to hmgapid, one at a time, off the UI thread */
    final java.util.concurrent.ExecutorService bg = java.util.concurrent.Executors.newSingleThreadExecutor();
    static final String[] KEYS = { "heat_on", "heat_below", "heat_level", "wheel_on", "vent_on", "vent_above", "vent_level", "passenger" };
    static final String[] LEVELS = { "low", "medium", "high" }, LEVEL_NAMES = { "Low", "Medium", "High" };
    Typeface light, regular, bold;
    TextView status, outside;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        light = Typeface.create("sans-serif-light", Typeface.NORMAL);
        regular = Typeface.create("sans-serif", Typeface.NORMAL);
        bold = Typeface.create("sans-serif", Typeface.BOLD);
        load();
        build();
    }

    /** the car switched day/night: redraw */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.post(poll);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(poll);
    }

    final Runnable poll = new Runnable() {
        @Override public void run() { showStatus(); ui.postDelayed(this, 1500); }
    };

    void build() {
        palette(night());
        getWindow().setBackgroundDrawable(new ColorDrawable(BG_BOTTOM));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(32), dp(14), dp(32), dp(14));

        // header: title and subtitle, close
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(text("Basic Seat Comfort", 26, TEXT, light));
        titles.addView(text("Each time the car starts, by the outside temperature on the dashboard", 14, TEXT_2, regular));
        head.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        // the outside temperature now, from the service (empty: the car is off or there's no reading)
        LinearLayout now = new LinearLayout(this);
        now.setOrientation(LinearLayout.VERTICAL);
        now.setGravity(Gravity.END);
        now.setPadding(dp(18), dp(6), dp(18), dp(6));
        now.setBackgroundDrawable(round(CARD, CARD_EDGE, dp(14)));
        now.addView(text("Outside now", 13, TEXT_2, regular));
        outside = text("--", 28, ACCENT, bold);
        outside.setGravity(Gravity.END);
        now.addView(outside);
        head.addView(now);
        TextView close = text("✕", 26, TEXT_2, light);
        close.setGravity(Gravity.CENTER);
        close.setBackgroundDrawable(pressable(Color.TRANSPARENT, PRESS, 0, dp(28)));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(56), dp(56));
        cl.leftMargin = dp(16);
        head.addView(close, cl);
        page.addView(head);

        // the two cards side by side
        LinearLayout cards = new LinearLayout(this);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        hl.rightMargin = dp(8);
        cards.addView(card("Heat", "Seat heat on, at or below",
                "heat_on", "heat_below", 45, HEAT, "heat_level", "Seat heat level"), hl);
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        vl.leftMargin = dp(8);
        cards.addView(card("Cooling", "Seat ventilation on, at or above",
                "vent_on", "vent_above", 85, COOL, "vent_level", "Seat ventilation level"), vl);
        LinearLayout.LayoutParams csl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        csl.topMargin = dp(16);
        page.addView(cards, csl);

        // passenger seat, then the tests
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(18), dp(12), dp(18), dp(12));
        bar.setBackgroundDrawable(round(CARD, CARD_EDGE, dp(16)));
        bar.addView(passenger());
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        bar.addView(text("Try it now:", 16, TEXT_2, regular));
        bar.addView(chip("Test heat", "heat", true));
        bar.addView(chip("Test cooling", "cool", true));
        bar.addView(chip("All off", "off", false));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bl.topMargin = dp(16);
        page.addView(bar, bl);

        // what happened at the last start or test
        status = text("", 15, TEXT_2, regular);
        status.setPadding(dp(16), dp(8), dp(16), dp(8));
        status.setBackgroundDrawable(round(CHIP, 0, dp(16)));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = dp(16);
        page.addView(status, sl);
        // scrolls if the screen is short; the gradient is the scroll view's
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackgroundDrawable(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { BG_TOP, BG_BOTTOM }));
        sv.addView(page, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);
        showStatus();
    }

    /** a heat or cooling card: name and Off | On, what it does, − temperature +, Low | Medium | High */
    View card(String name, String what, final String onKey, final String tempKey, final int def, final int colour,
              final String levelKey, String levelTitle) {
        final LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(22), dp(16), dp(22), dp(18));
        c.setBackgroundDrawable(round(CARD, CARD_EDGE, dp(16)));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(name, 22, TEXT, regular), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final boolean on = "true".equals(s.getProperty(onKey, "true"));
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        seg.setBackgroundDrawable(round(CHIP, 0, dp(22)));
        String[] names = { "Off", "On" };
        for (int k = 0; k < 2; k++) {
            final boolean want = k == 1;
            boolean sel = want == on;
            TextView t = text(names[k], 16, sel ? ON_ACCENT : TEXT_2, sel ? bold : regular);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(22), dp(8), dp(22), dp(8));
            t.setBackgroundDrawable(sel ? round(ACCENT, 0, dp(18)) : pressable(0, PRESS, 0, dp(18)));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    s.setProperty(onKey, String.valueOf(want));
                    save();
                    build();
                }
            });
            seg.addView(t);
        }
        top.addView(seg);
        c.addView(top);

        TextView w = text(what, 15, TEXT_2, regular);
        w.setPadding(0, dp(6), 0, 0);
        c.addView(w);

        LinearLayout step = new LinearLayout(this);
        step.setGravity(Gravity.CENTER);
        final int[] t = { num(tempKey, def) };
        final TextView temp = text(t[0] + "°F", 40, on ? colour : TEXT_3, light);
        temp.setGravity(Gravity.CENTER);
        View.OnClickListener change = new View.OnClickListener() {
            @Override public void onClick(View v) {
                t[0] = Math.max(-20, Math.min(120, t[0] + ("+".equals(v.getTag()) ? 1 : -1)));
                s.setProperty(tempKey, String.valueOf(t[0]));
                save();
                temp.setText(t[0] + "°F");
            }
        };
        step.addView(round("−", change), new LinearLayout.LayoutParams(dp(64), dp(64)));
        step.addView(temp, new LinearLayout.LayoutParams(dp(170), ViewGroup.LayoutParams.WRAP_CONTENT));
        step.addView(round("+", change), new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout.LayoutParams stl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stl.topMargin = dp(10);
        c.addView(step, stl);

        // the level it goes to
        TextView lt = text(levelTitle, 14, TEXT_2, regular);
        lt.setPadding(0, dp(10), 0, dp(6));
        c.addView(lt);
        LinearLayout lv = new LinearLayout(this);
        String cur = s.getProperty(levelKey, "high");
        for (int k = 0; k < 3; k++) {
            final String want = LEVELS[k];
            boolean sel = want.equals(cur) || (k == 2 && !"low".equals(cur) && !"medium".equals(cur));
            TextView lb = text(LEVEL_NAMES[k], 17, sel ? ON_ACCENT : TEXT, sel ? bold : regular);
            lb.setGravity(Gravity.CENTER);
            lb.setBackgroundDrawable(sel ? round(colour, 0, dp(12)) : pressable(Color.TRANSPARENT, PRESS, CARD_EDGE, dp(12)));
            lb.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    s.setProperty(levelKey, want);
                    save();
                    build();
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
            if (k > 0) p.leftMargin = dp(8);
            lv.addView(lb, p);
        }
        c.addView(lv);
        if ("heat_level".equals(levelKey)) c.addView(checkbox("wheel_on", "Steering wheel heat too", true));   // heat card only
        return c;
    }

    TextView round(String sign, View.OnClickListener l) {
        TextView b = text(sign, 28, TEXT, light);
        b.setGravity(Gravity.CENTER);
        b.setTag("−".equals(sign) ? "-" : "+");
        b.setBackgroundDrawable(pressable(Color.TRANSPARENT, PRESS, CARD_EDGE, dp(32)));
        b.setOnClickListener(l);
        return b;
    }

    View passenger() { return checkbox("passenger", "Passenger seat too", false); }

    /** a checkbox like Button Mapper's: Passenger seat too, Steering wheel heat too */
    View checkbox(final String key, String label, boolean def) {
        final boolean on = "true".equals(s.getProperty(key, String.valueOf(def)));
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(6), dp(6), dp(12), dp(6));
        r.setBackgroundDrawable(pressable(Color.TRANSPARENT, PRESS, 0, dp(12)));
        TextView box = text(on ? "✓" : "", 18, ON_ACCENT, bold);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundDrawable(round(on ? ACCENT : Color.TRANSPARENT, on ? 0 : TEXT_3, dp(6)));
        r.addView(box, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView l = text(label, 17, TEXT, regular);
        l.setPadding(dp(12), 0, 0, 0);
        r.addView(l);
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                s.setProperty(key, String.valueOf(!on));
                save();
                build();
            }
        });
        return r;
    }

    TextView chip(String label, final String what, boolean main) {
        TextView t = text(label, 16, main ? ON_ACCENT : TEXT, main ? bold : regular);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(20), dp(10), dp(20), dp(10));
        t.setBackgroundDrawable(main ? pressable(ACCENT, ACCENT_PRESSED, 0, dp(18)) : pressable(Color.TRANSPARENT, PRESS, CARD_EDGE, dp(18)));
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                status.setText("Sending: " + what + " …");
                if (Route.NEMESIS_ONLY) { write(new File(getFilesDir(), "request"), what); return; }
                bg.execute(new Runnable() { @Override public void run() {
                    try { put(new String[] { "request", what }); }
                    catch (final Exception e) { ui.post(new Runnable() { @Override public void run() { status.setText("Couldn't reach HMG-API: " + e.getMessage()); } }); }
                }});
            }
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.leftMargin = dp(10);
        t.setLayoutParams(p);
        return t;
    }

    void showOutside(String f) {
        if (outside != null) outside.setText(f == null || f.trim().length() == 0 ? "--" : f.trim() + "°F");
    }

    void showStatus() {
        if (status == null) return;
        if (!Route.NEMESIS_ONLY) {
            bg.execute(new Runnable() { @Override public void run() {
                String t;
                try {
                    org.json.JSONObject o = saved();
                    final String out = o.optString("outside_f", "");
                    ui.post(new Runnable() { @Override public void run() { showOutside(out); } });
                    if (o.optString("request", "").length() > 0) return;   // the service hasn't taken the test yet
                    t = o.optString("status", "");
                } catch (Exception e) {
                    t = "Couldn't reach HMG-API: " + e.getMessage();
                }
                final String line = t.length() == 0 ? "Nothing yet: what happened at the next start or test shows here." : t;
                ui.post(new Runnable() { @Override public void run() { if (status != null) status.setText(line); } });
            }});
            return;
        }
        File o = new File(getFilesDir(), "outside.txt");
        showOutside(o.isFile() ? read(o) : "");
        if (new File(getFilesDir(), "request").isFile()) return;   // the service hasn't taken the test yet
        File f = new File(getFilesDir(), "status.txt");
        String t = f.isFile() ? read(f).trim() : "";
        status.setText(t.length() == 0 ? "Nothing yet: what happened at the next start or test shows here." : t);
    }

    // ---- settings ----

    void load() {
        if (!Route.NEMESIS_ONLY) {   // HMG-API's saved values; the screen shows the defaults until they're in
            bg.execute(new Runnable() { @Override public void run() {
                try {
                    org.json.JSONObject o = saved();
                    for (String k : KEYS) if (o.has(k)) s.setProperty(k, o.optString(k));
                    ui.post(new Runnable() { @Override public void run() { build(); } });
                } catch (Exception e) { /* the defaults; the status line says why */ }
            }});
            return;
        }
        try {
            FileInputStream in = new FileInputStream(new File(getFilesDir(), "settings.properties"));
            try { s.load(in); } finally { in.close(); }
        } catch (Exception e) { /* the defaults */ }
        if (!new File(getFilesDir(), "settings.properties").isFile()) save();   // the service sees the defaults too
    }

    int num(String k, int d) {
        try { return Integer.parseInt(s.getProperty(k, "").trim()); } catch (NumberFormatException e) { return d; }
    }

    /** HMG-API's saved values for this mod */
    static org.json.JSONObject saved() throws Exception {
        String j = Daemon.settingGet();
        return new org.json.JSONObject(j.trim().length() == 0 ? "{}" : j);
    }

    /** sets some keys of HMG-API's saved values, keeping the others (the service's status, a pending test) */
    static void put(String[] kv) throws Exception {
        org.json.JSONObject o = saved();
        for (int i = 0; i + 1 < kv.length; i += 2) o.put(kv[i], kv[i + 1]);
        Daemon.settingSet(o.toString());
    }

    void save() {
        for (String[] d : new String[][] { { "heat_on", "true" }, { "heat_below", "45" }, { "heat_level", "high" }, { "wheel_on", "true" }, { "vent_on", "true" }, { "vent_above", "85" }, { "vent_level", "high" }, { "passenger", "false" } }) {
            if (s.getProperty(d[0]) == null) s.setProperty(d[0], d[1]);
        }
        if (!Route.NEMESIS_ONLY) {
            final String[] kv = new String[KEYS.length * 2];
            for (int i = 0; i < KEYS.length; i++) { kv[2 * i] = KEYS[i]; kv[2 * i + 1] = s.getProperty(KEYS[i]); }
            bg.execute(new Runnable() { @Override public void run() {
                try { put(kv); }
                catch (final Exception e) { ui.post(new Runnable() { @Override public void run() { if (status != null) status.setText("Couldn't save: " + e.getMessage()); } }); }
            }});
            return;
        }
        try {
            File tmp = new File(getFilesDir(), "settings.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try { s.store(out, "Basic Seat Comfort"); } finally { out.close(); }
            tmp.renameTo(new File(getFilesDir(), "settings.properties"));
        } catch (Exception e) {
            if (status != null) status.setText("Couldn't save: " + e.getMessage());
        }
    }

    static void write(File f, String t) {
        try {
            FileOutputStream out = new FileOutputStream(f);
            try { out.write(t.getBytes("UTF-8")); } finally { out.close(); }
        } catch (Exception e) { /* shown by the status line not changing */ }
    }

    static String read(File f) {
        try {
            FileInputStream in = new FileInputStream(f);
            try {
                byte[] b = new byte[1024];
                int n = in.read(b);
                return n > 0 ? new String(b, 0, n, "UTF-8") : "";
            } finally { in.close(); }
        } catch (Exception e) {
            return "";
        }
    }

    // ---- views ----

    TextView text(String t, int sp, int colour, Typeface face) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(colour);
        v.setTypeface(face);
        return v;
    }

    int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    static GradientDrawable round(int fill, int edge, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        if (edge != 0) g.setStroke(2, edge);
        return g;
    }

    static Drawable pressable(int fill, int pressed, int edge, int radius) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] { android.R.attr.state_pressed }, round(pressed, edge, radius));
        s.addState(new int[0], round(fill, edge, radius));
        return s;
    }
}

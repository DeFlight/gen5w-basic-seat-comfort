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
 * Basic Seat Comfort's settings: for heat and cooling, Off | On, the temperature and the level
 * (Low, Medium, High), the passenger seat for each, the steering wheel heat with the heat, and °F or
 * °C. At the top: what the seats and wheel are doing now ("Current") and the outside temperature,
 * both published by the service while the car is on. Saved at once, read by the service at each
 * start. NEMESIS only: files/settings.properties, and the service writes files/outside.txt and
 * files/now.txt. With HMG-API: the same keys in HMG-API's saved values for the mod (Route),
 * "outside_f" and "now" included, through hmgapid (Daemon), off the UI thread.
 *
 * Temperatures are kept in °F; with °C they're shown and stepped in whole °C.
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
    static final String[] KEYS = { "heat_on", "heat_below", "heat_level", "wheel_on", "heat_passenger",
        "vent_on", "vent_above", "vent_level", "vent_passenger", "unit" };
    static final String[][] DEFAULTS = { { "heat_on", "true" }, { "heat_below", "45" }, { "heat_level", "high" },
        { "wheel_on", "true" }, { "vent_on", "true" }, { "vent_above", "85" }, { "vent_level", "high" }, { "unit", "F" } };
    static final String[] LEVELS = { "low", "medium", "high" }, LEVEL_NAMES = { "Low", "Medium", "High" };
    Typeface light, regular, bold;
    TextView outside, nowDriver, nowPassenger, nowWheel;
    /** the service's latest values, kept across redraws */
    String outsideF = "", now = "";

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
        if (Route.NEMESIS_ONLY && new File(getFilesDir(), "settings.properties").isFile()) {   // the service may have put them back
            s.clear();
            load();
            build();
        }
        ui.post(poll);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(poll);
    }

    final Runnable poll = new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this, 2000); }
    };

    boolean celsius() { return "C".equals(s.getProperty("unit", "F")); }

    /** a °F value as shown: °F, or whole °C */
    String shown(int f) { return celsius() ? Math.round((f - 32) * 5 / 9f) + "°C" : f + "°F"; }

    void build() {
        palette(night());
        getWindow().setBackgroundDrawable(new ColorDrawable(BG_BOTTOM));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(32), dp(8), dp(32), dp(8));

        // header: title and subtitle, Current, Outside now, °F | °C, close
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(text("Basic Seat Comfort", 26, TEXT, light));
        titles.addView(text("Each time the car starts, by the outside temperature on the dashboard", 14, TEXT_2, regular));
        head.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        LinearLayout cur = box();
        cur.addView(text("Current", 12, TEXT_2, regular));
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        nowDriver = currentRow(rows, "Driver");
        nowPassenger = currentRow(rows, "Passenger");
        nowWheel = currentRow(rows, "Wheel");
        cur.addView(rows);
        LinearLayout.LayoutParams curl = new LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT);
        curl.leftMargin = dp(12);
        head.addView(cur, curl);

        LinearLayout out = box();
        out.setGravity(Gravity.END);
        out.addView(text("Outside now", 12, TEXT_2, regular));
        outside = text("--", 26, ACCENT, bold);
        out.addView(outside);
        LinearLayout.LayoutParams outl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        outl.leftMargin = dp(12);
        head.addView(out, outl);

        LinearLayout units = segment(new String[] { "°F", "°C" }, new String[] { "F", "C" }, "unit", "F");
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ul.leftMargin = dp(12);
        head.addView(units, ul);

        TextView close = text("✕", 26, TEXT_2, light);
        close.setGravity(Gravity.CENTER);
        close.setBackgroundDrawable(pressable(Color.TRANSPARENT, PRESS, 0, dp(28)));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(56), dp(56));
        cl.leftMargin = dp(8);
        head.addView(close, cl);
        page.addView(head);

        // the two cards side by side
        boolean old = "true".equals(s.getProperty("passenger", "false"));   // 1.1.0's one passenger switch
        LinearLayout cards = new LinearLayout(this);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        hl.rightMargin = dp(8);
        LinearLayout heat = card("Heat", "Seat heat on, at or below", "heat_on", "heat_below", 45, HEAT, "heat_level", "Seat heat level");
        LinearLayout checks = new LinearLayout(this);
        checks.addView(checkbox("wheel_on", "Steering wheel heat too", true));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pl.leftMargin = dp(20);
        checks.addView(checkbox("heat_passenger", "Passenger seat too", old), pl);
        heat.addView(checks, topMargin(2));
        cards.addView(heat, hl);
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        vl.leftMargin = dp(8);
        LinearLayout cool = card("Cooling", "Seat ventilation on, at or above", "vent_on", "vent_above", 85, COOL, "vent_level", "Seat ventilation level");
        cool.addView(checkbox("vent_passenger", "Passenger seat too", old), topMargin(2));
        cards.addView(cool, vl);
        page.addView(cards, topMargin(10));

        // scrolls if the screen is short; the gradient is the scroll view's
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackgroundDrawable(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { BG_TOP, BG_BOTTOM }));
        sv.addView(page, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);
        show();
    }

    LinearLayout.LayoutParams topMargin(int m) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(m);
        return p;
    }

    /** a small rounded box in the header */
    LinearLayout box() {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(dp(16), dp(3), dp(16), dp(4));
        b.setBackgroundDrawable(round(CARD, CARD_EDGE, dp(14)));
        return b;
    }

    /** one line of Current: its name, and the value (filled in by show()) */
    TextView currentRow(LinearLayout rows, String name) {
        LinearLayout r = new LinearLayout(this);
        TextView n = text(name, 14, TEXT_2, regular);
        r.addView(n, new LinearLayout.LayoutParams(dp(84), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView v = text("--", 14, TEXT, regular);
        r.addView(v);
        rows.addView(r);
        return v;
    }

    /** a segmented control (Off | On, °F | °C) for one key */
    LinearLayout segment(String[] names, final String[] values, final String key, String def) {
        String cur = s.getProperty(key, def);
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        seg.setBackgroundDrawable(round(CHIP, 0, dp(22)));
        for (int k = 0; k < names.length; k++) {
            final String want = values[k];
            boolean sel = want.equals(cur);
            TextView t = text(names[k], 16, sel ? ON_ACCENT : TEXT_2, sel ? bold : regular);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(18), dp(8), dp(18), dp(8));
            t.setBackgroundDrawable(sel ? round(ACCENT, 0, dp(18)) : pressable(0, PRESS, 0, dp(18)));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    s.setProperty(key, want);
                    save();
                    build();
                }
            });
            seg.addView(t);
        }
        return seg;
    }

    /** a heat or cooling card: name and Off | On, what it does, − temperature +, Low | Medium | High */
    LinearLayout card(String name, String what, final String onKey, final String tempKey, final int def, final int colour,
                      final String levelKey, String levelTitle) {
        final LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(22), dp(10), dp(22), dp(8));
        c.setBackgroundDrawable(round(CARD, CARD_EDGE, dp(16)));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(name, 22, TEXT, regular), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final boolean on = "true".equals(s.getProperty(onKey, "true"));
        top.addView(segment(new String[] { "Off", "On" }, new String[] { "false", "true" }, onKey, "true"));
        c.addView(top);

        TextView w = text(what, 15, TEXT_2, regular);
        w.setPadding(0, dp(2), 0, 0);
        c.addView(w);

        LinearLayout step = new LinearLayout(this);
        step.setGravity(Gravity.CENTER);
        final int[] t = { num(tempKey, def) };
        final TextView temp = text(shown(t[0]), 36, on ? colour : TEXT_3, light);
        temp.setGravity(Gravity.CENTER);
        View.OnClickListener change = new View.OnClickListener() {
            @Override public void onClick(View v) {
                int d = "+".equals(v.getTag()) ? 1 : -1;
                int f;
                if (celsius()) {   // a whole °C up or down, kept in °F
                    int c = Math.round((t[0] - 32) * 5 / 9f) + d;
                    f = Math.round(c * 9 / 5f + 32);
                } else {
                    f = t[0] + d;
                }
                t[0] = Math.max(-20, Math.min(120, f));
                s.setProperty(tempKey, String.valueOf(t[0]));
                save();
                temp.setText(shown(t[0]));
            }
        };
        step.addView(round("−", change), new LinearLayout.LayoutParams(dp(54), dp(54)));
        step.addView(temp, new LinearLayout.LayoutParams(dp(170), ViewGroup.LayoutParams.WRAP_CONTENT));
        step.addView(round("+", change), new LinearLayout.LayoutParams(dp(54), dp(54)));
        c.addView(step, topMargin(4));

        // the level it goes to
        TextView lt = text(levelTitle, 14, TEXT_2, regular);
        lt.setPadding(0, dp(6), 0, dp(4));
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
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(44), 1);
            if (k > 0) p.leftMargin = dp(8);
            lv.addView(lb, p);
        }
        c.addView(lv);
        return c;
    }

    TextView round(String sign, View.OnClickListener l) {
        TextView b = text(sign, 28, TEXT, light);
        b.setGravity(Gravity.CENTER);
        b.setTag("−".equals(sign) ? "-" : "+");
        b.setBackgroundDrawable(pressable(Color.TRANSPARENT, PRESS, CARD_EDGE, dp(27)));
        b.setOnClickListener(l);
        return b;
    }

    /** a checkbox like Button Mapper's: Steering wheel heat too, Passenger seat too */
    View checkbox(final String key, String label, boolean def) {
        final boolean on = "true".equals(s.getProperty(key, String.valueOf(def)));
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(6), dp(4), dp(12), dp(4));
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

    // ---- Current and Outside now, from the service ----

    /** reads the service's latest values (every 2 s while the screen is open) */
    void refresh() {
        if (!Route.NEMESIS_ONLY) {
            bg.execute(new Runnable() { @Override public void run() {
                try {
                    org.json.JSONObject o = saved();
                    final String f = o.optString("outside_f", ""), n = o.optString("now", "");
                    ui.post(new Runnable() { @Override public void run() { outsideF = f; now = n; show(); } });
                } catch (Exception e) { /* HMG-API not answering: keep what's shown */ }
            }});
            return;
        }
        File o = new File(getFilesDir(), "outside.txt"), n = new File(getFilesDir(), "now.txt");
        outsideF = o.isFile() ? read(o).trim() : "";
        now = n.isFile() ? read(n).trim() : "";
        show();
    }

    void show() {
        if (outside == null) return;
        try { outside.setText(shown(Integer.parseInt(outsideF.trim()))); }
        catch (NumberFormatException e) { outside.setText("--"); }
        String[] p = (now + ",,,").split(",", -1);
        seatText(nowDriver, p[0]);
        seatText(nowPassenger, p[1]);
        if ("1".equals(p[2])) { nowWheel.setText("On"); nowWheel.setTextColor(HEAT); nowWheel.setTypeface(bold); }
        else if ("0".equals(p[2])) { nowWheel.setText("Off"); nowWheel.setTextColor(TEXT); nowWheel.setTypeface(regular); }
        else { nowWheel.setText("--"); nowWheel.setTextColor(TEXT_3); nowWheel.setTypeface(regular); }
    }

    /** a seat's climate step: 2 off, 3-5 ventilation low-high, 6-8 heat low-high; anything else: unknown */
    void seatText(TextView v, String step) {
        int n;
        try { n = Integer.parseInt(step.trim()); } catch (NumberFormatException e) { n = -1; }
        if (n >= 6 && n <= 8) { v.setText("Heat " + LEVEL_NAMES[n - 6]); v.setTextColor(HEAT); v.setTypeface(bold); }
        else if (n >= 3 && n <= 5) { v.setText("Vent " + LEVEL_NAMES[n - 3]); v.setTextColor(COOL); v.setTypeface(bold); }
        else if (n == 2) { v.setText("Off"); v.setTextColor(TEXT); v.setTypeface(regular); }
        else { v.setText("--"); v.setTextColor(TEXT_3); v.setTypeface(regular); }
    }

    // ---- settings ----

    void load() {
        if (!Route.NEMESIS_ONLY) {   // HMG-API's saved values; the screen shows the defaults until they're in
            bg.execute(new Runnable() { @Override public void run() {
                try {
                    org.json.JSONObject o = saved();
                    for (String k : KEYS) if (o.optString(k, "").length() > 0) s.setProperty(k, o.optString(k));
                    if (o.optString("passenger", "").length() > 0) s.setProperty("passenger", o.optString("passenger"));
                    ui.post(new Runnable() { @Override public void run() { build(); } });
                } catch (Exception e) { /* the defaults */ }
            }});
            return;
        }
        try {
            FileInputStream in = new FileInputStream(new File(getFilesDir(), "settings.properties"));
            try { s.load(in); } finally { in.close(); }
        } catch (Exception e) { /* the defaults */ }
        // no settings file: show the defaults but don't write them, so the service can put back the
        // settings an update wiped (it keeps a copy); the first change saves
    }

    int num(String k, int d) {
        try { return Integer.parseInt(s.getProperty(k, "").trim()); } catch (NumberFormatException e) { return d; }
    }

    /** HMG-API's saved values for this mod */
    static org.json.JSONObject saved() throws Exception {
        String j = Daemon.settingGet();
        return new org.json.JSONObject(j.trim().length() == 0 ? "{}" : j);
    }

    /** sets some keys of HMG-API's saved values, keeping the others (the service's values) */
    static void put(String[] kv) throws Exception {
        org.json.JSONObject o = saved();
        for (int i = 0; i + 1 < kv.length; i += 2) o.put(kv[i], kv[i + 1]);
        Daemon.settingSet(o.toString());
    }

    void save() {
        for (String[] d : DEFAULTS) {
            if (s.getProperty(d[0]) == null) s.setProperty(d[0], d[1]);
        }
        // the passenger switches start from 1.1.0's one switch
        String old = s.getProperty("passenger", "false");
        if (s.getProperty("heat_passenger") == null) s.setProperty("heat_passenger", old);
        if (s.getProperty("vent_passenger") == null) s.setProperty("vent_passenger", old);
        if (!Route.NEMESIS_ONLY) {
            final String[] kv = new String[KEYS.length * 2];
            for (int i = 0; i < KEYS.length; i++) { kv[2 * i] = KEYS[i]; kv[2 * i + 1] = s.getProperty(KEYS[i]); }
            bg.execute(new Runnable() { @Override public void run() {
                try { put(kv); }
                catch (final Exception e) { /* tried again at the next change */ }
            }});
            return;
        }
        try {
            File tmp = new File(getFilesDir(), "settings.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try { s.store(out, "Basic Seat Comfort"); } finally { out.close(); }
            tmp.renameTo(new File(getFilesDir(), "settings.properties"));
        } catch (Exception e) { /* tried again at the next change */ }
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

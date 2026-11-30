package com.deflight.comfort;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;

/**
 * Gen5W Comfort's settings: the heat and cooling temperatures, the passenger seat, and tests.
 * Saved at once to files/settings.properties, which the root service reads at each start.
 * A test is a word in files/request (heat, cool, off) that the root service carries out.
 */
public final class Settings extends Activity {
    static final int BG = 0xFF101418, CARD = 0xFF1C232B, TEXT = 0xFFFFFFFF, TEXT_2 = 0xFF9AA5B1,
            HEAT = 0xFFFF8A3D, COOL = 0xFF4DA3FF, OFF = 0xFF5A6570;

    final Properties s = new Properties();
    final Handler ui = new Handler();
    TextView status, heatTemp, coolTemp, heatSwitch, coolSwitch;
    CheckBox passenger;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        load();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(40), dp(24), dp(40), dp(24));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("Comfort", 30, TEXT, true);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView close = button("Close", OFF);
        close.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        head.addView(close);
        root.addView(head);
        root.addView(text("At each start, from the outside temperature.", 17, TEXT_2, false));

        heatSwitch = new TextView(this);
        heatTemp = new TextView(this);
        root.addView(row("Heat", "Seat heat High and steering wheel heat on when it's at or below", "heat_on", "heat_below", 45, HEAT, heatSwitch, heatTemp));
        coolSwitch = new TextView(this);
        coolTemp = new TextView(this);
        root.addView(row("Cooling", "Seat ventilation High when it's at or above", "vent_on", "vent_above", 85, COOL, coolSwitch, coolTemp));

        passenger = new CheckBox(this);
        passenger.setText("Passenger seat too");
        passenger.setTextColor(TEXT);
        passenger.setTextSize(19);
        passenger.setChecked("true".equals(s.getProperty("passenger", "false")));
        passenger.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { s.setProperty("passenger", String.valueOf(passenger.isChecked())); save(); }
        });
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pl.topMargin = dp(12);
        root.addView(passenger, pl);

        LinearLayout tests = new LinearLayout(this);
        tests.setGravity(Gravity.CENTER_VERTICAL);
        tests.addView(test("Test heat", "heat", HEAT));
        tests.addView(test("Test cooling", "cool", COOL));
        tests.addView(test("All off", "off", OFF));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = dp(16);
        root.addView(tests, tl);

        status = text("", 17, TEXT_2, false);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = dp(16);
        root.addView(status, sl);
        setContentView(root);
        showStatus();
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

    /** a heat or cooling card: switch, words, − temperature + */
    View row(String name, String what, final String onKey, final String tempKey, int def, final int color, final TextView sw, final TextView temp) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(20), dp(14), dp(20), dp(14));
        r.setBackgroundDrawable(round(CARD, dp(14)));

        sw.setTextSize(19);
        sw.setTypeface(Typeface.DEFAULT_BOLD);
        sw.setGravity(Gravity.CENTER);
        sw.setPadding(dp(18), dp(12), dp(18), dp(12));
        final boolean[] on = { "true".equals(s.getProperty(onKey, "true")) };
        paintSwitch(sw, on[0], color);
        sw.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                on[0] = !on[0];
                s.setProperty(onKey, String.valueOf(on[0]));
                save();
                paintSwitch(sw, on[0], color);
            }
        });
        r.addView(sw, new LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(20), 0, dp(12), 0);
        words.addView(text(name, 22, TEXT, true));
        words.addView(text(what, 17, TEXT_2, false));
        r.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        final int[] t = { num(tempKey, def) };
        temp.setTextSize(30);
        temp.setTypeface(Typeface.DEFAULT_BOLD);
        temp.setTextColor(color);
        temp.setGravity(Gravity.CENTER);
        temp.setText(t[0] + "°F");
        TextView minus = button("−", OFF), plus = button("+", OFF);
        View.OnClickListener step = new View.OnClickListener() {
            @Override public void onClick(View v) {
                t[0] = Math.max(-20, Math.min(120, t[0] + ("+".equals(v.getTag()) ? 1 : -1)));
                s.setProperty(tempKey, String.valueOf(t[0]));
                save();
                temp.setText(t[0] + "°F");
            }
        };
        minus.setTag("-");
        plus.setTag("+");
        minus.setOnClickListener(step);
        plus.setOnClickListener(step);
        r.addView(minus, new LinearLayout.LayoutParams(dp(80), dp(64)));
        r.addView(temp, new LinearLayout.LayoutParams(dp(130), ViewGroup.LayoutParams.WRAP_CONTENT));
        r.addView(plus, new LinearLayout.LayoutParams(dp(80), dp(64)));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        r.setLayoutParams(lp);
        return r;
    }

    void paintSwitch(TextView sw, boolean on, int color) {
        sw.setText(on ? "ON" : "OFF");
        sw.setTextColor(on ? Color.BLACK : TEXT);
        sw.setBackgroundDrawable(round(on ? color : OFF, dp(24)));
    }

    View test(String label, final String what, int color) {
        TextView b = button(label, color);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                write(new File(getFilesDir(), "request"), what);
                status.setText("Asked: " + what + " …");
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(64), 1);
        lp.rightMargin = dp(12);
        b.setLayoutParams(lp);
        return b;
    }

    void showStatus() {
        File f = new File(getFilesDir(), "status.txt");
        String t = f.isFile() ? read(f).trim() : "";
        if (new File(getFilesDir(), "request").isFile()) return;   // the service hasn't taken the test yet
        status.setText(t.length() == 0 ? "Nothing yet: the service reports here after the next start or test." : t);
    }

    // ---- settings ----

    void load() {
        try {
            FileInputStream in = new FileInputStream(new File(getFilesDir(), "settings.properties"));
            try { s.load(in); } finally { in.close(); }
        } catch (Exception e) { /* the defaults */ }
        if (!new File(getFilesDir(), "settings.properties").isFile()) save();   // the service sees the defaults too
    }

    int num(String k, int d) {
        try { return Integer.parseInt(s.getProperty(k, "").trim()); } catch (NumberFormatException e) { return d; }
    }

    void save() {
        for (String[] d : new String[][] { { "heat_on", "true" }, { "heat_below", "45" }, { "vent_on", "true" }, { "vent_above", "85" }, { "passenger", "false" } }) {
            if (s.getProperty(d[0]) == null) s.setProperty(d[0], d[1]);
        }
        try {
            File tmp = new File(getFilesDir(), "settings.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try { s.store(out, "Gen5W Comfort"); } finally { out.close(); }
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

    TextView text(String t, int sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    TextView button(String t, int color) {
        TextView v = text(t, 20, color == OFF ? TEXT : Color.BLACK, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(20), dp(10), dp(20), dp(10));
        v.setBackgroundDrawable(round(color, dp(14)));
        return v;
    }

    GradientDrawable round(int color, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
}

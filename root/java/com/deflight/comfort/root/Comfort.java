package com.deflight.comfort.root;

import android.os.IBinder;
import android.os.Parcel;
import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gen5W Basic Seat Comfort's root service (NEMESIS, [service.0], run by svc/comfort.sh under app_process).
 *
 * Once per start of the car: reads the outside temperature and
 *   - at or below the heat temperature: front seat heat High and the steering wheel heat on;
 *   - at or above the cooling temperature: front seat ventilation High.
 * "A start" is the car's ignition (IG1, IBCMService.getIGNStatus, polled every 2 s) going from
 * off to on, or this service starting while it's on (the head unit booted with the car on).
 * The head unit often stays awake while the car is off (until the driver's door opens), so
 * its boot or wake alone misses restarts. Only if the ignition can't be read: the boot, or a
 * wake from QuickBoot's suspend (SystemClock.elapsedRealtime() counts the time asleep,
 * uptimeMillis() doesn't, so their gap jumps by the time the unit slept).
 *
 * The calls are the car's own, the ones its climate screen and HMG-API's vehicle service use:
 *   IUSMService.setFrontSeatHeatDrvStep / setFrontSeatHeatAstStep (one step per seat:
 *   2 off, 3-5 ventilation low-high, 6-8 heat low-high), IVRService.set_StrgWhlHeated_Cmd_AVN
 *   (1 on, 0 off). Call numbers are read from this car's own interfaces (TRANSACTION_<name>).
 *
 * The outside temperature comes from the car's log: the dashboard's
 * "setOutsideTempUIAdvanced::temp = X / tempunit = U" (U 1 Celsius, 2 Fahrenheit, other: not
 * ready), the number the car shows. Only if that hasn't shown up within DASH_WAIT_MS: the
 * telematics "outTemperature" value (Celsius), ignoring -40, which it reports right after
 * the car starts before it has a reading (1.0.2 took that as -40°F and turned the heat on). Only lines logged since this start count, so a reading from before the car slept
 * isn't used.
 *
 * Settings: the app's /data/data/com.deflight.comfort/files/settings.properties. The app asks
 * for a test (heat, cool, off) by writing "request" there; the result goes to status.txt.
 */
public final class Comfort {
    private Comfort() {}

    static final String VERSION = "1.1.0";
    static final File APP = new File("/data/data/com.deflight.comfort/files");
    static final int SEAT_OFF = 2, VENT_HIGH = 5, HEAT_HIGH = 8;
    static final long WAKE_GAP_MS = 60000, TEMP_WAIT_MS = 180000, DASH_WAIT_MS = 60000;
    static final SimpleDateFormat TIME = new SimpleDateFormat("MM-dd HH:mm:ss");

    static final Pattern OUT_TEMP = Pattern.compile("\"outTemperature\":(-?\\d+)");
    static final Pattern UI_TEMP = Pattern.compile("setOutsideTempUIAdvanced::temp = (-?\\d+)(?:\\.\\d+)?(?:.*?tempunit = (-?\\d+))?");
    static final Pattern LOG_TIME = Pattern.compile("^(\\d\\d)-(\\d\\d) (\\d\\d):(\\d\\d):(\\d\\d)\\.(\\d\\d\\d)");

    public static void main(String[] args) {
        log("Gen5W Basic Seat Comfort service " + VERSION + " starting");
        try {
            waitForService(usmName());
            run();
        } catch (Throwable t) {
            log("stopped: " + t);
            System.exit(1);
        }
    }

    static void run() throws Exception {
        Boolean ign = ignition();
        log("ignition " + (ign == null ? "unreadable: starts from boot and wake instead" : ign ? "on" : "off"));
        // the car on when the service starts (head unit booted with the car on) is a start; with the
        // car off, the start is when it turns on
        boolean start = ign == null || ign;
        long since = System.currentTimeMillis() - 15000;   // log lines from this boot's last moments count
        long gap = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis();
        while (true) {
            if (start) {
                start = false;
                onStart(since);
            }
            request();
            Thread.sleep(2000);
            Boolean now = ignition();
            long g = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis();
            if (now != null) {
                if (now && Boolean.FALSE.equals(ign)) {
                    log("ignition on: a new start");
                    start = true;
                    since = System.currentTimeMillis() - 5000;
                } else if (!now && Boolean.TRUE.equals(ign)) {
                    log("ignition off");
                }
                ign = now;
            } else if (g - gap > WAKE_GAP_MS) {   // ignition unreadable: fall back to the wake from sleep
                log("woke after " + ((g - gap) / 1000) + " s asleep: a new start");
                start = true;
                since = System.currentTimeMillis() - 5000;
            }
            gap = g;
        }
    }

    /** the car's ignition (IG1) from its BCM service, or null when it can't be read */
    static Boolean ignition() {
        String iface = "com.hkmc.bcm.IBCMService";
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            IBinder b = binder(serviceName("BCM_SERVICE", "com.hkmc.micom.bcm"));
            if (b == null) return null;
            java.lang.reflect.Field f = Class.forName(iface + "$Stub").getDeclaredField("TRANSACTION_getIGNStatus");
            f.setAccessible(true);
            d.writeInterfaceToken(iface);
            b.transact(f.getInt(null), d, r, 0);
            r.readException();
            return r.readInt() != 0;
        } catch (Throwable t) {
            return null;
        } finally {
            d.recycle();
            r.recycle();
        }
    }

    /** one start: the outside temperature, then heat, cooling or nothing */
    static void onStart(long since) throws Exception {
        Properties s = settings();
        boolean heat = on(s, "heat_on", true), cool = on(s, "vent_on", true);
        int below = num(s, "heat_below", 45), above = num(s, "vent_above", 85);
        boolean passenger = on(s, "passenger", false);
        if (!heat && !cool) {
            status("Start: heat and cooling both off, nothing to do");
            return;
        }
        // the dashboard's number (what the car shows) first; the telematics one only when the
        // dashboard's hasn't shown up within DASH_WAIT_MS
        Integer f = null;
        String from = null;
        long t0 = SystemClock.elapsedRealtime(), end = t0 + TEMP_WAIT_MS;
        while (f == null && SystemClock.elapsedRealtime() < end) {
            Integer[] r = outsideF(since);
            if (r[0] != null) { f = r[0]; from = "dash"; }
            else if (r[1] != null && SystemClock.elapsedRealtime() - t0 >= DASH_WAIT_MS) { f = r[1]; from = "telematics"; }
            if (f == null) {
                request();   // tests still work while waiting
                Thread.sleep(3000);
            }
        }
        if (f == null) {
            status("Start: no outside temperature within " + (TEMP_WAIT_MS / 1000) + " s, nothing done");
            return;
        }
        if (heat && f <= below) {
            heat(passenger);
            status("Start: " + f + "°F (" + from + "), at or below " + below + "°F: seat heat High and steering wheel heat on");
        } else if (cool && f >= above) {
            vent(passenger);
            status("Start: " + f + "°F (" + from + "), at or above " + above + "°F: seat ventilation High");
        } else {
            status("Start: " + f + "°F (" + from + "), nothing to do (heat at or below " + below + "°F, cooling at or above " + above + "°F)");
        }
    }

    /** a test from the app: heat, cool or off */
    static void request() {
        File r = new File(APP, "request");
        if (!r.isFile()) return;
        String what = read(r).trim();
        r.delete();
        boolean passenger = on(settings(), "passenger", false);
        try {
            if ("heat".equals(what)) { heat(passenger); status("Test: seat heat High and steering wheel heat on"); }
            else if ("cool".equals(what)) { vent(passenger); status("Test: seat ventilation High"); }
            else if ("off".equals(what)) { off(); status("All off: seats and steering wheel heat off"); }
        } catch (Exception e) {
            status("Test " + what + " failed: " + e.getMessage());
        }
    }

    static void heat(boolean passenger) throws Exception {
        seat("setFrontSeatHeatDrvStep", HEAT_HIGH);
        if (passenger) seat("setFrontSeatHeatAstStep", HEAT_HIGH);
        wheel(1);
    }

    static void vent(boolean passenger) throws Exception {
        seat("setFrontSeatHeatDrvStep", VENT_HIGH);
        if (passenger) seat("setFrontSeatHeatAstStep", VENT_HIGH);
    }

    static void off() throws Exception {
        seat("setFrontSeatHeatDrvStep", SEAT_OFF);
        seat("setFrontSeatHeatAstStep", SEAT_OFF);
        wheel(0);
    }

    // ---- the car's calls ----

    static void seat(String method, int step) throws Exception {
        call(usmName(), "com.hkmc.usm.IUSMService", method, step);
        log(method + " " + step);
    }

    static void wheel(int on) throws Exception {
        call(serviceName("VR_SERVICE", "com.hkmc.vr"), "com.hkmc.vr.IVRService", "set_StrgWhlHeated_Cmd_AVN", on);
        log("set_StrgWhlHeated_Cmd_AVN " + on);
    }

    static String usmName() { return serviceName("USM_SERVICE", "com.hkmc.micom.usm"); }

    /** a car service's name from com.hkmc.Service (as the car's own apps look it up) */
    static String serviceName(String field, String fallback) {
        try {
            Object v = Class.forName("com.hkmc.Service").getField(field).get(null);
            if (v instanceof String) return (String) v;
        } catch (Throwable t) { /* the usual name */ }
        return fallback;
    }

    static IBinder binder(String name) throws Exception {
        return (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, name);
    }

    static void waitForService(String name) throws Exception {
        for (int i = 0; binder(name) == null; i++) {
            if (i == 0) log("waiting for " + name);
            Thread.sleep(2000);
        }
    }

    /** the method's call number on this car (it must take one int), from its own interface */
    static int code(String iface, String method) throws Exception {
        Class.forName(iface).getMethod(method, int.class);
        java.lang.reflect.Field f = Class.forName(iface + "$Stub").getDeclaredField("TRANSACTION_" + method);
        f.setAccessible(true);
        return f.getInt(null);
    }

    static void call(String service, String iface, String method, int value) throws Exception {
        IBinder b = binder(service);
        if (b == null) throw new IOException(service + " isn't running");
        int code;
        try {
            code = code(iface, method);
        } catch (Throwable t) {
            throw new IOException(method + " isn't on this car");
        }
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(iface);
            d.writeInt(value);
            b.transact(code, d, r, 0);
            r.readException();
        } finally {
            d.recycle();
            r.recycle();
        }
    }

    // ---- the outside temperature ----

    /** °F from the newest readings logged since 'since' (wall clock): {dashboard, telematics}, each null if none */
    static Integer[] outsideF(long since) {
        Integer telematics = null, ui = null;
        try {
            Process p = new ProcessBuilder("logcat", "-d", "-v", "time").redirectErrorStream(true).start();
            BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream()));
            for (String l; (l = in.readLine()) != null; ) {
                if (!l.contains("outTemperature") && !l.contains("setOutsideTempUIAdvanced")) continue;
                if (lineTime(l) < since) continue;
                Matcher m = OUT_TEMP.matcher(l);
                if (m.find()) {
                    int c = Integer.parseInt(m.group(1));
                    // -40 is telematics' "no reading yet" (seen right after the car starts, with
                    // the dash at 62-75°F): never a temperature here
                    if (c > -40 && c <= 60) telematics = c * 9 / 5 + 32;
                    continue;
                }
                m = UI_TEMP.matcher(l);
                if (m.find() && m.group(2) != null) {
                    int v = Integer.parseInt(m.group(1)), u = Integer.parseInt(m.group(2));
                    if (u == 1 && v >= -45 && v <= 60) ui = v * 9 / 5 + 32;
                    else if (u == 2 && v != -1 && v >= -50 && v <= 140) ui = v;
                }
            }
            p.waitFor();
        } catch (Exception e) {
            log("log read: " + e);
        }
        if (ui != null || telematics != null) log("outside: dashboard " + ui + "F, telematics " + telematics + "F");
        return new Integer[] {ui, telematics};
    }

    /** a logcat -v time line's time (this year), or 0 */
    static long lineTime(String l) {
        Matcher m = LOG_TIME.matcher(l);
        if (!m.find()) return 0;
        Calendar c = Calendar.getInstance();
        c.set(Calendar.MONTH, Integer.parseInt(m.group(1)) - 1);
        c.set(Calendar.DAY_OF_MONTH, Integer.parseInt(m.group(2)));
        c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(m.group(3)));
        c.set(Calendar.MINUTE, Integer.parseInt(m.group(4)));
        c.set(Calendar.SECOND, Integer.parseInt(m.group(5)));
        c.set(Calendar.MILLISECOND, Integer.parseInt(m.group(6)));
        return c.getTimeInMillis();
    }

    // ---- settings, status, log ----

    static Properties settings() {
        Properties p = new Properties();
        try {
            FileInputStream in = new FileInputStream(new File(APP, "settings.properties"));
            try { p.load(in); } finally { in.close(); }
        } catch (IOException e) { /* the defaults */ }
        return p;
    }

    static boolean on(Properties p, String k, boolean d) {
        String v = p.getProperty(k);
        return v == null ? d : "true".equals(v.trim());
    }

    static int num(Properties p, String k, int d) {
        try { return Integer.parseInt(p.getProperty(k, "").trim()); } catch (NumberFormatException e) { return d; }
    }

    static String read(File f) {
        try {
            FileInputStream in = new FileInputStream(f);
            try {
                byte[] b = new byte[256];
                int n = in.read(b);
                return n > 0 ? new String(b, 0, n, "UTF-8") : "";
            } finally { in.close(); }
        } catch (IOException e) {
            return "";
        }
    }

    /** the app's status line (readable by the app), and the log */
    static void status(String s) {
        log(s);
        if (!APP.isDirectory()) return;
        File f = new File(APP, "status.txt");
        try {
            FileOutputStream out = new FileOutputStream(f);
            try { out.write((TIME.format(new Date()) + "  " + s + "\n").getBytes("UTF-8")); } finally { out.close(); }
            f.setReadable(true, false);
        } catch (IOException e) {
            log("status: " + e);
        }
    }

    static synchronized void log(String s) {
        System.out.println(TIME.format(new Date()) + " " + s);
        System.out.flush();
    }
}

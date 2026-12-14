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
 *   - at or below the heat temperature: front seat heat at the chosen level (Low, Medium or High,
 *     default High) and, unless "wheel_on" is false, the steering wheel heat on;
 *   - at or above the cooling temperature: front seat ventilation at the chosen level.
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
 * With HMG-API (the HMG-API version: HMGAPI_MOD is set) the car goes through HMG-API's vehicle
 * service instead (hmgapid vehicle / vehicle-do, listed in mod.json, the owner's consent):
 * the start is hv.ready turning 1, the temperature is outside_temp_f (climate control's, -40
 * "no reading yet" already handled by HMG-API), and the seats and wheel are seat_heat,
 * seat_vent and wheel_heat low|medium|high/on. No binder calls and no log reading of its own.
 *
 * Settings: the app's /data/data/com.deflight.comfort/files/settings.properties (with HMG-API:
 * HMG-API's saved values for the mod, setting-get). Levels: "heat_level" and "vent_level" (low,
 * medium, high; anything else is high); "wheel_on"; "heat_passenger" and "vent_passenger" (1.1.0's
 * "passenger" when they aren't set). What happened at each start goes to the log.
 *
 * For the app's screen, whenever the head unit is up (the car doesn't have to be on): the outside temperature (°F, every TEMP_MS) and what
 * the seats and wheel are doing now (every STATE_MS), as "driver,passenger,wheel" (seat: the
 * climate step, 2 off, 3-5 ventilation, 6-8 heat; wheel: 1 on, 0 off; empty: unknown). Files
 * outside.txt and now.txt (HMG-API: the "outside_f" and "now" values), written when they change.
 * NEMESIS only, the seats are body control's getDrvSeatHeatState / getAstSeatHeatState; the wheel
 * has no getter, so the service listens to body control (registerBCMListener) for its heating
 * status push (onRemoteTeleHeatingStatusChanged: wheel, defogger); unknown until the car sends one.
 * The screen's outside temperature, NEMESIS only, is climate control's (registerDATCListener,
 * onDatcStatus, sent on registration), the car's log only when there's none; the last value stays.
 */
public final class Comfort {
    private Comfort() {}

    static final String VERSION = "1.2.6";
    static final File APP = new File("/data/data/com.deflight.comfort/files");
    static final int SEAT_OFF = 2;
    static final long WAKE_GAP_MS = 60000, TEMP_WAIT_MS = 180000, DASH_WAIT_MS = 60000, TEMP_MS = 15000, STATE_MS = 4000;
    static final SimpleDateFormat TIME = new SimpleDateFormat("MM-dd HH:mm:ss");

    static final Pattern OUT_TEMP = Pattern.compile("\"outTemperature\":(-?\\d+)");
    static final Pattern UI_TEMP = Pattern.compile("setOutsideTempUIAdvanced::temp = (-?\\d+)(?:\\.\\d+)?(?:.*?tempunit = (-?\\d+))?");
    static final Pattern LOG_TIME = Pattern.compile("^(\\d\\d)-(\\d\\d) (\\d\\d):(\\d\\d):(\\d\\d)\\.(\\d\\d\\d)");

    /** the HMG-API version: the car through HMG-API's vehicle service */
    static final boolean HMGAPI = System.getenv("HMGAPI_MOD") != null;

    public static void main(String[] args) {
        log("Gen5W Basic Seat Comfort service " + VERSION + " starting" + (HMGAPI ? " (HMG-API)" : ""));
        try {
            if (!HMGAPI) waitForService(usmName());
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
        long tempAt = 0, stateAt = 0;
        while (true) {
            keepSettings();   // first, so a start after an update uses the settings put back
            if (start) {
                start = false;
                onStart(since);
                tempAt = stateAt = 0;
            }
            long t = SystemClock.elapsedRealtime();
            if (tempAt == 0 || t - tempAt >= TEMP_MS) { tempAt = t; publishTemp(ign, since); }
            if (stateAt == 0 || t - stateAt >= STATE_MS) { stateAt = t; publishState(ign); }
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
                    tempAt = stateAt = 0;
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

    /** the car's ignition (IG1) from its BCM service (with HMG-API: hv.ready), or null when it can't be read */
    static Boolean ignition() {
        if (HMGAPI) {
            String v = vehicle("hv.ready");
            return v == null ? null : !"0".equals(v);
        }
        Integer v = bcm("getIGNStatus");
        return v == null ? null : v != 0;
    }

    /** a no-argument int getter of the car's body control service (IBCMService), or null when it can't be read */
    static Integer bcm(String method) {
        String iface = "com.hkmc.bcm.IBCMService";
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            IBinder b = binder(serviceName("BCM_SERVICE", "com.hkmc.micom.bcm"));
            if (b == null) return null;
            java.lang.reflect.Field f = Class.forName(iface + "$Stub").getDeclaredField("TRANSACTION_" + method);
            f.setAccessible(true);
            d.writeInterfaceToken(iface);
            b.transact(f.getInt(null), d, r, 0);
            r.readException();
            return r.readInt();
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
        boolean old = on(s, "passenger", false);
        boolean heatPass = on(s, "heat_passenger", old), ventPass = on(s, "vent_passenger", old);
        String heatLvl = level(s, "heat_level"), ventLvl = level(s, "vent_level");
        boolean wheel = on(s, "wheel_on", true);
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
            if (HMGAPI) {
                String v = vehicle("outside_temp_f");
                try { if (v != null) { f = Math.round(Float.parseFloat(v)); from = "climate"; } }
                catch (NumberFormatException e) { /* none yet */ }
                if (f == null) { publishState(true); Thread.sleep(3000); }
                continue;
            }
            Integer[] r = outsideF(since);
            if (r[0] != null) { f = r[0]; from = "dash"; }
            else if (r[1] != null && SystemClock.elapsedRealtime() - t0 >= DASH_WAIT_MS) { f = r[1]; from = "telematics"; }
            if (f == null) {
                publishState(true);   // the screen's "Current" still updates while waiting
                Thread.sleep(3000);
            }
        }
        if (f == null) {
            status("Start: no outside temperature within " + (TEMP_WAIT_MS / 1000) + " s, nothing done");
            return;
        }
        if (heat && f <= below) {
            String used = heat(heatPass, heatLvl, wheel);
            status("Start: " + f + "°F (" + from + "), at or below " + below + "°F: seat heat " + label(used) + (wheel ? " and steering wheel heat on" : ""));
        } else if (cool && f >= above) {
            String used = vent(ventPass, ventLvl);
            status("Start: " + f + "°F (" + from + "), at or above " + above + "°F: seat ventilation " + label(used));
        } else {
            status("Start: " + f + "°F (" + from + "), nothing to do (heat at or below " + below + "°F, cooling at or above " + above + "°F)");
        }
    }

    /** seat heat at the level (low, medium, high), and the steering wheel heat on if wanted; returns the level the driver's seat got */
    static String heat(boolean passenger, String lvl, boolean wheel) throws Exception {
        if (HMGAPI) {
            String used = seatLevel("seat_heat", "driver", lvl);
            if (passenger) seatLevel("seat_heat", "passenger", lvl);
            if (wheel) vehicleDo("wheel_heat", "on");
            return used;
        }
        seat("setFrontSeatHeatDrvStep", 6 + rank(lvl));   // heat low-high: 6, 7, 8
        if (passenger) seat("setFrontSeatHeatAstStep", 6 + rank(lvl));
        if (wheel) wheel(1);
        return lvl;
    }

    /** seat ventilation at the level; returns the level the driver's seat got */
    static String vent(boolean passenger, String lvl) throws Exception {
        if (HMGAPI) {
            String used = seatLevel("seat_vent", "driver", lvl);
            if (passenger) seatLevel("seat_vent", "passenger", lvl);
            return used;
        }
        seat("setFrontSeatHeatDrvStep", 3 + rank(lvl));   // ventilation low-high: 3, 4, 5
        if (passenger) seat("setFrontSeatHeatAstStep", 3 + rank(lvl));
        return lvl;
    }

    /** a seat's level through HMG-API; a seat with two levels (low, high) refuses medium: High then */
    static String seatLevel(String cmd, String seat, String lvl) throws Exception {
        try {
            vehicleDo(cmd, seat, lvl);
            return lvl;
        } catch (IOException e) {
            String m = e.getMessage() == null ? "" : e.getMessage();
            if (!"medium".equals(lvl) || !m.contains("two levels")) throw e;
            log(seat + " seat has two levels: High instead of Medium");
            vehicleDo(cmd, seat, "high");
            return "high";
        }
    }

    /** the saved level (low, medium, high); anything else, or nothing saved, is high */
    static String level(Properties p, String k) {
        String v = p.getProperty(k, "").trim().toLowerCase();
        return "low".equals(v) || "medium".equals(v) ? v : "high";
    }

    static int rank(String lvl) { return "low".equals(lvl) ? 0 : "medium".equals(lvl) ? 1 : 2; }

    static String label(String lvl) { return Character.toUpperCase(lvl.charAt(0)) + lvl.substring(1); }

    // ---- with HMG-API: its vehicle service, through hmgapid ----

    /** a reading (hmgapid vehicle <name>), or null when HMG-API has none ("-") or doesn't answer */
    static String vehicle(String name) {
        String[] r = hmgapid("vehicle", name);
        if (r == null || !"0".equals(r[0])) return null;
        String l = r[1].trim();
        if (!l.startsWith(name + " ")) return null;
        String v = l.substring(name.length() + 1).trim();
        return v.length() == 0 || "-".equals(v) ? null : v;
    }

    /** a command (hmgapid vehicle-do ...); HMG-API's refusal (not allowed yet, no such seat) becomes the error */
    static void vehicleDo(String... args) throws Exception {
        String[] a = new String[args.length + 1];
        a[0] = "vehicle-do";
        System.arraycopy(args, 0, a, 1, args.length);
        String[] r = hmgapid(a);
        String l = r == null ? "" : r[1].trim();
        log("vehicle-do " + join(args) + ": " + (l.length() == 0 ? "no answer" : l));
        if (!l.startsWith("ok")) throw new IOException(l.length() == 0 ? "HMG-API didn't answer" : l);
    }

    /** {exit code, output} from hmgapid, or null when it can't be reached */
    static String[] hmgapid(String... args) {
        try {
            return com.deflight.comfort.Daemon.call(args);
        } catch (IOException e) {
            log("hmgapid " + args[0] + ": " + e.getMessage());
            return null;
        }
    }

    /** the HMG-API version's settings: HMG-API's saved values for this mod (JSON), or {} */
    static org.json.JSONObject hmgapiSettings() {
        String[] r = hmgapid("setting-get");
        try {
            return r != null && "0".equals(r[0]) && r[1].trim().length() > 0 ? new org.json.JSONObject(r[1]) : new org.json.JSONObject();
        } catch (Exception e) {
            return new org.json.JSONObject();
        }
    }

    /** sets some keys of HMG-API's saved values, keeping the others (setting-set replaces them all) */
    static synchronized boolean hmgapiPut(String... kv) {
        try {
            org.json.JSONObject o = hmgapiSettings();
            for (int i = 0; i + 1 < kv.length; i += 2) o.put(kv[i], kv[i + 1]);
            String[] r = hmgapid("setting-set", o.toString());
            if (r == null || !"0".equals(r[0])) { log("setting-set: " + (r == null ? "no answer" : r[1].trim())); return false; }
            return true;
        } catch (Exception e) {
            log("setting-set: " + e);
            return false;
        }
    }

    static String join(String[] a) {
        StringBuilder b = new StringBuilder();
        for (String s : a) b.append(b.length() == 0 ? "" : " ").append(s);
        return b.toString();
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
    static Integer[] outsideF(long since) { return outsideF(since, false); }

    static Integer[] outsideF(long since, boolean quiet) {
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
        if (!quiet && (ui != null || telematics != null)) log("outside: dashboard " + ui + "F, telematics " + telematics + "F");
        return new Integer[] {ui, telematics};
    }

    static String shownTemp = null;

    /** the current outside temperature (°F) for the app's screen, car on or not; empty with no reading. Written only when it changes */
    static void publishTemp(Boolean ign, long since) {
        String v = "";
        {
            Integer f = null;
            if (HMGAPI) {
                String t = vehicle("outside_temp_f");
                try { if (t != null) f = Math.round(Float.parseFloat(t)); } catch (NumberFormatException e) { /* none yet */ }
            } else {
                // climate control's own reading (sent when we register, and on change) first;
                // the car's log only when it hasn't sent one
                listenDatc();
                if (datcF != Integer.MIN_VALUE) f = datcF;
                else {
                    Integer[] r = outsideF(since, true);
                    f = r[0] != null ? r[0] : r[1];
                }
            }
            if (f != null) v = String.valueOf(f);
            else if (shownTemp != null) v = shownTemp;   // no new reading: keep the last one
        }
        // written when it changes, and again every minute: the screen's copy can be missing (the app's
        // folder didn't exist yet, an update cleared it) or overwritten
        if (v.equals(shownTemp) && SystemClock.elapsedRealtime() - tempWritten < 60000 && (HMGAPI || new File(APP, "outside.txt").isFile())) return;
        if (HMGAPI ? hmgapiPut("outside_f", v) : writeApp("outside.txt", v)) { shownTemp = v; tempWritten = SystemClock.elapsedRealtime(); }
    }

    static String shownState = null;
    static long stateWritten, tempWritten;

    /** what the seats and wheel are doing now, for the app's "Current": "driver,passenger,wheel". Written only when it changes */
    static void publishState(Boolean ign) {
        String v = "";
        {   // car on or not: whatever the car answers
            String drv, ast, whl;
            if (HMGAPI) {
                drv = vehicle("seat_state.driver");
                ast = vehicle("seat_state.passenger");
                whl = vehicle("wheel_heat");
                if (whl != null) {   // on only when positive: the car sends 0 or -1 for off
                    try { whl = Integer.parseInt(whl.trim()) > 0 ? "1" : "0"; } catch (NumberFormatException e) { whl = null; }
                }
            } else {
                drv = step(bcm("getDrvSeatHeatState"));
                ast = step(bcm("getAstSeatHeatState"));
                listenBcm();
                int w = wheelPush;
                whl = w == Integer.MIN_VALUE ? null : (w > 0 ? "1" : "0");   // 0 and -1 are both off
            }
            v = step(drv) + "," + step(ast) + "," + (whl == null ? "" : whl);
        }
        if (v.equals(shownState) && SystemClock.elapsedRealtime() - stateWritten < 60000 && (HMGAPI || new File(APP, "now.txt").isFile())) return;
        if (HMGAPI ? hmgapiPut("now", v) : writeApp("now.txt", v)) { shownState = v; stateWritten = SystemClock.elapsedRealtime(); }
    }

    // ---- NEMESIS only: values the car only pushes to listeners ----

    /** the wheel heat from body control's last heating status push (0 off); MIN_VALUE: not heard yet */
    static volatile int wheelPush = Integer.MIN_VALUE;
    /** the outside temperature (°F) from climate control's last status push; MIN_VALUE: none yet */
    static volatile int datcF = Integer.MIN_VALUE;

    /** one registration with a car service: the service's binder and our listener */
    static final class Push {
        IBinder svc;
        android.os.Binder listener;
        String failure;
    }

    interface Got { void got(Parcel data) throws Exception; }

    static final Push bcmPush = new Push(), datcPush = new Push();

    /** body control's heating status (onRemoteTeleHeatingStatusChanged: wheel, defogger) */
    static void listenBcm() {
        listen(bcmPush, serviceName("BCM_SERVICE", "com.hkmc.micom.bcm"), "com.hkmc.bcm", "BCM",
                "onRemoteTeleHeatingStatusChanged", new Got() {
            @Override public void got(Parcel d) {
                int w = d.readInt();
                if (wheelPush != w) log("steering wheel heat: " + w);
                wheelPush = w;
            }
        });
    }

    /** climate control's status (onDatcStatus: a DatcStatus, sent on registration and on change) */
    static void listenDatc() {
        listen(datcPush, serviceName("DATC_SERVICE", "com.hkmc.micom.datc"), "com.hkmc.datc", "DATC",
                "onDatcStatus", new Got() {
            @Override public void got(Parcel d) throws Exception {
                if (d.readInt() == 0) return;   // no status
                Class<?> c = Class.forName("com.hkmc.datc.DatcStatus");
                Object st = ((android.os.Parcelable.Creator<?>) c.getField("CREATOR").get(null)).createFromParcel(d);
                float f = (Float) c.getMethod("getAmbientTempF").invoke(st);
                if (Math.abs(f + 40f) <= 0.05f) return;   // -40: climate control's "no reading yet"
                int v = Math.round(f);
                if (datcF != v) log("outside temperature (climate control): " + v + "F");
                datcF = v;
            }
        });
    }

    /**
     * Registers a listener with a car service (again when its service restarted): a plain binder
     * handed over through the car's own I<Name>Listener proxy, by register<Name>Listener(listener,
     * binder). It reads only the one callback and acknowledges every other.
     */
    static void listen(Push p, String service, String pkg, String name, String callback, final Got got) {
        try {
            IBinder b = binder(service);
            if (b == null) return;
            if (p.listener != null && b == p.svc && b.isBinderAlive()) return;
            final String iface = pkg + ".I" + name + "Listener";
            java.lang.reflect.Field f = Class.forName(iface + "$Stub").getDeclaredField("TRANSACTION_" + callback);
            f.setAccessible(true);
            final int code = f.getInt(null);
            android.os.Binder l = new android.os.Binder() {
                { attachInterface(null, iface); }   // no local interface: asInterface wraps it in the car's proxy
                @Override protected boolean onTransact(int c, Parcel data, Parcel reply, int flags) {
                    if (c == INTERFACE_TRANSACTION) {
                        if (reply != null) reply.writeString(iface);
                        return true;
                    }
                    if (c == code) {
                        try {
                            data.enforceInterface(iface);
                            got.got(data);
                        } catch (Throwable t) { log(iface + ": " + t); }
                    }
                    if (reply != null) acknowledge(data, reply);
                    return true;
                }
            };
            Object proxy = Class.forName(iface + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, l);
            String si = pkg + ".I" + name + "Service";
            Object svc = Class.forName(si + "$Stub").getMethod("asInterface", IBinder.class).invoke(null, b);
            Class.forName(si).getMethod("register" + name + "Listener", Class.forName(iface), IBinder.class).invoke(svc, proxy, l);
            p.svc = b;
            p.listener = l;
            p.failure = null;
            log("listening to " + si + " (" + callback + ")");
        } catch (Throwable t) {
            String m = t instanceof java.lang.reflect.InvocationTargetException ? String.valueOf(t.getCause()) : String.valueOf(t);
            if (!m.equals(p.failure)) log("can't listen to " + pkg + " " + name + ": " + m);
            p.failure = m;
        }
    }

    /**
     * Answers a callback the car is waiting on. Some of IBCMListener's callbacks have an "out" array:
     * the caller sends only its length, as the last int, and reads an array that long back (a reply
     * without one makes the car's service throw). Others never read past the no-exception mark.
     */
    static void acknowledge(Parcel data, Parcel reply) {
        reply.writeNoException();
        int end = data.dataSize();
        if (end < 4) return;
        data.setDataPosition(end - 4);
        int n = data.readInt();
        if (n >= 0 && n <= 65536) reply.writeByteArray(new byte[n]);
    }

    /** a climate step 2-8 as text, else empty (unknown) */
    static String step(Integer n) { return n != null && n >= 2 && n <= 8 ? String.valueOf(n) : ""; }

    static String step(String n) {
        try { return n == null ? "" : step(Integer.valueOf(n.trim())); } catch (NumberFormatException e) { return ""; }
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

    /**
     * NEMESIS only: a copy of the app's settings that an update doesn't wipe. NEMESIS updates a package
     * by uninstalling the old app (pm uninstall clears its data folder) and installing the new one, so
     * the service keeps settings.properties here and puts it back when the app's copy is gone.
     */
    static final File KEEP = new File("/data/local/deflight-comfort/settings.properties");

    static void keepSettings() {
        if (HMGAPI) return;
        try {
            File live = new File(APP, "settings.properties");
            if (live.isFile()) {
                byte[] b = readAll(live);
                if (b.length > 0 && !java.util.Arrays.equals(b, KEEP.isFile() ? readAll(KEEP) : null)) {
                    KEEP.getParentFile().mkdirs();
                    File tmp = new File(KEEP.getPath() + ".tmp");
                    FileOutputStream out = new FileOutputStream(tmp);
                    try { out.write(b); } finally { out.close(); }
                    tmp.renameTo(KEEP);
                }
                return;
            }
            File data = APP.getParentFile();   // /data/data/com.deflight.comfort: there once the app is installed
            if (!KEEP.isFile() || !data.isDirectory()) return;
            int uid = owner(data);
            if (uid < 0) return;
            if (!APP.isDirectory()) {
                APP.mkdirs();
                chown(APP, uid);
                APP.setExecutable(true, false);
            }
            File tmp = new File(APP, "settings.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try { out.write(readAll(KEEP)); } finally { out.close(); }
            chown(tmp, uid);
            tmp.renameTo(live);
            log("settings put back after an update");
        } catch (Throwable t) {
            log("keeping the settings: " + t);
        }
    }

    static byte[] readAll(File f) throws IOException {
        FileInputStream in = new FileInputStream(f);
        try {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        } finally { in.close(); }
    }

    /** a file's owner uid (libcore on KitKat), or -1 */
    static int owner(File f) {
        try {
            Object os = Class.forName("libcore.io.Libcore").getField("os").get(null);
            Object st = os.getClass().getMethod("stat", String.class).invoke(os, f.getPath());
            return st.getClass().getField("st_uid").getInt(st);
        } catch (Throwable t) {
            return -1;
        }
    }

    static void chown(File f, int uid) throws Exception {
        Object os = Class.forName("libcore.io.Libcore").getField("os").get(null);
        os.getClass().getMethod("chown", String.class, int.class, int.class).invoke(os, f.getPath(), uid, uid);
    }

    static Properties settings() {
        Properties p = new Properties();
        if (HMGAPI) {
            org.json.JSONObject o = hmgapiSettings();
            for (java.util.Iterator<?> i = o.keys(); i.hasNext(); ) {
                String k = (String) i.next();
                p.setProperty(k, o.optString(k));
            }
            return p;
        }
        try {
            FileInputStream in = new FileInputStream(new File(APP, "settings.properties"));
            try { p.load(in); } finally { in.close(); }
        } catch (IOException e) { /* the defaults */ }
        return p;
    }

    static boolean on(Properties p, String k, boolean d) {
        String v = p.getProperty(k);
        return v == null || v.trim().length() == 0 ? d : "true".equals(v.trim());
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

    /** what happened at a start: the log (comfort.log, or the service's log in the HMG-API app) */
    static void status(String s) {
        log(s);
    }

    /** a file in the app's folder, readable by the app */
    static boolean writeApp(String name, String text) {
        if (!APP.isDirectory()) return false;
        File f = new File(APP, name);
        try {
            FileOutputStream out = new FileOutputStream(f);
            try { out.write(text.getBytes("UTF-8")); } finally { out.close(); }
            f.setReadable(true, false);
            return true;
        } catch (IOException e) {
            log(name + ": " + e);
            return false;
        }
    }

    static synchronized void log(String s) {
        System.out.println(TIME.format(new Date()) + " " + s);
        System.out.flush();
    }
}

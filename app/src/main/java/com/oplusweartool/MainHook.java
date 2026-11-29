package com.oplusweartool;

import android.app.Activity;
import android.app.Service;
import android.app.job.JobParameters;
import android.content.Context;
import android.content.Intent;
import android.app.Notification;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * OPlus Wear Tool - LSPosed module part.
 *
 * All toggles default to OFF. Each hook checks a persist.owt.* property at
 * event time, so flipping a toggle in the app takes effect immediately without
 * re-enabling the module. Property "1" = block/turn off the feature.
 *
 *   persist.owt.charginganim  - disable charging animation
 *   persist.owt.chargingsound - disable charging sound
 *   persist.owt.faceicons     - hide watchface status icons (BT off / phone disconnected)
 *   persist.owt.wristoff      - disable wrist-down (screen off on wrist down)
 *   persist.owt.volwarn       - disable headphone high-volume warning
 *   persist.owt.covermode    - palm-cover behavior: 0=none, 1=sleep only, 2=sleep+home (default)
 *   persist.owt.lowbattery    - suppress low-battery warning
 *   persist.owt.poweremergency - remove emergency entries from power menu
 *   persist.owt.updateblock   - block GMS system-update (IntentOperation + RecoverySystem/UpdateEngine)
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "[OPlusWearTool]";

    private static final String PKG_OPLUS_SYSUI = "com.oplus.wearable.sysui";
    private static final String PKG_GOOGLE_SYSUI = "com.google.android.apps.wearable.systemui";
    private static final String PKG_GMS = "com.google.android.gms";
    private static final String PKG_FRAMEWORK = "android";
    private static final String PKG_SETTINGS = "com.google.android.apps.wearable.settings";

    private static final String KEY_CHARGING_EXPERIENCE_ENABLED =
            "com.google.android.clockwork.sysui.charging.ENABLE_CHARGING_EXPERIENCE";
    private static final String WINDOW_TITLE_CHARGING = "SysUI.Charging";

    // ===================== palm-cover: cover-window marker =====================
    // The cover flow (BES2700 -> MCU) reaches Android through several independent
    // channels: a COVER_HAND_COMPLETE broadcast, a direct goToSleep(reason=6), and
    // (per decompile) MCU intents into the launcher activity (Lob/c.onNewIntent)
    // that trigger AllAppsContainerView.launchAllApps = "return home". All of them
    // happen within milliseconds of each other, so once ANY cover signal is seen we
    // open a short "cover window". Within that window we block the remaining
    // return-home channels (startActivity / moveTaskToBack / injected HOME keys).
    // Normal crown/home presses are unaffected because they arrive outside the window.
    private static volatile long sCoverMs = 0L;

    private static boolean coverWindow() {
        return android.os.SystemClock.elapsedRealtime() - sCoverMs < 2500;
    }

    private static void markCover() {
        sCoverMs = android.os.SystemClock.elapsedRealtime();
    }

    /** Palm-cover mode: 0 = no reaction, 1 = sleep only (no home), 2 = sleep + home (default). */
    private static int coverMode() {
        try {
            Class<?> sp = XposedHelpers.findClass("android.os.SystemProperties", null);
            String v = String.valueOf(
                    XposedHelpers.callStaticMethod(sp, "get", "persist.owt.covermode", ""));
            if ("0".equals(v)) return 0;
            if ("1".equals(v)) return 1;
            return 2;
        } catch (Throwable t) {
            return 2;
        }
    }

    // ===================== hook-point existence audit =====================
    // Reflectively checks every fixed hook target against the live firmware and
    // reports only the points that are missing. Grep the module log for
    // "AUDIT MISSING"; no output means every hook point exists.
    private int auditMissing = 0;

    private void auditReport(ClassLoader cl, String desc) {
        auditMissing++;
        XposedBridge.log(TAG + " AUDIT MISSING: " + desc);
    }

    private boolean classExists(ClassLoader cl, String cn) {
        try {
            Class.forName(cn, false, cl);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean methodExists(ClassLoader cl, String cn, String mn, Class<?>... pts) {
        try {
            Class.forName(cn, false, cl).getDeclaredMethod(mn, pts);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean methodExistsStr(ClassLoader cl, String cn, String mn, String... paramCn) {
        try {
            Class<?> c = Class.forName(cn, false, cl);
            Class<?>[] pts = new Class<?>[paramCn.length];
            for (int i = 0; i < paramCn.length; i++) {
                pts[i] = Class.forName(paramCn[i], false, cl);
            }
            c.getDeclaredMethod(mn, pts);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean methodNameExists(ClassLoader cl, String cn, String namePart) {
        try {
            Class<?> c = Class.forName(cn, false, cl);
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                if (m.getName().toLowerCase().contains(namePart)) return true;
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean fieldExists(ClassLoader cl, String cn, String fn) {
        try {
            Class.forName(cn, false, cl).getDeclaredField(fn);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void auditFramework(ClassLoader cl) {
        auditMissing = 0;
        String[][] dyn = {
                {"com.android.server.power.PowerManagerService", "sleep"},
                {"com.android.server.wm.WindowManagerService", "addwindow"},
                {"com.android.server.am.ActivityManagerService", "broadcastintent"},
                {"com.android.server.wm.ActivityTaskManagerService", "startactivity"},
        };
        for (String[] d : dyn) {
            if (!classExists(cl, d[0])) {
                auditReport(cl, "class " + d[0]);
            } else if (!methodNameExists(cl, d[0], d[1])) {
                auditReport(cl, d[0] + " method *" + d[1] + "*");
            }
        }
        XposedBridge.log(TAG + (auditMissing == 0
                ? "AUDIT OK in system framework"
                : "AUDIT " + auditMissing + " MISSING in system framework"));
    }

    private void auditOplus(ClassLoader cl) {
        auditMissing = 0;
        if (!methodExists(cl, "android.app.SharedPreferencesImpl", "getBoolean",
                String.class, boolean.class)) {
            auditReport(cl, "SharedPreferencesImpl.getBoolean(String,boolean)");
        }
        if (!methodExists(cl, "android.view.View", "setKeepScreenOn", boolean.class)) {
            auditReport(cl, "View.setKeepScreenOn(boolean)");
        }
        if (!classExists(cl, "de.k")) {
            auditReport(cl, "class de.k");
        } else if (classExists(cl, "de.j")) {
            try {
                Class<?> deJ = Class.forName("de.j", false, cl);
                if (!methodExists(cl, "de.k", "c", deJ, boolean.class)) {
                    auditReport(cl, "de.k.c(de.j,boolean)");
                }
            } catch (Throwable t) {
                auditReport(cl, "de.k.c(de.j,boolean)");
            }
        }
        if (!classExists(cl, "de.j")) {
            auditReport(cl, "class de.j");
        } else {
            if (!fieldExists(cl, "de.j", "r")) auditReport(cl, "de.j field r");
            if (!fieldExists(cl, "de.j", "A")) auditReport(cl, "de.j field A");
        }
        if (!classExists(cl, "bc.c")) {
            auditReport(cl, "class bc.c");
        } else if (!methodExists(cl, "bc.c", "e")) {
            auditReport(cl, "bc.c.e()");
        }
        XposedBridge.log(TAG + (auditMissing == 0
                ? "AUDIT OK in oplus sysui"
                : "AUDIT " + auditMissing + " MISSING in oplus sysui"));
    }

    private void auditGoogle(ClassLoader cl) {
        auditMissing = 0;
        if (!methodExists(cl, "android.app.SharedPreferencesImpl", "getBoolean",
                String.class, boolean.class)) {
            auditReport(cl, "SharedPreferencesImpl.getBoolean(String,boolean)");
        }
        String provider = "com.google.android.clockwork.systemui.statusbar.WearGlobalActionsProvider";
        String emergencyBase = provider + "$EmergencyAction";
        String holder = "com.google.android.clockwork.systemui.statusbar.WearMaterialGlobalActionsViewHolder";
        String action = "com.google.android.clockwork.systemui.statusbar.WearGlobalAction";
        if (!classExists(cl, emergencyBase)) {
            auditReport(cl, "class " + emergencyBase);
        }
        if (!classExists(cl, provider)) {
            auditReport(cl, "class " + provider);
        } else if (!methodExistsStr(cl, provider, "addAction", holder, action)) {
            auditReport(cl, provider + ".addAction(...)");
        }
        String snap = "com.android.systemui.power.BatteryStateSnapshot";
        String powerUi = "com.android.systemui.power.PowerUI";
        if (!classExists(cl, snap)) {
            auditReport(cl, "class " + snap);
        }
        if (!classExists(cl, powerUi)) {
            auditReport(cl, "class " + powerUi);
        } else {
            if (!methodExistsStr(cl, powerUi, "maybeShowHybridWarning", snap, snap)) {
                auditReport(cl, "PowerUI.maybeShowHybridWarning(snap,snap)");
            }
            if (!methodExistsStr(cl, powerUi, "shouldShowLowBatteryWarning", snap, snap)) {
                auditReport(cl, "PowerUI.shouldShowLowBatteryWarning(snap,snap)");
            }
        }
        XposedBridge.log(TAG + (auditMissing == 0
                ? "AUDIT OK in google sysui"
                : "AUDIT " + auditMissing + " MISSING in google sysui"));
    }

    private void auditSettings(ClassLoader cl) {
        auditMissing = 0;
        String tips = "com.google.android.clockwork.settings.sound.HeyHeadsetVolumeTipsActivity";
        if (!classExists(cl, tips)) {
            auditReport(cl, "class " + tips);
        } else if (!methodExists(cl, tips, "onCreate", Bundle.class)) {
            auditReport(cl, tips + ".onCreate(Bundle)");
        }
        String mainFrag = "com.google.android.clockwork.settings.MainSettingsActivity$MainSettingsFragment";
        if (!classExists(cl, mainFrag)) {
            auditReport(cl, "class " + mainFrag);
        } else if (!methodExists(cl, mainFrag, "onCreatePreferences", Bundle.class, String.class)) {
            auditReport(cl, mainFrag + ".onCreatePreferences(Bundle,String)");
        }
        XposedBridge.log(TAG + (auditMissing == 0
                ? "AUDIT OK in settings"
                : "AUDIT " + auditMissing + " MISSING in settings"));
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        String pkg = lpparam.packageName;
        if (PKG_OPLUS_SYSUI.equals(pkg)) {
            XposedBridge.log(TAG + " loaded in " + pkg);
            hookChargingPreference(lpparam);
            hookKeepScreenOnStrip(lpparam);
            hookFaceIcons(lpparam);
            hookLowBatteryOplus(lpparam);
            auditOplus(lpparam.classLoader);

        } else if (PKG_GOOGLE_SYSUI.equals(pkg)) {
            XposedBridge.log(TAG + " loaded in " + pkg);
            hookChargingPreference(lpparam);
            hookLowBatteryGoogle(lpparam);
            hookEmergencyMenu(lpparam);
            auditGoogle(lpparam.classLoader);
        } else if (PKG_SETTINGS.equals(pkg)) {
            XposedBridge.log(TAG + " loaded in " + pkg);
            hookHeyVolumeTips(lpparam);
            hookHideSystemUpdateEntry(lpparam);
            auditSettings(lpparam.classLoader);
        } else if (PKG_GMS.equals(pkg)) {
            XposedBridge.log(TAG + " loaded in " + pkg);
            hookSystemUpdate(lpparam);
            auditGms(lpparam.classLoader);
        } else if (PKG_FRAMEWORK.equals(pkg)) {
            XposedBridge.log(TAG + " loaded in system framework");
            hookSystemWindowBlock(lpparam);
            hookGoToSleepFlag(lpparam);
            hookCoverBroadcastBlock(lpparam);
            hookCoverWindowKill(lpparam);
            auditFramework(lpparam.classLoader);
        }
    }

    // ===================== sleep blocking (system_server) =====================
    // This OPPO fork's PowerManagerService has DIFFERENT signatures than AOSP
    // (goToSleepInternal[long,int,int] threw NoSuchMethodError), so discover the
    // real overloads reflectively and hook every *sleep* method dynamically.
    // Measured mapping on this firmware: wrist-down=reason 1, palm-cover=reason 6,
    // timeout=reason 2 (sleepPowerGroupLocked, left untouched).

    private void hookGoToSleepFlag(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> pms = XposedHelpers.findClass("com.android.server.power.PowerManagerService",
                    lp.classLoader);
            StringBuilder sb = new StringBuilder();
            for (java.lang.reflect.Method m : pms.getDeclaredMethods()) {
                if (!m.getName().toLowerCase().contains("sleep")) continue;
                if (m.getName().startsWith("$$Nest") || m.getName().startsWith("get")) continue;
                sb.append("  ").append(m.getName()).append("(");
                Class<?>[] pts = m.getParameterTypes();
                for (int i = 0; i < pts.length; i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(pts[i].getName());
                }
                sb.append(")\n");
            }
            XposedBridge.log(TAG + " PowerManagerService sleep methods:\n" + sb);

            for (java.lang.reflect.Method m : pms.getDeclaredMethods()) {
                if (!m.getName().toLowerCase().contains("sleep")) continue;
                if (m.getName().startsWith("$$Nest") || m.getName().startsWith("get")) continue;
                final String mName = m.getName();
                Class<?>[] pts = m.getParameterTypes();
                Object[] params = new Object[pts.length + 1];
                System.arraycopy(pts, 0, params, 0, pts.length);
                params[pts.length] = new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        try {
                            Object[] a = param.args;
                            int reason = -1, flags = -1;
                            // OPPO fork: goToSleepInternal(IntArray, long, int, int)
                            if (a.length >= 3 && a[2] instanceof Integer) {
                                reason = (Integer) a[2];
                                if (a.length >= 4 && a[3] instanceof Integer) {
                                    flags = (Integer) a[3];
                                }
                            } else if (a.length >= 2 && a[1] instanceof Integer) {
                                reason = (Integer) a[1];
                                if (a.length >= 3 && a[2] instanceof Integer) {
                                    flags = (Integer) a[2];
                                }
                            }
                            // Suppress noise: only log/process calls that carry a
                            // parseable reason or flags (the all-sleep* net pulls in
                            // high-frequency helper methods that flood the log).
                            if (reason < 0 && flags < 0) return;
                            // Measured on this firmware: wrist-down sleep arrives as
                            // reason=1, palm-cover sleep as reason=6, timeout as reason=2.
                            boolean wristOn = enabled("persist.owt.wristoff");
                            if (wristOn && reason == 1) {
                                param.setResult(null); // skip the sleep entirely
                            } else if (reason == 6) {
                                // palm-cover sleep. Always open the cover window (used to
                                // gate the home return). Mode 0 suppresses the sleep;
                                // mode 1/2 let it happen.
                                markCover();
                                if (coverMode() == 0) param.setResult(null);
                            }
                        } catch (Throwable ignore) {
                        }
                    }
                };
                XposedHelpers.findAndHookMethod("com.android.server.power.PowerManagerService",
                        lp.classLoader, m.getName(), params);
            }
            XposedBridge.log(TAG + " goToSleep dynamic hooks installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " goToSleep flag hook failed: " + t);
        }
    }

    /** Hook every declared overload whose name contains nameFilter (runtime-proof). */
    private void hookAllOverloads(String className, ClassLoader cl, String nameFilter,
                                  XC_MethodHook callback) {
        try {
            Class<?> c = XposedHelpers.findClass(className, cl);
            int n = 0;
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                if (!m.getName().toLowerCase().contains(nameFilter)) continue;
                Class<?>[] pts = m.getParameterTypes();
                Object[] params = new Object[pts.length + 1];
                System.arraycopy(pts, 0, params, 0, pts.length);
                params[pts.length] = callback;
                XposedHelpers.findAndHookMethod(className, cl, m.getName(), params);
                n++;
            }
            XposedBridge.log(TAG + " hooked " + n + " overloads of '" + nameFilter
                    + "' on " + className);
        } catch (Throwable t) {
            XposedBridge.log(TAG + " hookAllOverloads failed " + className + ": " + t);
        }
    }

    /** Cross-process toggle read: persist.owt.<key> == "1" means feature blocked. */

    private static boolean enabled(String key) {
        try {
            Class<?> sp = XposedHelpers.findClass("android.os.SystemProperties", null);
            Object v = XposedHelpers.callStaticMethod(sp, "get", key, "0");
            return "1".equals(String.valueOf(v));
        } catch (Throwable t) {
            return false;
        }
    }

    // ===================== charging animation =====================

    private void hookChargingPreference(XC_LoadPackage.LoadPackageParam lp) {
        try {
            XposedHelpers.findAndHookMethod("android.app.SharedPreferencesImpl", lp.classLoader,
                    "getBoolean", String.class, boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            String key = (String) param.args[0];
                            if (KEY_CHARGING_EXPERIENCE_ENABLED.equals(key) && enabled("persist.owt.charginganim")) {
                                param.setResult(false);
                            } else if (enabled("persist.owt.chargingsound")
                                    && ("should_play_charging_sound".equals(key)
                                    || "wear_charging_sounds_enabled".equals(key)
                                    || "pref_chargingSounds".equals(key))) {
                                param.setResult(false);
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + " charging pref hook failed: " + t);
        }
    }

    // ===================== charging window kill (system_server, ultimate) =====================
    // The charging animation on this firmware is a SYSTEM WINDOW titled
    // "SysUI.Charging" (seen in dumpsys: mCurrentFocus=Window{... SysUI.Charging}).
    // Client-side WindowManagerGlobal.addView hooks did not catch it (the window
    // is likely added directly by system_server). WindowManagerService.addWindow
    // is the single chokepoint every window (from any process) passes through.
    private void hookSystemWindowBlock(XC_LoadPackage.LoadPackageParam lp) {
        try {
            XC_MethodHook cb = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!enabled("persist.owt.charginganim")) return;
                    try {
                        for (Object o : param.args) {
                            WindowManager.LayoutParams lp2 = null;
                            if (o instanceof WindowManager.LayoutParams) {
                                lp2 = (WindowManager.LayoutParams) o;
                            } else if (o != null) {
                                try {
                                    Object attrs = o.getClass().getMethod("getAttrs").invoke(o);
                                    if (attrs instanceof WindowManager.LayoutParams) {
                                        lp2 = (WindowManager.LayoutParams) attrs;
                                    }
                                } catch (Throwable ignore) {
                                }
                            }
                            if (lp2 != null) {
                                CharSequence title = lp2.getTitle();
                                if (title != null && title.toString().contains(WINDOW_TITLE_CHARGING)) {
                                    param.setResult(0);
                                    return;
                                }
                            }
                        }
                    } catch (Throwable ignore) {
                    }
                }
            };
            hookAllOverloads("com.android.server.wm.WindowManagerService",
                    lp.classLoader, "addwindow", cb);
            XposedBridge.log(TAG + " system window-block hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " charging window-system hook failed: " + t);
        }
    }

    // ===================== power-menu emergency item (google sysui) =====================
    // The power-menu actions are built in WearGlobalActionsProvider$4.handleMessage
    // and every item is appended through addAction(holder, WearGlobalAction).
    // Skipping actions that extend EmergencyAction removes the emergency call /
    // dial / SOS / emergency-info items from the menu without touching the rest.
    private void hookEmergencyMenu(XC_LoadPackage.LoadPackageParam lp) {
        try {
            final Class<?> emergencyBase = XposedHelpers.findClass(
                    "com.google.android.clockwork.systemui.statusbar.WearGlobalActionsProvider$EmergencyAction",
                    lp.classLoader);
            XposedHelpers.findAndHookMethod(
                    "com.google.android.clockwork.systemui.statusbar.WearGlobalActionsProvider",
                    lp.classLoader, "addAction",
                    "com.google.android.clockwork.systemui.statusbar.WearMaterialGlobalActionsViewHolder",
                    "com.google.android.clockwork.systemui.statusbar.WearGlobalAction",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!enabled("persist.owt.poweremergency")) return;
                            try {
                                Object act = param.args[1];
                                if (act == null) return;
                                Class<?> c = act.getClass();
                                while (c != null) {
                                    if (c == emergencyBase) {
                                        param.setResult(null);
                                        return;
                                    }
                                    c = c.getSuperclass();
                                }
                            } catch (Throwable ignore) {
                            }
                        }
                    });
            XposedBridge.log(TAG + " emergency-menu hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " emergency-menu hook failed: " + t);
        }
    }

    // ===================== charging keep-screen-on strip (oplus sysui) =====================
    // With the charging animation window gone (addWindow chokepoint), the
    // charging-mode SysUiActivity still holds the screen on via
    // View.setKeepScreenOn(true) - so the screen never times out while charging.
    // Strip it at the single source (View.setKeepScreenOn) for the SysUiActivity
    // view tree only. WatchFaceService and all other view trees are untouched.
    private void hookKeepScreenOnStrip(XC_LoadPackage.LoadPackageParam lp) {
        try {
            XposedHelpers.findAndHookMethod("android.view.View", lp.classLoader,
                    "setKeepScreenOn", boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!enabled("persist.owt.charginganim")) return;
                            if (!(Boolean) param.args[0]) return; // only strip "keep on"
                            try {
                                View v = (View) param.thisObject;
                                android.content.Context ctx = v.getContext();
                                if (ctx instanceof Activity) {
                                    String cn = ctx.getClass().getName();
                                    if (cn != null && cn.contains("SysUiActivity")) {
                                        param.setResult(null); // don't keep screen on
                                    }
                                }
                            } catch (Throwable ignore) {
                            }
                        }
                    });
            XposedBridge.log(TAG + " keep-screen-on strip installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " keep-screen-on strip failed: " + t);
        }
    }

    // ===================== watchface status icons =====================
    // Reference: WearStatusIconHider - de.k.c(de.j, boolean) hides
    // de.j.r (phone disconnected) and de.j.A (bluetooth off) when shown.
    private void hookFaceIcons(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> iconCtrl = XposedHelpers.findClass("de.k", lp.classLoader);
            Class<?> iconType = XposedHelpers.findClass("de.j", lp.classLoader);
            Object phoneDisconnected = XposedHelpers.getStaticObjectField(iconType, "r");
            Object bluetoothOff = XposedHelpers.getStaticObjectField(iconType, "A");
            XposedHelpers.findAndHookMethod(iconCtrl, "c", iconType, boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!enabled("persist.owt.faceicons")) return;
                            boolean show = (Boolean) param.args[1];
                            if (!show) return;
                            Object icon = param.args[0];
                            if (icon == phoneDisconnected || icon == bluetoothOff) {
                                param.args[1] = false;
                            }
                        }
                    });
            XposedBridge.log(TAG + " face icon hooks installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " face icon hook failed: " + t);
        }
    }

    // ===================== wrist-down screen off =====================
    // Real path on this firmware: WristGestureDetectorController.onGesture(GestureEvent)
    // injects a SLEEP keyevent for GESTURE DOWN / GESTURE UNGAZE.

    // ===================== OPPO gaze-based wrist handling (oplus sysui) =====================
    // OPPO port of the gaze classifier: Ld4/k listens to the wrist-aware accelerometer,
    // Ld4/i holds the looking state; Ld4/i.c() BLOCKS until the user is "looking" and
    // returns whether they are - the watch face sleeps when it returns false (wrist down).

    // ===================== palm-cover: broadcast-level kill (system_server) =====================
    // The cover handlers live in a child classloader (Lvc/a, Lge/z, Lxc/a, Led/h all
    // ClassNotFound in the app classloader), so class hooks cannot reach them.
    // But the cover signals (heytap.intent.action.HAND_COVER / COVER_HAND_COMPLETE)
    // are broadcasts that must pass through system_server's broadcast dispatch.
    // Block them there by action, regardless of which classloader the receiver is in.
    private void hookCoverBroadcastBlock(XC_LoadPackage.LoadPackageParam lp) {
        try {
            XC_MethodHook cb = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Intent it = null;
                        for (Object o : param.args) {
                            if (o instanceof Intent) {
                                it = (Intent) o;
                                break;
                            }
                        }
                        if (it == null) return;
                        String action = it.getAction();
                        if (action == null) return;
                        if (!action.contains("COVER") && !action.contains("cover")) return;
                        markCover(); // cover signal seen: open the cover window
                        if (coverMode() == 0) {
                            param.setResult(0); // mode 0: swallow the cover broadcast
                        }
                    } catch (Throwable ignore) {
                    }
                }
            };
            hookAllOverloads("com.android.server.am.ActivityManagerService",
                    lp.classLoader, "broadcastintent", cb);
            XposedBridge.log(TAG + " cover broadcast block installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " cover broadcast block failed: " + t);
        }
    }

    // ===================== palm-cover: cover-window kill (system_server) =====================
    // Decompiled cover chain on this firmware: the MCU (BES2700) tells the launcher
    // activity to come home via startActivity intents and/or moveTaskToBack, plus the
    // COVER_HAND_COMPLETE broadcast and a direct goToSleep(reason=6) — none of which
    // are finish/moveTaskToFront. We open a 2.5s cover window when any cover signal
    // is seen (broadcast or reason=6 sleep) and, inside that window, kill the
    // remaining home-return channels: ATMS startActivity / moveTaskToBack /
    // injected HOME key. Normal presses are outside the window and pass through.
    // ===================== palm-cover: home-start kill (system_server) =====================
    // Decompiled cover chain on this firmware: the MCU (BES2700) triggers the cover
    // flow, which ends in the launcher activity being started with an
    // ACTION_MAIN / CATEGORY_HOME intent (verified: cover fires startActivity MAIN
    // while the cover-window is open; app launches use explicit components and pass).
    // We open a 2.5s window when any cover signal is seen (broadcast or reason=6
    // sleep) and, inside that window, block ONLY home starts. Normal presses and
    // app launches are outside the window / use components, so they pass through.
    private void hookCoverWindowKill(XC_LoadPackage.LoadPackageParam lp) {
        try {
            XC_MethodHook homeCb = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Intent it = null;
                        for (Object o : param.args) {
                            if (o instanceof Intent) {
                                it = (Intent) o;
                                break;
                            }
                        }
                        if (it == null) return;
                        boolean win = coverWindow();
                        boolean home = "android.intent.action.MAIN".equals(it.getAction())
                                || (it.getCategories() != null
                                && it.getCategories().contains("android.intent.category.HOME"));
                        // Block the home return in mode 0 (no reaction) and mode 1
                        // (sleep only). Mode 2 lets the default home return happen.
                        if (win && home && coverMode() < 2) {
                            param.setResult(null);
                        }
                    } catch (Throwable ignore) {
                    }
                }
            };
            hookAllOverloads("com.android.server.wm.ActivityTaskManagerService",
                    lp.classLoader, "startactivity", homeCb);
            XposedBridge.log(TAG + " cover-window home-start kill installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " cover-window home-start kill failed: " + t);
        }
    }

    // ===================== headset volume tips (wearable.settings) =====================
    // The headset high-volume warning on this firmware is a HeyTap-customized
    // ACTIVITY (not the AOSP SafetyWarningDialog, which does not exist in this
    // build): com.google.android.clockwork.settings.sound.HeyHeadsetVolumeTipsActivity
    // in com.google.android.apps.wearable.settings (seen in window dump when a BT
    // headset is connected). Kill it at the lifecycle level.
    private void hookHeyVolumeTips(XC_LoadPackage.LoadPackageParam lp) {
        try {
            XposedHelpers.findAndHookMethod(
                    "com.google.android.clockwork.settings.sound.HeyHeadsetVolumeTipsActivity",
                    lp.classLoader, "onCreate", Bundle.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!enabled("persist.owt.volwarn")) return;
                            try {
                                ((Activity) param.thisObject).finish();
                            } catch (Throwable ignore) {
                            }
                        }
                    });
            XposedBridge.log(TAG + " heytap volume tips onCreate hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " heytap volume tips onCreate hook failed: " + t);
        }
    }

    /** Hide the "system update" entry in the main settings list. settings-process-only. */
    private void hookHideSystemUpdateEntry(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> frag = XposedHelpers.findClass(
                    "com.google.android.clockwork.settings.MainSettingsActivity$MainSettingsFragment",
                    lp.classLoader);
            XposedHelpers.findAndHookMethod(frag, "onCreatePreferences",
                    Bundle.class, String.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!enabled(PROP_UPDATE_BLOCK)) return;
                            try {
                                Object fragment = param.thisObject;
                                Object screen = XposedHelpers.callMethod(fragment, "getPreferenceScreen");
                                Object pref = XposedHelpers.callMethod(fragment, "findPreference",
                                        "pref_systemUpdate");
                                if (screen != null && pref != null) {
                                    XposedHelpers.callMethod(screen, "removePreference", pref);
                                    XposedBridge.log(TAG + " system update entry removed");
                                }
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + " hide update entry failed: " + t);
                            }
                        }
                    });
            XposedBridge.log(TAG + " hide update entry hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " hide update entry hook failed: " + t);
        }
    }

    // ===================== low-battery warning kill =====================
    // google sysui (AOSP PowerUI chain): maybeShowHybridWarning is the single
    // entry that pops the low-battery warning on this build; shouldShowLowBatteryWarning
    // is a belt. Real signature (confirmed by decompile) is
    // (BatteryStateSnapshot, BatteryStateSnapshot). oplus sysui has its own
    // obfuscated low-battery controller (bc.c) living in the oplus process only.
    private void hookLowBatteryGoogle(XC_LoadPackage.LoadPackageParam lp) {
        try {
            Class<?> snap = XposedHelpers.findClass("com.android.systemui.power.BatteryStateSnapshot",
                    lp.classLoader);
            XposedHelpers.findAndHookMethod("com.android.systemui.power.PowerUI",
                    lp.classLoader, "maybeShowHybridWarning", snap, snap,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (enabled("persist.owt.lowbattery")) {
                                param.setResult(null);
                            }
                        }
                    });
            XposedBridge.log(TAG + " low-battery PowerUI hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " low-battery PowerUI hook failed: " + t);
        }
        try {
            Class<?> snap = XposedHelpers.findClass("com.android.systemui.power.BatteryStateSnapshot",
                    lp.classLoader);
            XposedHelpers.findAndHookMethod("com.android.systemui.power.PowerUI",
                    lp.classLoader, "shouldShowLowBatteryWarning", snap, snap,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (enabled("persist.owt.lowbattery")) {
                                param.setResult(false);
                            }
                        }
                    });
            XposedBridge.log(TAG + " low-battery PowerUI belt hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " low-battery PowerUI belt hook failed: " + t);
        }
    }

    /** oplus sysui low-battery notify kill (bc.c.e()). oplus-process-only. */
    private void hookLowBatteryOplus(XC_LoadPackage.LoadPackageParam lp) {
        try {
            XposedHelpers.findAndHookMethod("bc.c", lp.classLoader, "e",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (enabled("persist.owt.lowbattery")) {
                                param.setResult(null);
                            }
                        }
                    });
            XposedBridge.log(TAG + " low-battery oplus hook installed");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " low-battery oplus hook failed: " + t);
        }
    }

    // ===================== GMS system update block =====================
    // The GMS update module runs through Chimera containers: the declared
    // Service/Activity classes are empty shells (real logic lives in obfuscated
    // state-machine classes), so hooking their lifecycle misses everything.
    // Stable targets used here:
    //   (A) non-obfuscated IntentOperation execution units (onHandleIntent)
    //   (B) framework landing points android.os.RecoverySystem / UpdateEngine
    //   (C) NotificationManager (swallow update notifications)
    private static final String PROP_UPDATE_BLOCK = "persist.owt.updateblock";

    private static final String[] UPDATE_INTENT_OPS = {
            "com.google.android.gms.update.execution.InstallationIntentOperation",
            "com.google.android.gms.update.execution.InstallationEventIntentOperation",
            "com.google.android.gms.update.wearable.StatusChangeIntentOperation",
            "com.google.android.gms.update.control.ReceiverIntentOperation",
            "com.google.android.gms.update.control.PersistentListenerReceiverIntentOperation",
            "com.google.android.gms.update.reminder.UpdateReminderDialogIntentOperation",
    };

    private void hookSystemUpdate(XC_LoadPackage.LoadPackageParam lp) {
        final ClassLoader cl = lp.classLoader;

        // (A) Upstream IntentOperation execution units
        int opCount = 0;
        for (String op : UPDATE_INTENT_OPS) {
            try {
                XposedHelpers.findAndHookMethod(op, cl, "onHandleIntent", Intent.class,
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (enabled(PROP_UPDATE_BLOCK)) param.setResult(null);
                            }
                        });
                opCount++;
            } catch (Throwable t) {
                XposedBridge.log(TAG + " update IntentOperation hook failed: " + op + " " + t);
            }
        }
        XposedBridge.log(TAG + " update IntentOperation hooks installed for " + opCount + " units");

        // (B) Framework landing points
        XC_MethodHook landingCb = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (enabled(PROP_UPDATE_BLOCK)) param.setResult(null);
            }
        };
        int rsN = hookMethodsByName(cl, "android.os.RecoverySystem", landingCb,
                "installPackage", "processPackage", "verifyPackage",
                "prepareForUnattendedUpdate", "rebootAndApply", "rebootWipeAb",
                "scheduleUpdateOnBoot");
        XposedBridge.log(TAG + " RecoverySystem landing hooks installed for " + rsN + " overloads");
        int ueN = hookMethodsByName(cl, "android.os.UpdateEngine", landingCb,
                "applyPayload", "setShouldSwitchSlotOnReboot");
        XposedBridge.log(TAG + " UpdateEngine landing hooks installed for " + ueN + " overloads");

        // (C) Notification swallow
        hookUpdateNotification(cl);
    }

    /** Hook every declared method of a class whose name is in the given set. */
    private int hookMethodsByName(ClassLoader cl, String className, XC_MethodHook cb,
                                  String... names) {
        try {
            Class<?> target = Class.forName(className, false, cl);
            java.util.Set<String> want = new java.util.HashSet<>(java.util.Arrays.asList(names));
            int n = 0;
            for (java.lang.reflect.Method m : target.getDeclaredMethods()) {
                if (!want.contains(m.getName())) continue;
                Class<?>[] pts = m.getParameterTypes();
                Object[] args = new Object[pts.length + 1];
                System.arraycopy(pts, 0, args, 0, pts.length);
                args[pts.length] = cb;
                XposedHelpers.findAndHookMethod(target, m.getName(), args);
                n++;
            }
            return n;
        } catch (Throwable t) {
            XposedBridge.log(TAG + " hookMethodsByName failed " + className + ": " + t);
            return 0;
        }
    }

    private void hookUpdateNotification(ClassLoader cl) {
        try {
            Class<?> nm = Class.forName("android.app.NotificationManager", false, cl);
            XC_MethodHook cb = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!enabled(PROP_UPDATE_BLOCK)) return;
                    try {
                        Notification n = null;
                        String tag = null;
                        for (Object o : param.args) {
                            if (o instanceof Notification) n = (Notification) o;
                            if (o instanceof String) tag = (String) o;
                        }
                        if (n != null && isUpdateNotification(n, tag)) param.setResult(null);
                    } catch (Throwable ignore) {
                    }
                }
            };
            int n = 0;
            for (java.lang.reflect.Method m : nm.getDeclaredMethods()) {
                if (!m.getName().equals("notify")) continue;
                Class<?>[] pts = m.getParameterTypes();
                Object[] args = new Object[pts.length + 1];
                System.arraycopy(pts, 0, args, 0, pts.length);
                args[pts.length] = cb;
                XposedHelpers.findAndHookMethod(nm, "notify", args);
                n++;
            }
            XposedBridge.log(TAG + " update notification hook installed for " + n + " notify overloads");
        } catch (Throwable t) {
            XposedBridge.log(TAG + " update notification hook failed: " + t);
        }
    }

    private boolean isUpdateNotification(Notification n, String tag) {
        try {
            if (tag != null && tag.toLowerCase().contains("update")) return true;
            String ch = n.getChannelId();
            if (ch != null && ch.toLowerCase().contains("update")) return true;
            Bundle ex = n.extras;
            if (ex == null) return false;
            String[] cand = {
                    String.valueOf(ex.getCharSequence(Notification.EXTRA_TITLE)),
                    String.valueOf(ex.getCharSequence(Notification.EXTRA_TEXT)),
                    String.valueOf(ex.getCharSequence(Notification.EXTRA_SUB_TEXT)),
            };
            for (String s : cand) {
                if (s == null || s.equals("null")) continue;
                String l = s.toLowerCase();
                if (l.contains("update") || l.contains("ota") || s.contains("更新")) return true;
            }
        } catch (Throwable ignore) {
        }
        return false;
    }

    private void auditGms(ClassLoader cl) {
        auditMissing = 0;
        for (String op : UPDATE_INTENT_OPS) {
            if (!classExists(cl, op)) {
                auditReport(cl, "class " + op);
            } else if (!methodExists(cl, op, "onHandleIntent", Intent.class)) {
                auditReport(cl, op + ".onHandleIntent(Intent)");
            }
        }
        if (!classExists(cl, "android.os.RecoverySystem")) {
            auditReport(cl, "class android.os.RecoverySystem");
        }
        if (!classExists(cl, "android.os.UpdateEngine")) {
            auditReport(cl, "class android.os.UpdateEngine");
        }
        if (!classExists(cl, "android.app.NotificationManager")) {
            auditReport(cl, "class android.app.NotificationManager");
        }
        XposedBridge.log(TAG + (auditMissing == 0
                ? "AUDIT OK in gms"
                : "AUDIT " + auditMissing + " MISSING in gms"));
    }

}

package com.oplusweartool;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/**
 * OPlus Wear Tool main UI.
 * All toggles default OFF. Root shell for instant effects; LSPosed module
 * (same APK) reads persist.owt.* props for code-level blocks.
 */
public class MainActivity extends Activity {

    private static final String PROP_CHARGING_ANIM = "persist.owt.charginganim";
    private static final String PROP_CHARGING_SOUND = "persist.owt.chargingsound";
    private static final String PROP_FACE_ICONS = "persist.owt.faceicons";
    private static final String PROP_WRIST_OFF = "persist.owt.wristoff";
    private static final String PROP_VOL_WARN = "persist.owt.volwarn";
    private static final String PROP_COVER_MODE = "persist.owt.covermode";
    private static final String PROP_LOW_BATTERY = "persist.owt.lowbattery";
    private static final String PROP_POWER_EMERGENCY = "persist.owt.poweremergency";
    private static final String PROP_UPDATE_BLOCK = "persist.owt.updateblock";
    private static final String PROP_UPDATE_LOCK = "persist.owt.updatelock";

    // Magisk module that disables logd
    private static final String LOGD_MOD_ID = "logd_disable";
    private static final String LOGD_MOD_DIR = "/data/adb/modules/logd_disable";
    private static final String LOGD_DISABLE_FLAG = LOGD_MOD_DIR + "/disable";

    private static final String SETTING_AUTO_RESUME = "wear_activity_auto_resume_timeout_ms";
    private static final String SETTING_AUTO_RESUME_USER = "wear_activity_auto_resume_timeout_set_by_user";
    private static final String SETTING_SCREEN_OFF = "screen_off_timeout";

    private final Handler handler = new Handler();
    private SharedPreferences prefs;
    private boolean hasRoot = false;
    /** True while programmatically restoring switch state; suppresses listeners. */
    private boolean restoringState = false;
    private TextView dpiValue;
    private Switch swAutoResume;
    private Switch swFaceIcons;
    private Switch swWristOff;
    private Switch swChargingAnim;
    private Switch swChargingSound;
    private Switch swVolWarn;
    private Switch swScreenOn;
    private Switch swLowBattery;
    private Switch swPowerEmergency;
    private Switch swUpdate;
    private Switch swUpdateLock;
    private Switch swLogdOff;

    // Palm-cover three-way choice
    private final java.util.List<Button> coverBtns = new java.util.ArrayList<>();
    private int coverMode = 2;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("OPlus Wear Tool");
        prefs = getSharedPreferences("owt_config", MODE_PRIVATE);
        buildUi();
        refreshAll();
    }

    // ---------------------------------------------------------------- UI

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(10), dp(12), dp(16));
        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
        applyRoundSafeInsets(sv);

        // 0. 屏幕常亮
        swScreenOn = new Switch(this);
        root.addView(makeRow(getString(R.string.t_screen_on), swScreenOn));
        swScreenOn.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setScreenOn(checked);
        });

        // 1. DPI
        LinearLayout dpiBlock = new LinearLayout(this);
        dpiBlock.setOrientation(LinearLayout.VERTICAL);
        TextView dpiTitle = new TextView(this);
        dpiTitle.setText(getString(R.string.dpi_title));
        dpiTitle.setTextSize(15);
        dpiValue = new TextView(this);
        dpiValue.setTextSize(11);
        dpiValue.setTextColor(0xFF9AA0A6);
        dpiValue.setText(getString(R.string.detecting));
        dpiBlock.addView(dpiTitle);
        dpiBlock.addView(dpiValue);
        root.addView(dpiBlock);

        LinearLayout dpiBtns = new LinearLayout(this);
        dpiBtns.setOrientation(LinearLayout.HORIZONTAL);
        dpiBtns.setPadding(0, dp(2), 0, dp(8));
        dpiBtns.addView(makeDpiButton("180"));
        dpiBtns.addView(makeDpiButton("240"));
        dpiBtns.addView(makeDpiButton(getString(R.string.dpi_reset)));
        root.addView(dpiBtns);

        // 2. 禁用表盘自动返回
        swAutoResume = new Switch(this);
        root.addView(makeRow(getString(R.string.t_auto_resume), swAutoResume));
        swAutoResume.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setAutoResume(checked);
        });

        // 3. 禁用表盘状态图标
        swFaceIcons = new Switch(this);
        root.addView(makeRow(getString(R.string.t_face_icons), swFaceIcons));
        swFaceIcons.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setProp(PROP_FACE_ICONS, checked);
        });

        // 4. 禁用垂手自动灭屏
        swWristOff = new Switch(this);
        root.addView(makeRow(getString(R.string.t_wrist_off), swWristOff));
        swWristOff.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setProp(PROP_WRIST_OFF, checked);
        });

        // 6. 禁用充电动画
        swChargingAnim = new Switch(this);
        root.addView(makeRow(getString(R.string.t_charging_anim), swChargingAnim));
        swChargingAnim.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setProp(PROP_CHARGING_ANIM, checked);
        });

        // 7. 禁用充电声音
        swChargingSound = new Switch(this);
        root.addView(makeRow(getString(R.string.t_charging_sound), swChargingSound));
        swChargingSound.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setProp(PROP_CHARGING_SOUND, checked);
        });

        // 8. 禁用耳机高音量警告
        swVolWarn = new Switch(this);
        root.addView(makeRow(getString(R.string.t_vol_warn), swVolWarn));
        swVolWarn.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setProp(PROP_VOL_WARN, checked);
        });

        // 9. 禁用低电量弹窗
        swLowBattery = new Switch(this);
        root.addView(makeRow(getString(R.string.t_low_battery), swLowBattery));
        swLowBattery.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setProp(PROP_LOW_BATTERY, checked);
        });

        // 10c. 移除电源键菜单中的紧急呼叫
        swPowerEmergency = new Switch(this);
        root.addView(makeRow(getString(R.string.t_power_emergency), swPowerEmergency));
        swPowerEmergency.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setProp(PROP_POWER_EMERGENCY, checked);
        });

        // 11. 屏幕遮盖行为（无 / 灭屏 / 灭屏+回主页）
        TextView coverTitle = new TextView(this);
        coverTitle.setText(getString(R.string.t_cover_mode));
        coverTitle.setTextSize(15);
        coverTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        coverTitle.setPadding(0, dp(10), 0, dp(4));
        root.addView(coverTitle);

        LinearLayout coverBtnsRow = new LinearLayout(this);
        coverBtnsRow.setOrientation(LinearLayout.HORIZONTAL);
        coverBtnsRow.setGravity(Gravity.CENTER_VERTICAL);
        coverBtnsRow.setBaselineAligned(false);
        coverBtnsRow.addView(makeCoverButton(getString(R.string.cover_none), 0));
        coverBtnsRow.addView(makeCoverButton(getString(R.string.cover_sleep), 1));
        coverBtnsRow.addView(makeCoverButton(getString(R.string.cover_sleep_home), 2));
        root.addView(coverBtnsRow);

        // 12. 禁用系统更新
        swUpdate = new Switch(this);
        root.addView(makeRow(getString(R.string.t_update), swUpdate));
        swUpdate.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setProp(PROP_UPDATE_BLOCK, checked);
        });

        // 13. 锁定更新目录（占位文件）
        swUpdateLock = new Switch(this);
        root.addView(makeRow(getString(R.string.t_update_lock), swUpdateLock));
        swUpdateLock.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setUpdateLock(checked);
        });

        // 14. 关闭系统日志（Magisk 禁用 logd）
        swLogdOff = new Switch(this);
        root.addView(makeRow(getString(R.string.t_logd_off), swLogdOff));
        swLogdOff.setOnCheckedChangeListener((b, checked) -> {
            if (restoringState) return;
            setLogdOff(checked);
        });
    }

    private LinearLayout makeRow(String title, View control) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(control);
        return row;
    }

    private Button makeDpiButton(final String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(13);
        b.setTextColor(0xFFFFFFFF);
        b.setBackgroundColor(0xFF1A73E8);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(2), 0, dp(2), 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> applyDensity(label));
        return b;
    }

    // ------------------------------------------------ palm-cover choice buttons
    private Button makeCoverButton(final String label, final int mode) {
        Button b = new Button(this);
        b.setText(label);
        // The long label (mode 2) uses a smaller font so all three boxes stay equal.
        b.setTextSize(mode == 2 ? 10 : 12);
        b.setAllCaps(false);
        // Force a single line so the long label never wraps and changes the box.
        b.setSingleLine(true);
        // Kill the default min width / height / themed background so layout_weight
        // makes the three buttons truly equal. A solid ColorDrawable fills the whole
        // view with no inset/border (the themed button background left a gap).
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(2), 0, dp(2), 0);
        b.setGravity(Gravity.CENTER);
        b.setBackgroundColor(0xFF3C4043);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, dp(42), 1f);
        lp.setMargins(dp(2), 0, dp(2), 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> applyCoverMode(mode));
        coverBtns.add(b);
        return b;
    }

    private void updateCoverButtons() {
        for (int i = 0; i < coverBtns.size(); i++) {
            Button b = coverBtns.get(i);
            boolean sel = i == coverMode;
            b.setTextColor(sel ? 0xFFFFFFFF : 0xFFBDC1C6);
            b.setBackgroundColor(sel ? 0xFF1A73E8 : 0xFF3C4043);
        }
    }

    private void applyCoverMode(final int mode) {
        if (!ensureRoot()) {
            refreshAll();
            return;
        }
        coverMode = mode;
        updateCoverButtons();
        prefs.edit().putInt("owt.covermode", mode).apply();
        async("setprop " + PROP_COVER_MODE + " " + mode, null);
        toast(getString(R.string.t_cover_mode) + " → " + coverBtns.get(mode).getText());
    }

    // ---------------------------------------------------------------- actions

    private void applyDensity(String level) {
        if (!ensureRoot()) return;
        final String cmd;
        if ("复位".equals(level)) cmd = "wm density reset";
        else cmd = "wm density " + level;
        async(cmd, out -> refreshDensity());
        toast("正在应用密度 " + level);
    }

    private void setAutoResume(boolean disable) {
        if (!ensureRoot()) {
            refreshAll();
            return;
        }
        String ms = disable ? "2147483647" : "5000";
        async("settings put global " + SETTING_AUTO_RESUME + " " + ms
                + " && settings put global " + SETTING_AUTO_RESUME_USER + " 1", null);
        toast(disable ? "已禁用表盘自动返回" : "已恢复表盘自动返回（5 秒）");
    }

    // Keep the screen on (no auto sleep) via the system screen-off timeout.
    // ON: 2147483647 ms (effectively never); OFF: 5000 ms (5 s).
    private void setScreenOn(final boolean on) {
        if (!ensureRoot()) {
            refreshAll();
            return;
        }
        prefs.edit().putBoolean("owt.screenon", on).apply();
        final String ms = on ? "2147483647" : "5000";
        async("settings put system " + SETTING_SCREEN_OFF + " " + ms, null);
        toast(on ? "已开启屏幕常亮" : "已恢复 5 秒灭屏");
    }


    private void setProp(final String prop, boolean on) {
        if (!ensureRoot()) {
            refreshAll();
            return;
        }
        su("setprop " + prop + " " + (on ? "1" : "0"));
        // remember locally: instant restore on next launch, no su round-trip
        prefs.edit().putBoolean(propToPref(prop), on).apply();
    }

    private static String propToPref(String prop) {
        return prop.replace("persist.owt.", "owt.");
    }

    // ------------------------------------------------ update-dir lock (root files)
    // Place immutable empty placeholder files and make the OTA dirs non-writable.
    // Original directory perms are read via stat and saved before locking, then
    // restored on unlock. Idempotent: re-locking first unlocks and removes any
    // pre-existing file (including a real downloaded package), then recreates.
    private void setUpdateLock(final boolean on) {
        if (!ensureRoot()) {
            refreshAll();
            return;
        }
        prefs.edit().putBoolean(propToPref(PROP_UPDATE_LOCK), on).apply();
        new Thread(() -> {
            String origPkg = prefs.getString("owt.ota_package.perm", "770");
            String origOta = prefs.getString("owt.ota.perm", "771");
            if (on) {
                String p = su("stat -c %a /data/ota_package").trim();
                String o = su("stat -c %a /data/ota").trim();
                if (!p.isEmpty()) origPkg = p;
                if (!o.isEmpty()) origOta = o;
                prefs.edit()
                        .putString("owt.ota_package.perm", origPkg)
                        .putString("owt.ota.perm", origOta)
                        .apply();
            }
            String script;
            if (on) {
                // Order: make dirs writable -> unlock -> drop old -> create empty ->
                // lock file -> finally make dirs 555. All steps use ';' so a single
                // non-critical failure never short-circuits the final chmod.
                script =
                    "mkdir -p /data/ota_package /data/ota; " +
                    "chmod " + origPkg + " /data/ota_package; " +
                    "chmod " + origOta + " /data/ota; " +
                    "chattr -i /cache/update.zip /data/ota_package/update.zip 2>/dev/null; " +
                    "rm -f /cache/update.zip /data/ota_package/update.zip; " +
                    "touch /cache/update.zip /data/ota_package/update.zip; " +
                    "chmod 444 /cache/update.zip /data/ota_package/update.zip; " +
                    "chattr +i /cache/update.zip /data/ota_package/update.zip 2>/dev/null; " +
                    "chmod 555 /data/ota_package /data/ota";
            } else {
                // Restore dir writability first, otherwise rm inside a 555 dir fails.
                script =
                    "chmod " + origPkg + " /data/ota_package; " +
                    "chmod " + origOta + " /data/ota; " +
                    "chattr -i /cache/update.zip /data/ota_package/update.zip 2>/dev/null; " +
                    "rm -f /cache/update.zip /data/ota_package/update.zip";
            }
            su(script);
            handler.post(() -> toast(on ? "已锁定更新目录" : "已恢复更新目录"));
        }).start();
    }

    // ------------------------------------------------ logd disable (Magisk module)
    // ON: write the module (module.prop + blank system/bin/logd + post-fs-data.sh
    // that runs "stop logd") and remove the disable flag. OFF: create the disable
    // flag. Takes effect after reboot; switch state is synced to the flag file.
    private void setLogdOff(final boolean on) {
        if (!ensureRoot()) {
            refreshAll();
            return;
        }
        prefs.edit().putBoolean("owt.logdoff", on).apply();
        new Thread(() -> {
            if (on) {
                String mp = LOGD_MOD_DIR + "/module.prop";
                String script =
                    "mkdir -p " + LOGD_MOD_DIR + "/system/bin && " +
                    "echo 'id=logd_disable' > " + mp + " && " +
                    "echo 'name=logd_disable' >> " + mp + " && " +
                    "echo 'version=v1' >> " + mp + " && " +
                    "echo 'versionCode=1' >> " + mp + " && " +
                    "echo 'author=OPlusWearTool' >> " + mp + " && " +
                    "echo 'description=Disable logd (blank + stop on boot)' >> " + mp + " && " +
                    "rm -f " + LOGD_MOD_DIR + "/system/bin/logd && " +
                    "touch " + LOGD_MOD_DIR + "/system/bin/logd && " +
                    "chmod 755 " + LOGD_MOD_DIR + "/system/bin/logd && " +
                    "echo '#!/system/bin/sh' > " + LOGD_MOD_DIR + "/post-fs-data.sh && " +
                    "echo 'stop logd' >> " + LOGD_MOD_DIR + "/post-fs-data.sh && " +
                    "chmod 755 " + LOGD_MOD_DIR + "/post-fs-data.sh && " +
                    "rm -f " + LOGD_DISABLE_FLAG;
                su(script);
            } else {
                su("mkdir -p " + LOGD_MOD_DIR + " && touch " + LOGD_DISABLE_FLAG);
            }
            handler.post(() -> toast(on ? "已启用 logd 禁用模块，重启生效" : "已禁用该模块，重启生效"));
        }).start();
    }

    // ---------------------------------------------------------------- state

    private void refreshAll() {
        // instant restore from local config (no su round-trips)
        restoringState = true;
        try {
            swFaceIcons.setChecked(prefs.getBoolean(propToPref(PROP_FACE_ICONS), false));
            swWristOff.setChecked(prefs.getBoolean(propToPref(PROP_WRIST_OFF), false));
            swChargingAnim.setChecked(prefs.getBoolean(propToPref(PROP_CHARGING_ANIM), false));
            swChargingSound.setChecked(prefs.getBoolean(propToPref(PROP_CHARGING_SOUND), false));
            swVolWarn.setChecked(prefs.getBoolean(propToPref(PROP_VOL_WARN), false));
            swScreenOn.setChecked(prefs.getBoolean("owt.screenon", false));
            swLowBattery.setChecked(prefs.getBoolean(propToPref(PROP_LOW_BATTERY), false));
            swPowerEmergency.setChecked(prefs.getBoolean(propToPref(PROP_POWER_EMERGENCY), false));
            swUpdate.setChecked(prefs.getBoolean(propToPref(PROP_UPDATE_BLOCK), false));
            swUpdateLock.setChecked(prefs.getBoolean(propToPref(PROP_UPDATE_LOCK), false));
            coverMode = prefs.getInt("owt.covermode", 2);
            updateCoverButtons();
        } finally {
            restoringState = false;
        }
        // one su call for everything that must come from the system (labelled values)
        async("id; echo DENSITY_BEGIN; wm density; echo DENSITY_END;"
                + " echo AUTORESUME:$(settings get global " + SETTING_AUTO_RESUME + ");"
                + " echo SCREENOFF:$(settings get system " + SETTING_SCREEN_OFF + ");"
                + " echo COVERMODE:$(getprop " + PROP_COVER_MODE + ")", this::applySystemState);

        // sync logd switch to the actual Magisk module state (dir exists + no disable flag)
        async("if [ -d " + LOGD_MOD_DIR + " ] && [ ! -f " + LOGD_DISABLE_FLAG + " ]; then echo ON; else echo OFF; fi",
                out -> {
                    restoringState = true;
                    try {
                        swLogdOff.setChecked(out.contains("ON"));
                    } finally {
                        restoringState = false;
                    }
                });
    }

    private void applySystemState(String out) {
        hasRoot = out.contains("uid=0");
        if (!hasRoot) {
            toast("未获取 root 权限，仅部分功能可用");
            dpiValue.setText(getString(R.string.no_root));
            return;
        }
        String o = null, p = null;
        long autoResumeMs = -1;
        long screenOffMs = -1;
        int sysCoverMode = -1;
        boolean inDensity = false;
        for (String line : out.split("\n")) {
            String t = line.trim();
            if (t.equals("DENSITY_BEGIN")) { inDensity = true; continue; }
            if (t.equals("DENSITY_END")) { inDensity = false; continue; }
            if (t.startsWith("AUTORESUME:")) {
                autoResumeMs = parseLeadingLong(t.substring("AUTORESUME:".length()));
            } else if (t.startsWith("SCREENOFF:")) {
                screenOffMs = parseLeadingLong(t.substring("SCREENOFF:".length()));
            } else if (t.startsWith("COVERMODE:")) {
                String v = t.substring("COVERMODE:".length()).trim();
                if ("0".equals(v) || "1".equals(v) || "2".equals(v)) sysCoverMode = Integer.parseInt(v);
            } else if (inDensity) {
                if (t.contains("Override density")) o = t.replaceAll("\\D", "");
                else if (t.contains("Physical density")) p = t.replaceAll("\\D", "");
            }
        }
        if (o != null && !o.isEmpty()) dpiValue.setText(getString(R.string.current_density_override_fmt, o));
        else if (p != null && !p.isEmpty()) dpiValue.setText(getString(R.string.current_density_default_fmt, p));
        else dpiValue.setText(getString(R.string.unreadable));
        restoringState = true;
        try {
            swAutoResume.setChecked(autoResumeMs >= 2147483000L);
            // sync screen-always-on to the real timeout (>= ~2.1b means always on)
            if (screenOffMs >= 0) swScreenOn.setChecked(screenOffMs >= 2147483000L);
            // sync cover choice to the live property (empty/unknown keeps default 2)
            if (sysCoverMode >= 0) {
                coverMode = sysCoverMode;
                updateCoverButtons();
            }
        } finally {
            restoringState = false;
        }
    }

    private static long parseLeadingLong(String s) {
        String t = s == null ? "" : s.trim();
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= '0' && c <= '9') digits.append(c);
            else break;
        }
        if (digits.length() == 0) return -1;
        try {
            return Long.parseLong(digits.toString());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void refreshDensity() {
        async("wm density", out -> {
            String o = null, p = null;
            for (String line : out.split("\n")) {
                if (line.contains("Override density")) {
                    o = line.replaceAll("\\D", "");
                } else if (line.contains("Physical density")) {
                    p = line.replaceAll("\\D", "");
                }
            }
            if (o != null && !o.isEmpty()) dpiValue.setText(getString(R.string.current_density_override_fmt, o));
            else if (p != null && !p.isEmpty()) dpiValue.setText(getString(R.string.current_density_default_fmt, p));
            else dpiValue.setText(getString(R.string.unreadable));
        });
    }

    // ---------------------------------------------------------------- shell

    private boolean ensureRoot() {
        if (!hasRoot) {
            hasRoot = su("id").contains("uid=0");
            if (!hasRoot) toast("需要 root（Magisk）");
            return hasRoot;
        }
        return true;
    }

    private static String su(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
            StringBuilder sb = new StringBuilder();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            BufferedReader e = new BufferedReader(new InputStreamReader(p.getErrorStream()));
            while ((line = e.readLine()) != null) sb.append(line).append('\n');
            p.waitFor();
            return sb.toString();
        } catch (Exception ex) {
            return "";
        }
    }

    private interface Cb {
        void onDone(String out);
    }

    private void async(final String cmd, final Cb after) {
        new Thread(() -> {
            final String out = su(cmd);
            if (after != null) handler.post(() -> after.onDone(out));
        }).start();
    }

    private int dp(int v) {
        return (int) (getResources().getDisplayMetrics().density * v + 0.5f);
    }

    /** Round-screen safe insets: keep content out of the clipped top/bottom arcs. */
    private void applyRoundSafeInsets(final View target) {
        final int baseH = dp(12);
        final int baseV = dp(10);
        // Round watches usually report NO RoundedCorner insets, so compute the
        // safe inset from the physical radius: content inside the inscribed
        // square avoids the top/bottom arcs (inset ≈ 0.293 * radius).
        int roundPadTmp = 0;
        if (getResources().getConfiguration().isScreenRound()) {
            float radiusDp = (getResources().getDisplayMetrics().widthPixels
                    / getResources().getDisplayMetrics().density) / 2f;
            roundPadTmp = (int) (radiusDp * 0.30f) + dp(2);
        }
        final int roundPad = roundPadTmp;
        target.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 31) {
                top = Math.max(top, cornerRadius(insets, 0, 1));
                bottom = Math.max(bottom, cornerRadius(insets, 2, 3));
            }
            int padTop = Math.max(baseV, Math.max(top, roundPad)) + dp(6);
            int padBottom = Math.max(baseV, Math.max(bottom, roundPad)) + dp(6);
            v.setPadding(baseH, padTop, baseH, padBottom);
            return insets;
        });
        // immediate application for the first frame (listener may fire later)
        int immediateTop = roundPad;
        int immediateBottom = roundPad;
        if (Build.VERSION.SDK_INT >= 31) {
            android.view.WindowInsets ins = target.getRootWindowInsets();
            if (ins != null) {
                immediateTop = Math.max(immediateTop, Math.max(ins.getSystemWindowInsetTop(), cornerRadius(ins, 0, 1)));
                immediateBottom = Math.max(immediateBottom, Math.max(ins.getSystemWindowInsetBottom(), cornerRadius(ins, 2, 3)));
            }
        }
        target.setPadding(baseH, Math.max(baseV, immediateTop) + dp(6), baseH, Math.max(baseV, immediateBottom) + dp(6));
    }

    private int cornerRadius(android.view.WindowInsets ins, int p1, int p2) {
        int r = 0;
        android.view.RoundedCorner c = ins.getRoundedCorner(p1);
        if (c != null) r = Math.max(r, c.getRadius());
        c = ins.getRoundedCorner(p2);
        if (c != null) r = Math.max(r, c.getRadius());
        return r;
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}

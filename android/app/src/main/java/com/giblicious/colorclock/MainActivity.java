package com.giblicious.colorclock;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final String TAG = "ColorClock";
    private static final String USB_STATE = "android.hardware.usb.action.USB_STATE";
    /** Burn-in drift positions in dp, stepped through once a minute. */
    private static final float[][] DRIFT = {{0, 0}, {6, -4}, {-5, 5}, {4, 7}, {-7, -3}, {3, -7}, {-3, 4}, {7, 2}};
    private static final long UPDATE_INTERVAL_MS = 6 * DateUtils.HOUR_IN_MILLIS;
    /** How long the change from day to night (and back) takes; matches the web display's. */
    private static final long PERIOD_FADE_MS = 15_000;
    /** Shown in place of the night label during a nap; matches the web display's. */
    private static final String NAP_LABEL = "Nap time";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            render();
            if (settingsScreen.isOpen() && System.currentTimeMillis() / 1000 % 3 == 0) settingsScreen.refreshStatus();
            handler.postDelayed(this, 1_000 - System.currentTimeMillis() % 1_000);
        }
    };
    private final Runnable scheduledUpdateCheck = new Runnable() {
        @Override
        public void run() {
            checkForUpdate(false);
            handler.postDelayed(this, UPDATE_INTERVAL_MS);
        }
    };
    /** The gear is removed from layout when hidden so it never catches touches while invisible. */
    private final Runnable hideGear = () -> this.gear.animate().alpha(0f).setDuration(500).withEndAction(() -> this.gear.setVisibility(View.GONE));
    private final Runnable rehideBars = this::hideSystemBars;
    private final Runnable hideLockHint = () -> this.lockHint.animate().alpha(0f).setDuration(400);
    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (USB_STATE.equals(intent.getAction())) usbConnected = intent.getBooleanExtra("connected", false);
            else batteryReading = intent;
            renderBattery();
        }
    };

    private Prefs prefs;
    private Settings settings;
    private ScreenView screen;
    /** The display with the gecko on it, while the pet is switched on. */
    private PetView petView;
    private View gear;
    private SettingsScreen settingsScreen;
    private HoldRing holdRing;
    private TextView lockHint;
    private TextView batteryText;
    private Intent batteryReading;
    private boolean usbConnected;
    private S3ChargeLimit chargeLimit = S3ChargeLimit.UNKNOWN;
    private boolean readingChargeLimit;
    private int batteryInk;
    private int warningInk;
    private float previewBrightness = -1;
    private float appliedBrightness = -1;
    private int appliedDrift = -1;
    /** Which period was showing last frame (null before the first), to spot the change. */
    private Boolean lastDay;
    private android.animation.ValueAnimator brightnessRamp;
    private int lockedTaps;
    private long firstLockedTap;
    private volatile String updateStatus = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        settings = prefs.settings();

        FrameLayout root = new FrameLayout(this);
        screen = new ScreenView(this);
        screen.setOnTouchListener((v, event) -> onScreenTouch(event));
        root.addView(screen);
        syncPetView(root);

        batteryText = new TextView(this);
        batteryText.setTextSize(12);
        batteryText.setGravity(Gravity.CENTER);
        batteryText.setSingleLine();
        batteryText.setIncludeFontPadding(false);
        batteryText.setVisibility(View.GONE);
        FrameLayout.LayoutParams batteryParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, dp(18),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        batteryParams.bottomMargin = dp(2);
        root.addView(batteryText, batteryParams);
        root.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL) fitBatteryText();
        });
        screen.setBackgroundListener(this::updateBatteryInk);

        ImageView gearButton = new ImageView(this);
        gearButton.setImageResource(R.drawable.ic_settings);
        gearButton.setBackgroundResource(R.drawable.bg_chip);
        gearButton.setScaleType(ImageView.ScaleType.CENTER);
        gearButton.setContentDescription("Open settings");
        gearButton.setOnClickListener(v -> openSettings());
        gearButton.setAlpha(0f);
        gearButton.setVisibility(View.GONE);
        FrameLayout.LayoutParams gearParams = new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.TOP | Gravity.END);
        gearParams.setMargins(0, dp(16), dp(18), 0);
        root.addView(gearButton, gearParams);
        gear = gearButton;

        holdRing = new HoldRing(this);
        FrameLayout.LayoutParams ringParams = new FrameLayout.LayoutParams(dp(96), dp(96), Gravity.TOP | Gravity.END);
        ringParams.setMargins(0, dp(22), dp(22), 0);
        root.addView(holdRing, ringParams);

        lockHint = new TextView(this);
        lockHint.setText("Child lock is on · hold the top-right corner to open settings");
        lockHint.setTextColor(Color.WHITE);
        lockHint.setTextSize(14);
        lockHint.setBackgroundResource(R.drawable.bg_chip);
        lockHint.setPadding(dp(16), dp(9), dp(16), dp(9));
        lockHint.setAlpha(0f);
        FrameLayout.LayoutParams hintParams = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hintParams.bottomMargin = dp(24);
        root.addView(lockHint, hintParams);

        setContentView(root);
        settingsScreen = new SettingsScreen(this, root, new ScreenHost());

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        Kiosk.applyPolicies(this);
        watchSystemBars();

        // Check for an update shortly after launch (giving Wi-Fi time to connect), then every 6 hours.
        if (Updater.canCheck()) handler.postDelayed(scheduledUpdateCheck, 30_000);
    }

    @Override
    protected void onStart() {
        super.onStart();
        // ACTION_BATTERY_CHANGED is a protected system broadcast with a sticky initial value.
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        batteryReading = registerReceiver(null, filter);
        if (S3ChargeLimit.supported()) {
            Intent usb = registerReceiver(null, new IntentFilter(USB_STATE));
            usbConnected = usb != null && usb.getBooleanExtra("connected", false);
            filter.addAction(USB_STATE);
        }
        registerReceiver(batteryReceiver, filter);
        refreshChargeLimit();
        renderBattery();
    }

    @Override
    protected void onStop() {
        unregisterReceiver(batteryReceiver);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (petView != null) petView.onResume();
        hideSystemBars();
        if (prefs.kioskWanted()) lockKiosk();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        if (petView != null) petView.onPause();
        handler.removeCallbacks(tick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (petView != null) petView.destroy();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        if (settingsScreen != null && settingsScreen.isOpen()) settingsScreen.touched();
        return super.dispatchTouchEvent(event);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    @Override
    public void onBackPressed() {
        if (settingsScreen.isOpen()) settingsScreen.close();
        else if (!Kiosk.isLocked(this) && (Kiosk.supportsLockTask() || !prefs.childLock())) super.onBackPressed();
    }

    private void render() {
        Calendar now = Calendar.getInstance();
        // A nap is night until it ends, whatever the schedule says.
        long napUntil = prefs.napUntil();
        boolean napping = napUntil > now.getTimeInMillis();
        boolean day = !napping && settings.isDay(now);
        String clock = settings.showTime ? DateFormat.getTimeFormat(this).format(now.getTime()) : null;
        String status = null;
        if (settings.showStatus && napping) {
            status = "Nap · ends " + DateFormat.getTimeFormat(this).format(napUntil);
        } else if (settings.showStatus) {
            String pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), DateFormat.is24HourFormat(this) ? "EEEHHmm" : "EEEhmma");
            status = (day ? "Day" : "Night") + " · changes " + DateFormat.format(pattern, settings.nextChange(now, day));
        }
        String label = napping ? NAP_LABEL : day ? settings.dayLabel : settings.nightLabel;
        // The real change from day to night (or back) is a slow fade; settings edits are quick.
        boolean turning = lastDay != null && lastDay != day;
        lastDay = day;
        screen.show(Color.parseColor(day ? settings.dayColor : settings.nightColor), clock, label, status, false, turning ? PERIOD_FADE_MS : 1_200);

        int drift = now.get(Calendar.MINUTE) % DRIFT.length;
        if (drift != appliedDrift) {
            screen.shift(DRIFT[drift][0], DRIFT[drift][1]);
            batteryText.setTranslationX(DRIFT[drift][0] * getResources().getDisplayMetrics().density);
            appliedDrift = drift;
        }

        float brightness = previewBrightness >= 0 ? previewBrightness : (day ? settings.dayBrightness : settings.nightBrightness) / 100f;
        if (turning && previewBrightness < 0 && appliedBrightness >= 0) rampBrightness(appliedBrightness, brightness);
        else if (brightness != appliedBrightness && (brightnessRamp == null || !brightnessRamp.isRunning() || previewBrightness >= 0)) {
            if (brightnessRamp != null) brightnessRamp.cancel();
            setBrightness(brightness);
        }
    }

    /** Eases the screen brightness from one level to the other over the day/night fade. */
    private void rampBrightness(float from, float to) {
        if (brightnessRamp != null) brightnessRamp.cancel();
        if (from == to) return;
        brightnessRamp = android.animation.ValueAnimator.ofFloat(from, to);
        brightnessRamp.setDuration(PERIOD_FADE_MS);
        brightnessRamp.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        brightnessRamp.addUpdateListener(a -> setBrightness((float) a.getAnimatedValue()));
        brightnessRamp.start();
    }

    private void setBrightness(float brightness) {
        WindowManager.LayoutParams attributes = getWindow().getAttributes();
        attributes.screenBrightness = brightness;
        getWindow().setAttributes(attributes);
        appliedBrightness = brightness;
    }

    /**
     * Normal mode: a tap reveals the gear. Child lock: taps do nothing (a few quick taps show a
     * hint), and only a 3-second hold on the top-right corner, then a code shown on screen,
     * opens settings.
     */
    private boolean onScreenTouch(MotionEvent event) {
        if (settingsScreen.isOpen()) return true;
        if (!prefs.childLock()) {
            if (event.getAction() == MotionEvent.ACTION_UP) revealGear();
            return true;
        }
        boolean inCorner = event.getX() > screen.getWidth() - dp(160) && event.getY() < dp(160);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (inCorner) holdRing.start(this::unlockChildLock);
                else if (petView == null) countLockedTap();
                break;
            case MotionEvent.ACTION_MOVE:
                if (!inCorner) holdRing.cancel();
                break;
            default:
                holdRing.cancel();
        }
        return true;
    }

    private void countLockedTap() {
        long now = System.currentTimeMillis();
        if (now - firstLockedTap > 2_000) { firstLockedTap = now; lockedTaps = 0; }
        if (++lockedTaps < 3) return;
        lockedTaps = 0;
        handler.removeCallbacks(hideLockHint);
        lockHint.animate().alpha(1f).setDuration(200);
        handler.postDelayed(hideLockHint, 3_500);
    }

    private void unlockChildLock() {
        FrameLayout root = (FrameLayout) screen.getParent();
        UnlockChallenge[] gate = new UnlockChallenge[1];
        gate[0] = new UnlockChallenge(this, new UnlockChallenge.Listener() {
            @Override public void onUnlocked() {
                root.removeView(gate[0]);
                settingsScreen.open(settings);
            }
            @Override public void onCancel() { root.removeView(gate[0]); hideSystemBars(); }
        });
        root.addView(gate[0], new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    /**
     * With the pet on, the display is the web version with the gecko living on it, laid over
     * the native screen (which still sets brightness). Touches reach both: the app's own
     * handling (gear, child lock) and the pet.
     */
    private void syncPetView(FrameLayout root) {
        if (BuildConfig.KITKAT_BUILD) return;
        if (settings.pet && petView == null) {
            petView = new PetView(this, settings, prefs.napUntil());
            petView.setOnTouchListener((v, event) -> { onScreenTouch(event); return false; });
            root.addView(petView, 1, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } else if (settings.pet) {
            petView.apply(settings, prefs.napUntil());
        } else if (petView != null) {
            root.removeView(petView);
            petView.destroy();
            petView = null;
        }
    }

    private void revealGear() {
        if (settingsScreen.isOpen() || prefs.childLock()) return;
        handler.removeCallbacks(hideGear);
        gear.setVisibility(View.VISIBLE);
        gear.animate().alpha(1f).setDuration(180).withEndAction(null);
        handler.postDelayed(hideGear, 5_000);
    }

    private void openSettings() {
        if (gear.getAlpha() < 0.2f) return;
        handler.removeCallbacks(hideGear);
        gear.animate().alpha(0f).setDuration(150).withEndAction(() -> gear.setVisibility(View.GONE));
        settingsScreen.open(settings);
    }

    /**
     * A swipe from the edge can still bring the status and navigation bars in (even locked
     * down, when there is nothing in them to use). Whenever they show, they go again shortly.
     */
    private void watchSystemBars() {
        View decor = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            decor.setOnApplyWindowInsetsListener((v, insets) -> {
                if (insets.isVisible(WindowInsets.Type.statusBars()) || insets.isVisible(WindowInsets.Type.navigationBars())) {
                    handler.removeCallbacks(rehideBars);
                    handler.postDelayed(rehideBars, 1_500);
                }
                return v.onApplyWindowInsets(insets);
            });
        } else {
            decor.setOnSystemUiVisibilityChangeListener(flags -> {
                if ((flags & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
                    handler.removeCallbacks(rehideBars);
                    handler.postDelayed(rehideBars, 1_500);
                }
            });
        }
    }

    private void hideSystemBars() {
        SystemBars.hide(getWindow());
    }

    private void lockKiosk() {
        try {
            Kiosk.lock(this);
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not enter kiosk mode", e);
        }
    }

    private void setKiosk(boolean locked) {
        prefs.setKioskWanted(locked);
        if (!Kiosk.supportsLockTask()) return;
        if (locked) lockKiosk(); else Kiosk.unlock(this);
    }

    /** Checks GitHub for a newer release; {@code fromUser} shows the result as a toast. */
    private void checkForUpdate(boolean fromUser) {
        if (!Updater.canCheck()) return;
        Updater.checkInBackground(this, message -> {
            updateStatus = message;
            prefs.setLastUpdateCheck(System.currentTimeMillis());
            runOnUiThread(() -> {
                if (fromUser) Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                settingsScreen.refreshStatus();
            });
        });
    }

    private BatteryStatus batteryStatus() {
        return BatteryStatus.from(batteryReading, usbConnected, S3ChargeLimit.supported(),
                chargeLimit.limit, chargeLimit.restart);
    }

    private void refreshChargeLimit() {
        if (!settings.showBattery || readingChargeLimit || !S3ChargeLimit.supported()
                || !Kiosk.isDeviceOwner(this)) return;
        readingChargeLimit = true;
        new Thread(() -> {
            S3ChargeLimit limits = S3ChargeLimit.read();
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                chargeLimit = limits;
                readingChargeLimit = false;
                renderBattery();
            });
        }, "Read charge limits").start();
    }

    private void updateBatteryInk(int background) {
        if (!settings.showBattery) return;
        int clockInk = ScreenView.clockInk(background);
        int contrastInk = ScreenView.contrastingInk(background);
        if (clockInk == batteryInk && contrastInk == warningInk) return;
        batteryInk = clockInk;
        warningInk = contrastInk;
        renderBattery();
    }

    private void renderBattery() {
        batteryText.setVisibility(settings.showBattery ? View.VISIBLE : View.GONE);
        if (!settings.showBattery) return;
        BatteryStatus battery = batteryStatus();
        SpannableString text = new SpannableString(battery.label());
        if (battery.warningStart() >= 0) {
            text.setSpan(new ForegroundColorSpan(warningInk), battery.warningStart(),
                    text.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        batteryText.setTextColor(batteryInk);
        batteryText.setText(text);
        fitBatteryText();
    }

    private void fitBatteryText() {
        if (screen.getWidth() <= dp(28)) return;
        float measured = batteryText.getPaint().measureText(batteryText.getText().toString())
                / batteryText.getTextScaleX();
        batteryText.setTextScaleX(Math.min(1f, (screen.getWidth() - dp(28)) / Math.max(1f, measured)));
    }

    // --- on-screen settings ---

    private final class ScreenHost implements SettingsScreen.Host {
        @Override
        public void save(Settings saved, boolean childLock) {
            prefs.setChildLock(childLock);
            Kiosk.applyPolicies(MainActivity.this);
            boolean batteryEnabled = !settings.showBattery && saved.showBattery;
            settings = saved;
            syncPetView((FrameLayout) screen.getParent());
            prefs.saveSettings(saved);
            if (batteryEnabled) refreshChargeLimit();
            render();
            updateBatteryInk(screen.backgroundColor());
            renderBattery();
            Toast.makeText(MainActivity.this, "Saved", Toast.LENGTH_SHORT).show();
        }

        @Override
        public void closed() {
            previewBrightness = -1;
            render();
            hideSystemBars();
        }

        @Override
        public void previewBrightness(float brightness) {
            previewBrightness = brightness;
            render();
        }

        @Override
        public void checkForUpdate() { MainActivity.this.checkForUpdate(true); }

        @Override
        public void setKiosk(boolean locked) { MainActivity.this.setKiosk(locked); }

        @Override
        public void releaseDeviceOwner() {
            SystemBars.show(new AlertDialog.Builder(MainActivity.this, R.style.Theme_ColorClock_Dialog)
                    .setTitle("Release device owner?")
                    .setMessage("Kiosk lockdown and silent updates stop working until the app is set as device owner again over USB. Use this before uninstalling the app.")
                    .setPositiveButton("Release", (d, which) -> {
                        prefs.setKioskWanted(false);
                        Kiosk.releaseDeviceOwner(MainActivity.this);
                        settingsScreen.close();
                        Toast.makeText(MainActivity.this, "Device owner released", Toast.LENGTH_LONG).show();
                    })
                    .setNegativeButton("Cancel", null)
                    .create());
        }

        @Override
        public boolean childLock() { return prefs.childLock(); }
        @Override
        public boolean startsOnBoot() { return prefs.kioskWanted(); }

        @Override
        public long napUntil() { return prefs.napUntil(); }

        @Override
        public int napMinutes() { return prefs.napMinutes(); }

        @Override
        public void startNap(long until, int minutes) {
            prefs.setNapMinutes(minutes);
            setNapUntil(until);
            Toast.makeText(MainActivity.this, "Nap until " + DateFormat.getTimeFormat(MainActivity.this).format(until), Toast.LENGTH_SHORT).show();
        }

        @Override
        public void setNapUntil(long until) {
            prefs.setNapUntil(until);
            syncPetView((FrameLayout) screen.getParent());
            render();
        }

        @Override
        public String deviceFacts() {
            String kiosk = !Kiosk.supportsLockTask() ? "Settings lock only"
                    : Kiosk.isDeviceOwner(MainActivity.this) ? (Kiosk.isLocked(MainActivity.this) ? "Kiosk locked" : "Kiosk unlocked") : "Not device owner";
            return "Version " + BuildConfig.VERSION_NAME + "\n" + kiosk + "\n"
                    + batteryStatus().label();
        }

        @Override
        public String updateInfo() {
            if (!Updater.canCheck()) return "Updates are installed manually on this Android version.";
            long last = prefs.lastUpdateCheck();
            String checked = last == 0 ? "Not checked yet"
                    : "Last checked " + DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
            return "Updates come from GitHub, checked every 6 hours.\n" + checked + (updateStatus.isEmpty() ? "" : " · " + updateStatus);
        }
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}

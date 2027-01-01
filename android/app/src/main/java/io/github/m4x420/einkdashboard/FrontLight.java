package io.github.m4x420.einkdashboard;

import android.os.Handler;
import android.view.MotionEvent;
import android.view.Window;
import android.view.WindowManager;

/**
 * Beleuchtung nur bei Beruehrung: Ist sie aus, schaltet die erste Beruehrung nur das Licht ein
 * und loest sonst nichts aus. Nach OFF_DELAY_MS ohne Beruehrung geht es wieder aus.
 * Laeuft ueber die Fensterhelligkeit, braucht also weder Root noch eine Berechtigung.
 */
final class FrontLight {
    /** Android rundet auf 0..255 ab: 77 ergibt am tolino vision 4 HD genau 30 %. */
    private static final float ON = 77.5f / 255;
    private static final long OFF_DELAY_MS = 15000;

    private final Window window;
    private final Handler ui = new Handler();
    private final boolean available;
    private boolean on;
    /** Die laufende Geste hat das Licht eingeschaltet und wird bis zum Loslassen verschluckt. */
    private boolean swallowing;
    private final Runnable off = () -> set(false);

    FrontLight(Window window) {
        this.window = window;
        // Ohne Beleuchtung (z.B. tolino shine 1) duerfte der erste Tipp nicht verloren gehen.
        available = "yes".equals(systemProperty("ro.hw.frontlight"));
    }

    void resume() {
        if (!available) return;
        swallowing = false;
        set(true);
        restartTimer();
    }

    void pause() {
        if (!available) return;
        ui.removeCallbacks(off);
        on = false;
        apply(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE);
    }

    /** @return true, wenn die Beruehrung nur das Licht einschaltet und nicht weitergereicht wird. */
    boolean onTouch(MotionEvent e) {
        if (!available) return false;
        int action = e.getAction() & MotionEvent.ACTION_MASK;
        if (action == MotionEvent.ACTION_DOWN) {
            swallowing = !on;
            if (!on) set(true);
            ui.removeCallbacks(off); // solange der Finger aufliegt, bleibt es an
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            restartTimer();
        }
        return swallowing;
    }

    private void restartTimer() {
        ui.removeCallbacks(off);
        ui.postDelayed(off, OFF_DELAY_MS);
    }

    private void set(boolean on) {
        this.on = on;
        apply(on ? ON : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF);
    }

    private void apply(float brightness) {
        WindowManager.LayoutParams lp = window.getAttributes();
        if (lp.screenBrightness == brightness) return;
        lp.screenBrightness = brightness;
        window.setAttributes(lp);
    }

    private static String systemProperty(String name) {
        try {
            return (String) Class.forName("android.os.SystemProperties")
                    .getMethod("get", String.class).invoke(null, name);
        } catch (Exception e) {
            return "";
        }
    }
}

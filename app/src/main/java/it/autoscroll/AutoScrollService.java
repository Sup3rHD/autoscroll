package it.autoscroll;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Servizio di accessibilità che mostra un pannello flottante e simula
 * uno scorrimento lento e continuo (o a "salti", utile per reel/video).
 */
public class AutoScrollService extends AccessibilityService {

    static AutoScrollService instance;

    private static final int MODE_CONTINUOUS = 0;
    private static final int MODE_JUMP = 1;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private SharedPreferences prefs;
    private LinearLayout panel;
    private WindowManager.LayoutParams lp;
    private TextView playBtn, levelTxt, modeBtn;

    private boolean running = false;
    private int level;   // 1..10
    private int mode;
    private int generation = 0; // invalida i callback vecchi quando si mette in pausa

    @Override
    protected void onServiceConnected() {
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        prefs = getSharedPreferences("autoscroll", MODE_PRIVATE);
        level = prefs.getInt("level", 3);
        mode = prefs.getInt("mode", MODE_CONTINUOUS);
        showPanel();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override public void onInterrupt() { stop(); }

    @Override
    public void onDestroy() {
        stop();
        hidePanel();
        instance = null;
        super.onDestroy();
    }

    // ---------- Pannello flottante ----------

    void togglePanel() {
        if (panel == null) showPanel(); else { stop(); hidePanel(); }
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    private TextView button(String text, float size) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(size);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(6), 0, dp(6));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(52), LinearLayout.LayoutParams.WRAP_CONTENT));
        return t;
    }

    private void showPanel() {
        if (panel != null) return;
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(0, dp(4), 0, dp(4));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC202124);
        bg.setCornerRadius(dp(18));
        panel.setBackground(bg);

        TextView handle = button("⠿", 18);          // trascina per spostare
        handle.setTextColor(0x99FFFFFF);
        playBtn = button("▶", 24);
        TextView plus = button("+", 24);
        levelTxt = button("", 15);
        TextView minus = button("−", 24);
        modeBtn = button("", 11);
        TextView close = button("✕", 16);
        close.setTextColor(0x99FFFFFF);

        panel.addView(handle);
        panel.addView(playBtn);
        panel.addView(plus);
        panel.addView(levelTxt);
        panel.addView(minus);
        panel.addView(modeBtn);
        panel.addView(close);

        playBtn.setOnClickListener(v -> { if (running) stop(); else start(); });
        plus.setOnClickListener(v -> setLevel(level + 1));
        minus.setOnClickListener(v -> setLevel(level - 1));
        modeBtn.setOnClickListener(v -> {
            mode = (mode == MODE_CONTINUOUS) ? MODE_JUMP : MODE_CONTINUOUS;
            prefs.edit().putInt("mode", mode).apply();
            refresh();
            if (running) { stop(); start(); }
        });
        close.setOnClickListener(v -> { stop(); hidePanel(); });

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.x = prefs.getInt("px", dp(8));
        lp.y = prefs.getInt("py", dp(220));

        handle.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy; int ox, oy;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX(); sy = e.getRawY(); ox = lp.x; oy = lp.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = ox - (int) (e.getRawX() - sx); // gravity END: x cresce verso sinistra
                        lp.y = oy + (int) (e.getRawY() - sy);
                        if (panel != null) wm.updateViewLayout(panel, lp);
                        return true;
                    case MotionEvent.ACTION_UP:
                        prefs.edit().putInt("px", lp.x).putInt("py", lp.y).apply();
                        return true;
                }
                return false;
            }
        });

        refresh();
        wm.addView(panel, lp);
    }

    private void hidePanel() {
        if (panel != null) {
            try { wm.removeView(panel); } catch (Exception ignored) { }
            panel = null;
        }
    }

    private void setLevel(int l) {
        level = Math.max(1, Math.min(10, l));
        prefs.edit().putInt("level", level).apply();
        refresh();
    }

    private void refresh() {
        if (panel == null) return;
        playBtn.setText(running ? "❚❚" : "▶");
        levelTxt.setText(String.valueOf(level));
        modeBtn.setText(mode == MODE_CONTINUOUS ? "LENTO" : "SALTO");
    }

    // ---------- Scorrimento ----------

    private void start() {
        running = true;
        generation++;
        refresh();
        handler.postDelayed(this::step, 400);
    }

    private void stop() {
        running = false;
        generation++;
        handler.removeCallbacksAndMessages(null);
        refresh();
    }

    /** Pixel al secondo in modalità continua: livello 1 ≈ 25 px/s, livello 10 ≈ 1000 px/s. */
    private float pxPerSecond() {
        return (float) (25 * Math.pow(level, 1.6));
    }

    /** Secondi tra un salto e l'altro: livello 1 = 20 s, livello 10 = 2 s. */
    private long jumpIntervalMs() {
        return (22 - 2L * level) * 1000L;
    }

    private void step() {
        if (!running) return;
        final int gen = generation;
        DisplayMetrics m = getResources().getDisplayMetrics();
        float x = m.widthPixels * 0.45f;
        float yStart = m.heightPixels * 0.75f;
        float yEnd = m.heightPixels * 0.25f;

        Path path = new Path();
        path.moveTo(x, yStart);
        path.lineTo(x, yEnd);

        if (mode == MODE_JUMP) {
            GestureDescription.StrokeDescription swipe =
                    new GestureDescription.StrokeDescription(path, 0, 220);
            dispatch(swipe, () -> later(gen, jumpIntervalMs()));
            return;
        }

        // Modalità continua: trascinamento lento, poi il dito resta fermo un attimo
        // prima di sollevarsi, così non parte lo "slancio" (fling) e il testo non salta.
        long duration = (long) ((yStart - yEnd) / pxPerSecond() * 1000f);
        duration = Math.max(150, Math.min(duration, 55_000));
        final GestureDescription.StrokeDescription drag =
                new GestureDescription.StrokeDescription(path, 0, duration, true);
        dispatch(drag, () -> {
            if (!running || gen != generation) return;
            Path hold = new Path();
            hold.moveTo(x, yEnd);
            GestureDescription.StrokeDescription release = drag.continueStroke(hold, 0, 120, false);
            dispatch(release, () -> later(gen, 30));
        });
    }

    private void later(int gen, long delayMs) {
        if (running && gen == generation) handler.postDelayed(this::step, delayMs);
    }

    private void dispatch(GestureDescription.StrokeDescription stroke, Runnable onDone) {
        final int gen = generation;
        GestureDescription g = new GestureDescription.Builder().addStroke(stroke).build();
        dispatchGesture(g, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription d) { onDone.run(); }
            @Override public void onCancelled(GestureDescription d) {
                // Se tocchi lo schermo il gesto viene annullato: riprende da solo dopo un attimo.
                later(gen, 800);
            }
        }, null);
    }
}

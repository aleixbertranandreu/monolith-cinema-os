package com.gathin.tvhome.remote;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;

/**
 * Full-screen high-contrast optical sharpness & manual focus calibration pattern for Aleix Cinema.
 * Shows crisp 1px/2px line bursts, center crosshair, and 4 corner labels so the user can dial in
 * the projector's physical focus ring accurately from 3 meters.
 */
public class FocusPatternActivity extends Activity {
    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        setContentView(new PatternView(this));
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_UP) {
            int code = event.getKeyCode();
            if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_DPAD_CENTER
                    || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_HOME) {
                finish();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private static final class PatternView extends View {
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sharpPaint = new Paint();
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        PatternView(Context ctx) {
            super(ctx);
            setBackgroundColor(Color.BLACK);
            linePaint.setColor(Color.WHITE);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(2f);

            sharpPaint.setColor(Color.WHITE);
            sharpPaint.setStrokeWidth(1f);

            textPaint.setColor(Color.WHITE);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setFakeBoldText(true);

            accentPaint.setColor(0xFF60A5FA);
            accentPaint.setStyle(Paint.Style.STROKE);
            accentPaint.setStrokeWidth(3f);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth();
            int h = getHeight();
            int cx = w / 2;
            int cy = h / 2;

            // Outer safe-margin border (5%)
            int mx = Math.round(w * 0.05f);
            int my = Math.round(h * 0.05f);
            c.drawRect(mx, my, w - mx, h - my, accentPaint);

            // Center crosshair & concentric sharpness rings
            c.drawLine(mx, cy, w - mx, cy, linePaint);
            c.drawLine(cx, my, cx, h - my, linePaint);
            c.drawCircle(cx, cy, Math.min(w, h) * 0.14f, accentPaint);
            c.drawCircle(cx, cy, Math.min(w, h) * 0.26f, linePaint);

            // 1px and 2px alternating vertical sharpness bars (left & right of center)
            int barTop = cy - 70;
            int barBot = cy + 70;
            for (int x = cx - 260; x < cx - 140; x += 2) {
                c.drawLine(x, barTop, x, barBot, sharpPaint);
            }
            for (int x = cx + 140; x < cx + 260; x += 4) {
                c.drawLine(x, barTop, x, barBot, linePaint);
            }

            // Center high-contrast title & resolution readout
            textPaint.setTextSize(h * 0.055f);
            c.drawText("ALEIX CINEMA · ENFOQUE 3M", cx, cy - h * 0.30f, textPaint);
            textPaint.setTextSize(h * 0.032f);
            c.drawText(w + " x " + h + " · Gira la rueda física hasta clavar las líneas y letras", cx, cy + h * 0.34f, textPaint);
            textPaint.setTextSize(h * 0.025f);
            c.drawText("Pulsa ATRÁS u OK para volver", cx, cy + h * 0.40f, textPaint);

            // 4 corner optical targets + crisp words
            int[][] corners = {{mx + 120, my + 70}, {w - mx - 120, my + 70}, {mx + 120, h - my - 50}, {w - mx - 120, h - my - 50}};
            String[] labels = {"SUP-IZQ", "SUP-DER", "INF-IZQ", "INF-DER"};
            textPaint.setTextSize(h * 0.028f);
            for (int i = 0; i < 4; i++) {
                int x = corners[i][0], y = corners[i][1];
                c.drawCircle(x, y - 10, 44, linePaint);
                c.drawText(labels[i], x, y, textPaint);
            }
        }
    }
}

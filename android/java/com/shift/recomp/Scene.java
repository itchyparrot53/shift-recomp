package com.shift.recomp;

import android.animation.ValueAnimator;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.Log;
import java.util.Random;

/**
 * The moving picture of the main screen, made from the user's supplied art: the empty circuit, the dark car, its
 * headlights stuttering on, then small light flickers and an occasional brake with glowing discs and an exhaust flame.
 * Thin smoke and rain drift over the still frames. All layers line up at 0 px and are drawn here without changing their
 * framing; the graphics chip only composites them.
 */
final class Scene {
    /** How long the car takes to appear on the empty track, once each time the app starts. */
    private static final float ENTRY = 2.2f;
    private static boolean isEntered;

    /** Layers of the moment, all the same size and framing so that they can cross-fade exactly. */
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint smokePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint rainPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Bitmap hero;
    private final Bitmap off;
    private final Bitmap brake;
    private final Bitmap bare;
    private final Bitmap smoke;
    private final Bitmap rain;
    private final BitmapShader smokeShader;
    private final BitmapShader rainShader;
    private final Matrix overlay = new Matrix();
    private final Rect src = new Rect();
    private final RectF dst = new RectF();
    private final Random random = new Random();
    private long started;
    private final boolean isEntering = !isEntered;
    private float brakesAt = 9;
    private float brakedAt = -100;
    private float brakesFor = 0.4f;
    private float flickersAt = 5;

    private Scene(Resources resources, Bitmap night) {
        hero = night;
        off = read(resources, R.drawable.night_off);
        brake = read(resources, R.drawable.night_brake);
        bare = read(resources, R.drawable.night_bare);
        smoke = read(resources, R.drawable.smoke);
        rain = read(resources, R.drawable.rain);
        smokeShader = new BitmapShader(smoke, Shader.TileMode.REPEAT, Shader.TileMode.DECAL);
        rainShader = new BitmapShader(rain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        smokeShader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
        rainShader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
        smokePaint.setShader(smokeShader);
        smokePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        rainPaint.setShader(rainShader);
        rainPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
        isEntered = true;
    }

    /** Null when the player or the system wants no motion, or when this device can't do it. The still picture is there then. */
    static Scene open(Resources resources, Bitmap night, boolean isWanted) {
        if (!isWanted || !ValueAnimator.areAnimatorsEnabled()) {
            return null;
        }
        try {
            return new Scene(resources, night);
        } catch (RuntimeException e) {
            Log.w("shift", "no moving picture", e);
            return null;
        }
    }

    private static Bitmap read(Resources resources, int what) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        return BitmapFactory.decodeResource(resources, what, options);
    }

    /** The driver brakes now: hot discs, an exhaust flame and a brighter pool on the road. */
    void brake() {
        brakedAt = now();
        brakesFor = 0.5f;
        brakesAt = brakedAt + 9 + random.nextFloat() * 8;
    }

    private float now() {
        if (started == 0) {
            started = SystemClock.uptimeMillis() + (isEntering ? 350 : 0);
        }
        return Math.max(0, SystemClock.uptimeMillis() - started) / 1000f;
    }

    void draw(Canvas canvas, int width, int height) {
        float time = now();
        if (time > brakesAt) {
            brake();
            brakesFor = 0.25f + random.nextFloat() * 0.5f;
        }
        float since = time - brakedAt;
        float braking = smooth(since / 0.06f) * (1 - smooth((since - brakesFor) / 0.3f));
        // The lamps tremble a little always, and drop out for a blink now and then.
        float glow = 0.97f + 0.03f * (float) Math.sin(time * 31) * (float) Math.sin(time * 7.3);
        if (time > flickersAt + 0.24f) {
            flickersAt = time + 6 + random.nextFloat() * 9f;
        }
        float blink = time - flickersAt;
        if (blink > 0 && (blink < 0.05f || blink > 0.11f && blink < 0.17f)) {
            glow *= 0.45f;
        }
        float present = 1;
        if (isEntering && time < ENTRY) {
            // An empty track, the dark car, then its lights with a stutter.
            present = smooth((time - 0.35f) / 0.7f);
            float on = time - 1.25f;
            glow *= on < 0 ? 0 : on < 0.07f ? 0.8f : on < 0.16f ? 0.1f : on < 0.22f ? 0.9f : on < 0.30f ? 0.3f : 1;
        }

        // Every full frame uses the same crop as the still picture: what does not fit is cut from the top and left.
        setFrame(width, height, hero.getWidth(), hero.getHeight());
        paint.setAlpha(255);
        canvas.drawBitmap(bare, src, dst, paint);
        if (present > 0) {
            paint.setAlpha(Math.round(255 * present));
            canvas.drawBitmap(off, src, dst, paint);
            float lights = Math.max(0, Math.min(1, glow)) * present;
            if (lights > 0) {
                paint.setAlpha(Math.round(255 * lights));
                canvas.drawBitmap(hero, src, dst, paint);
            }
        }
        if (braking > 0) {
            paint.setAlpha(Math.round(255 * braking));
            canvas.drawBitmap(brake, src, dst, paint);
        }

        // Smoke drifts sideways over the lower part of the scene. Black in the sheet adds nothing.
        matrixFor(width, height, smoke, time * 20f % (smoke.getWidth() * scale), 0, 0.035f * height);
        smokeShader.setLocalMatrix(overlay);
        smokePaint.setAlpha(Math.round(255 * 0.085f * present));
        canvas.drawRect(0, 0, width, height, smokePaint);

        // Fine rain falls at a slant over everything, most visible where the floodlights are.
        matrixFor(width, height, rain, time * 34f % (rain.getWidth() * scale), time * 470f % (rain.getHeight() * scale), 0);
        rainShader.setLocalMatrix(overlay);
        rainPaint.setAlpha(Math.round(255 * 0.075f * present));
        canvas.drawRect(0, 0, width, height, rainPaint);
    }

    /** The scale at which the last frame was fitted. */
    private float scale = 1;

    private void setFrame(int width, int height, int bw, int bh) {
        scale = Math.max(width / (float) bw, height / (float) bh);
        int across = Math.round(width / scale);
        int down = Math.round(height / scale);
        src.set(bw - across, bh - down, bw, bh);
        dst.set(0, 0, width, height);
    }

    /** Lays a full-frame sheet over the screen, cropped like the still picture and then shifted by dx/dy. */
    private void matrixFor(int width, int height, Bitmap bitmap, float dx, float dy, float down) {
        int across = Math.round(width / scale);
        int downPx = Math.round(height / scale);
        overlay.reset();
        overlay.setScale(scale, scale);
        overlay.postTranslate(-(bitmap.getWidth() - across) * scale + dx,
                -(bitmap.getHeight() - downPx) * scale + dy + down);
    }

    private static float smooth(float t) {
        float x = Math.max(0, Math.min(1, t));
        return x * x * (3 - 2 * x);
    }
}

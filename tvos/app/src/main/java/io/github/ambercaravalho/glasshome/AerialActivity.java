package io.github.ambercaravalho.glasshome;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The screensaver, after tvOS's Aerials: the landscape photos one after another with a slow Ken Burns drift and a
 * long cross-fade, the place name in the lower left as each one arrives, and the time. Any button closes it.
 */
public class AerialActivity extends Activity {
    private static final long SLIDE_MS = 30_000;
    private static final long FADE_MS = 2_500;
    private static final long CAPTION_MS = 7_000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private ImageView[] layers;
    private TextView caption, credit;
    private View captionBox;
    private List<File> photos;
    private Map<String, String> captions;
    private int index = -1, front;
    private int screenW, screenH;
    private boolean sawDown;
    private final Runnable next = this::advance;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_aerial);
        layers = new ImageView[] {findViewById(R.id.aerial_a), findViewById(R.id.aerial_b)};
        caption = findViewById(R.id.caption);
        credit = findViewById(R.id.credit);
        captionBox = findViewById(R.id.caption_box);
        screenW = getResources().getDisplayMetrics().widthPixels;
        screenH = getResources().getDisplayMetrics().heightPixels;
        photos = new ArrayList<>(TopShelf.landscapes(this));
        Collections.shuffle(photos);
        captions = Captions.read(Config.wallpapers(this));
        if (photos.isEmpty()) {
            finish();
            return;
        }
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (photos != null && !photos.isEmpty()) advance();
    }

    @Override
    protected void onPause() {
        super.onPause();
        main.removeCallbacks(next);
        // noHistory: leaving the screensaver ends it.
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        main.removeCallbacksAndMessages(null);
        decoder.shutdownNow();
        for (ImageView v : layers) {
            v.animate().cancel();
            v.setImageDrawable(null);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        // Closes on the release of a press that began here, not on the release of the button that opened it.
        if (event.getAction() == KeyEvent.ACTION_DOWN) sawDown = true;
        else if (event.getAction() == KeyEvent.ACTION_UP && sawDown) finish();
        return true;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent ev) {
        finish();
        return true;
    }

    private void advance() {
        main.removeCallbacks(next);
        index = (index + 1) % photos.size();
        final File f = photos.get(index);
        decoder.execute(() -> {
            Bitmap b = decode(f.getAbsolutePath());
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (b != null) show(b, f.getName());
                main.postDelayed(next, b != null ? SLIDE_MS : 1_000);
            });
        });
    }

    private Bitmap decode(String path) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            if (o.outWidth <= 0) return null;
            int sample = 1;
            while (o.outWidth / (sample * 2) >= screenW && o.outHeight / (sample * 2) >= screenH) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            d.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(path, d);
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    private void show(Bitmap b, String name) {
        ImageView out = layers[front];
        front = 1 - front;
        ImageView in = layers[front];
        in.animate().cancel();
        in.setImageBitmap(b);
        in.bringToFront();
        captionBox.bringToFront();
        findViewById(R.id.aerial_clock).bringToFront();
        // Ken Burns: from a slight zoom on one side drifting to the other, alternating direction.
        boolean left = (index % 2) == 0;
        float shift = screenW * 0.03f;
        in.setScaleX(1.08f);
        in.setScaleY(1.08f);
        in.setTranslationX(left ? -shift : shift);
        in.setAlpha(0f);
        in.animate().alpha(1f).setDuration(FADE_MS).setInterpolator(new LinearInterpolator()).start();
        in.animate().scaleX(1.16f).scaleY(1.16f).translationX(left ? shift : -shift)
                .setDuration(SLIDE_MS + FADE_MS).setInterpolator(new LinearInterpolator()).start();
        out.animate().alpha(0f).setDuration(FADE_MS).withEndAction(() -> {
            if (out != layers[front]) out.setImageDrawable(null);
        }).start();

        String full = captions.get(name);
        String place = TopShelf.place(full);
        String by = full != null && place != null && full.length() > place.length()
                ? full.substring(full.indexOf(" - ") + 3).trim() : null;
        caption.setText(place == null ? "" : place);
        credit.setText(by == null ? "" : by);
        credit.setVisibility(by == null ? View.GONE : View.VISIBLE);
        captionBox.animate().cancel();
        if (place == null) {
            captionBox.setAlpha(0f);
            return;
        }
        captionBox.setAlpha(0f);
        captionBox.animate().alpha(1f).setStartDelay(FADE_MS / 2).setDuration(900)
                .withEndAction(() -> captionBox.animate().alpha(0f).setStartDelay(CAPTION_MS).setDuration(1200).start())
                .start();
    }
}

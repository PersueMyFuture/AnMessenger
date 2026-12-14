package org.telegram.ui.Components;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

@SuppressLint("ViewConstructor")
public class GifVideoOverlay extends FrameLayout implements VideoPlayer.VideoPlayerDelegate {

    public interface Callback {
        void onClose();
    }

    private final VideoPlayer player = new VideoPlayer();
    private final TextureView textureView;
    private final SeekBar seekBar;
    private final TextView timeView;
    private final TextView speedView;
    private final TextView playView;
    private final TextView rotateView;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (getVisibility() != VISIBLE) {
                return;
            }
            long duration = player.getDuration();
            long position = player.getCurrentPosition();
            if (duration > 0) {
                seekBar.setMax(1000);
                if (!dragging) {
                    seekBar.setProgress((int) (position * 1000L / duration));
                }
                timeView.setText(formatTime(position) + " / " + formatTime(duration));
            } else {
                timeView.setText("0:00 / 0:00");
            }
            handler.postDelayed(this, 250);
        }
    };
    private Uri currentUri;
    private Callback callback;
    private boolean dragging;
    private boolean rotateLocked;
    private int speedIndex;
    private int videoWidth;
    private int videoHeight;
    private final float[] speeds = {1f, 1.5f, 2f, 0.5f};

    public GifVideoOverlay(Context context) {
        super(context);
        setClickable(false);
        setBackgroundColor(Color.BLACK);

        textureView = new TextureView(context);
        addView(textureView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0x99000000);
        bar.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(4), AndroidUtilities.dp(8), AndroidUtilities.dp(4));

        playView = new TextView(context);
        playView.setText("⏸");
        playView.setTextColor(Color.WHITE);
        playView.setTextSize(18);
        playView.setPadding(AndroidUtilities.dp(6), AndroidUtilities.dp(6), AndroidUtilities.dp(6), AndroidUtilities.dp(6));
        playView.setOnClickListener(v -> {
            if (player.isPlaying()) {
                player.pause();
                playView.setText("▶");
            } else {
                player.play();
                playView.setText("⏸");
            }
        });
        bar.addView(playView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        seekBar = new SeekBar(context);
        seekBar.setMax(1000);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) {
                    long duration = player.getDuration();
                    if (duration > 0) {
                        player.seekTo(duration * progress / 1000L);
                    }
                }
            }
            @Override
            public void onStartTrackingTouch(SeekBar sb) { dragging = true; }
            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                dragging = false;
                if (player.getDuration() > 0) {
                    player.seekTo(player.getDuration() * sb.getProgress() / 1000L);
                }
            }
        });
        bar.addView(seekBar, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        timeView = new TextView(context);
        timeView.setText("0:00 / 0:00");
        timeView.setTextColor(Color.WHITE);
        timeView.setTextSize(12);
        bar.addView(timeView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0.0f, 0.0f, 6.0f, 0.0f));

        speedView = new TextView(context);
        speedView.setText("1x");
        speedView.setTextColor(Color.WHITE);
        speedView.setTextSize(13);
        speedView.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(6), AndroidUtilities.dp(8), AndroidUtilities.dp(6));
        speedView.setOnClickListener(v -> {
            speedIndex = (speedIndex + 1) % speeds.length;
            player.setPlaybackSpeed(speeds[speedIndex]);
            speedView.setText(speeds[speedIndex] + "x");
        });
        bar.addView(speedView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        rotateView = new TextView(context);
        rotateView.setText("🔒");
        rotateView.setTextColor(Color.WHITE);
        rotateView.setTextSize(13);
        rotateView.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(6), AndroidUtilities.dp(4), AndroidUtilities.dp(6));
        rotateView.setOnClickListener(v -> toggleRotateLock());
        bar.addView(rotateView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

        addView(bar, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM | Gravity.LEFT, 0, 0, 0, 48));

        player.setDelegate(this);
        player.setLooping(true);
        player.setMute(true);
        player.setTextureView(textureView);
    }

    private void toggleRotateLock() {
        Context context = getContext();
        if (context instanceof Activity) {
            rotateLocked = !rotateLocked;
            ((Activity) context).setRequestedOrientation(rotateLocked
                    ? ActivityInfo.SCREEN_ORIENTATION_LOCKED
                    : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            rotateView.setText(rotateLocked ? "🔓" : "🔒");
        }
    }

    private static String formatTime(long ms) {
        long totalSeconds = Math.max(0, ms / 1000);
        return (totalSeconds / 60) + ":" + String.format("%02d", totalSeconds % 60);
    }

    public void play(Uri uri, Callback cb) {
        callback = cb;
        if (currentUri != null && currentUri.equals(uri) && getVisibility() == VISIBLE) {
            return;
        }
        stop();
        currentUri = uri;
        speedIndex = 0;
        speedView.setText("1x");
        playView.setText("⏸");
        setVisibility(VISIBLE);
        if (uri != null) player.preparePlayer(uri, "other");
        player.setLooping(true);
        player.setMute(true);
        player.play();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    public void stop() {
        handler.removeCallbacks(ticker);
        currentUri = null;
        player.pause();
        if (getVisibility() != GONE) {
            setVisibility(GONE);
        }
    }

    @Override
    public void onStateChanged(boolean playWhenReady, int playbackState) {
    }

    @Override
    public void onError(VideoPlayer p, Exception e) {
        stop();
        if (callback != null) {
            callback.onClose();
        }
    }

    @Override
    public void onVideoSizeChanged(int width, int height, int unappliedRotationDegrees, float pixelWidthHeightRatio) {
        videoWidth = width;
        videoHeight = height;
        updateTextureMatrix();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        updateTextureMatrix();
    }

    private void updateTextureMatrix() {
        int vw = getWidth();
        int vh = getHeight();
        if (vw == 0 || vh == 0 || videoWidth <= 0 || videoHeight <= 0) {
            return;
        }
        float scale = Math.max((float) vw / videoWidth, (float) vh / videoHeight);
        float sx = videoWidth * scale / vw;
        float sy = videoHeight * scale / vh;
        android.graphics.Matrix matrix = new android.graphics.Matrix();
        matrix.setScale(sx, sy, vw / 2f, vh / 2f);
        textureView.setTransform(matrix);
    }

    @Override
    public void onRenderedFirstFrame() {
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        handler.removeCallbacks(ticker);
        player.releasePlayer(false);
    }
}

package org.telegram.ui.Components;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import org.telegram.messenger.BuildVars;

public class AnMessDebugWatermarkView extends View {

    private static final String TAG = "AnMessDebugWatermark";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String text;
    private final String line1 = "AnMessDebug";
    private final String line2;

    public AnMessDebugWatermarkView(Context context) {
        super(context);
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setColor(0x44888888);
        paint.setTextSize(context.getResources().getDisplayMetrics().density * 20f);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        String version = BuildVars.BUILD_VERSION_STRING;
        int dash = version.indexOf('-');
        if (dash > 0) {
            version = version.substring(0, dash);
        }
        line2 = version + "#" + BuildVars.BUILD_NUMBER;
        text = line1 + "\n" + line2;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float d = getResources().getDisplayMetrics().density;
        float stepX = d * 170f;
        float stepY = d * 100f;
        canvas.save();
        canvas.rotate(-28f, w / 2f, h / 2f);
        int row = 0;
        for (float y = -h; y < h * 2f; y += stepY) {
            float offset = (row % 2 == 0) ? 0 : stepX / 2f;
            for (float x = -w + offset; x < w * 2f; x += stepX) {
                canvas.drawText(line1, x, y, paint);
                canvas.drawText(line2, x, y + d * 26f, paint);
            }
            row++;
        }
        canvas.restore();
    }

    public static void installIfNeeded(Application application) {
        if (application == null || !application.getPackageName().endsWith(".debug")) {
            return;
        }
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(Activity activity) {
            }

            @Override
            public void onActivityResumed(Activity activity) {
                try {
                    if (activity == null || activity.getWindow() == null) {
                        return;
                    }
                    View decor = activity.getWindow().getDecorView();
                    if (!(decor instanceof ViewGroup)) {
                        return;
                    }
                    ViewGroup group = (ViewGroup) decor;
                    if (group.findViewWithTag(TAG) != null) {
                        return;
                    }
                    AnMessDebugWatermarkView view = new AnMessDebugWatermarkView(activity);
                    view.setTag(TAG);
                    view.setElevation(1000f);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT);
                    lp.gravity = Gravity.FILL;
                    group.addView(view, lp);
                    view.bringToFront();
                } catch (Throwable ignore) {
                }
            }

            @Override
            public void onActivityPaused(Activity activity) {
            }

            @Override
            public void onActivityStopped(Activity activity) {
            }

            @Override
            public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(Activity activity) {
            }
        });
    }
}

package org.telegram.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

/** Draws the same date scrollbar bubble and thumb style as RecyclerListView's DATE_TYPE fast scroll. */
public final class FastScrollDateStyle {
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowPath = new Path();
    private final Drawable bubbleDrawable;

    public FastScrollDateStyle(Context context) {
        final int background = ColorUtils.blendARGB(Theme.getColor(Theme.key_windowBackgroundWhite), Color.WHITE, 0.1f);
        thumbPaint.setColor(background);
        textPaint.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        textPaint.setTextSize(AndroidUtilities.dp(13));
        textPaint.setTypeface(AndroidUtilities.bold());
        textPaint.setTextAlign(Paint.Align.CENTER);
        thumbStrokePaint.setStyle(Paint.Style.STROKE);
        thumbStrokePaint.setStrokeWidth(AndroidUtilities.dp(1));
        thumbStrokePaint.setColor(ColorUtils.setAlphaComponent(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), 120));
        arrowPaint.setColor(thumbStrokePaint.getColor());
        bubbleDrawable = ContextCompat.getDrawable(context, R.drawable.calendar_date).mutate();
        bubbleDrawable.setColorFilter(new PorterDuffColorFilter(background, PorterDuff.Mode.MULTIPLY));
    }

    public Paint getThumbPaint() {
        return thumbPaint;
    }

    public void drawThumb(Canvas canvas, float left, float top, float right, float bottom) {
        final float radius = AndroidUtilities.dp(4);
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, thumbPaint);
        final float inset = thumbStrokePaint.getStrokeWidth() / 2f;
        final float innerRadius = Math.max(0f, radius - inset);
        canvas.drawRoundRect(left + inset, top + inset, right - inset, bottom - inset, innerRadius, innerRadius, thumbStrokePaint);
        final float centerY = (top + bottom) / 2f;
        canvas.drawLine(left + AndroidUtilities.dp(4), centerY, right - AndroidUtilities.dp(4), centerY, thumbStrokePaint);
        final float cx = (left + right) / 2f;
        final float halfWidth = AndroidUtilities.dp(3);
        final float halfHeight = AndroidUtilities.dp(2.5f);
        final float arrowOffset = AndroidUtilities.dp(9);
        arrowPath.reset();
        arrowPath.moveTo(cx, centerY - arrowOffset - halfHeight);
        arrowPath.lineTo(cx - halfWidth, centerY - arrowOffset + halfHeight);
        arrowPath.lineTo(cx + halfWidth, centerY - arrowOffset + halfHeight);
        arrowPath.close();
        canvas.drawPath(arrowPath, arrowPaint);
        arrowPath.reset();
        arrowPath.moveTo(cx, centerY + arrowOffset + halfHeight);
        arrowPath.lineTo(cx - halfWidth, centerY + arrowOffset - halfHeight);
        arrowPath.lineTo(cx + halfWidth, centerY + arrowOffset - halfHeight);
        arrowPath.close();
        canvas.drawPath(arrowPath, arrowPaint);
    }

    public float getThumbWidth() {
        return AndroidUtilities.dp(15);
    }

    public float getThumbHeight() {
        return AndroidUtilities.dp(36);
    }

    public float getThumbEdgeInset() {
        return AndroidUtilities.dp(10);
    }

    public void drawDateBubble(Canvas canvas, String text, float anchorX, float centerY, float minY, float maxY, int viewWidth, boolean rtl) {
        if (text == null || text.isEmpty()) {
            return;
        }
        final float textWidth = (float) Math.ceil(textPaint.measureText(text)) + 1f;
        final float textHeight = textPaint.descent() - textPaint.ascent();
        final float bubbleWidth = textWidth + AndroidUtilities.dp(24);
        final float bubbleHeight = textHeight + AndroidUtilities.dp(16);
        float top = centerY - bubbleHeight / 2f;
        if (maxY - minY < bubbleHeight) {
            top = minY;
        } else {
            top = Math.max(minY, Math.min(maxY - bubbleHeight, top));
        }
        final float gap = AndroidUtilities.dp(8);
        float left = rtl ? anchorX + gap : anchorX - gap - bubbleWidth;
        left = Math.max(AndroidUtilities.dp(2), Math.min(viewWidth - bubbleWidth - AndroidUtilities.dp(2), left));
        bubbleDrawable.setBounds((int) left, (int) top, (int) (left + bubbleWidth), (int) (top + bubbleHeight));
        bubbleDrawable.draw(canvas);
        final float baseline = top + bubbleHeight / 2f - (textPaint.ascent() + textPaint.descent()) / 2f;
        canvas.drawText(text, left + bubbleWidth / 2f, baseline, textPaint);
    }
}

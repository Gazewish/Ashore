package com.example.ashore.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/**
 * 环形倒计时（升级版）：
 * - 外圈精致表盘微刻度
 * - 半透明深色底环 + 墨绿至暖琥珀渐变进度弧 + 端点发光小圆点
 * - 适配深墨绿沉浸舞台卡片（浅色高对比数字）
 */
public class RingProgressView extends View {

    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobOuterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint timePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    private float progress = 0f;
    private String timeText = "25:00";
    private String subText = "待开始";
    private int strokeWidth;

    public RingProgressView(Context context) {
        super(context);
        init();
    }

    public RingProgressView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public RingProgressView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        float d = getResources().getDisplayMetrics().density;
        strokeWidth = Math.round(d * 12);

        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeWidth(1.2f * d);
        tickPaint.setColor(0x33F2F7F4);

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(strokeWidth);
        trackPaint.setColor(0x28F2F7F4);

        progressPaint.setStyle(Paint.Style.STROKE);
        progressPaint.setStrokeWidth(strokeWidth);
        progressPaint.setStrokeCap(Paint.Cap.ROUND);

        knobOuterPaint.setStyle(Paint.Style.FILL);
        knobOuterPaint.setColor(0xFFF2F7F4);

        knobInnerPaint.setStyle(Paint.Style.FILL);
        knobInnerPaint.setColor(0xFFE8A13A);

        timePaint.setColor(0xFFF2F7F4);
        timePaint.setTextAlign(Paint.Align.CENTER);
        timePaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));

        subPaint.setColor(0xFF9FC0B4);
        subPaint.setTextAlign(Paint.Align.CENTER);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desired = Math.round(getResources().getDisplayMetrics().density * 228);
        int width = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(widthMeasureSpec) : desired;
        setMeasuredDimension(width, width);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            progressPaint.setShader(new LinearGradient(
                    0f, 0f, w, h,
                    new int[]{0xFF7FD1AE, 0xFFE8A13A},
                    null,
                    Shader.TileMode.CLAMP));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth();
        int h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;

        // 外圈 36 个微刻度
        float outerR = w / 2f - 3f * d;
        float innerTickR = outerR - 5f * d;
        for (int i = 0; i < 36; i++) {
            double rad = Math.toRadians(i * 10.0);
            float sx = (float) (cx + Math.cos(rad) * innerTickR);
            float sy = (float) (cy + Math.sin(rad) * innerTickR);
            float ex = (float) (cx + Math.cos(rad) * outerR);
            float ey = (float) (cy + Math.sin(rad) * outerR);
            canvas.drawLine(sx, sy, ex, ey, tickPaint);
        }

        float pad = strokeWidth / 2f + 13f * d;
        oval.set(pad, pad, w - pad, h - pad);

        canvas.drawArc(oval, 0f, 360f, false, trackPaint);
        if (progress > 0f) {
            float sweep = 360f * progress;
            canvas.drawArc(oval, -90f, sweep, false, progressPaint);

            // 进度端点发光圆点
            float radius = (w / 2f) - pad;
            double endRad = Math.toRadians(-90.0 + sweep);
            float kx = (float) (cx + Math.cos(endRad) * radius);
            float ky = (float) (cy + Math.sin(endRad) * radius);
            canvas.drawCircle(kx, ky, strokeWidth * 0.56f, knobOuterPaint);
            canvas.drawCircle(kx, ky, strokeWidth * 0.28f, knobInnerPaint);
        }

        timePaint.setTextSize(w * 0.165f);
        subPaint.setTextSize(w * 0.06f);

        canvas.drawText(timeText, cx, cy + timePaint.getTextSize() * 0.22f, timePaint);
        canvas.drawText(subText, cx, cy + timePaint.getTextSize() * 0.85f, subPaint);
    }

    public void setProgress(float p) {
        this.progress = Math.max(0f, Math.min(1f, p));
        invalidate();
    }

    public void setTimeText(String text) {
        this.timeText = text;
        invalidate();
    }

    public void setSubText(String text) {
        this.subText = text;
        invalidate();
    }

    public void reset() {
        this.progress = 0f;
        invalidate();
    }
}

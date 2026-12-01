package com.example.ashore.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/**
 * 近 7 天心情条。
 * 每一天画一个圆点：1 好（深绿）、2 一般（琥珀）、3 差（珊瑚），
 * 没有记录画空心圆。下方标周几。
 */
public class MoodStripView extends View {

    private static final String[] WEEK = {"一", "二", "三", "四", "五", "六", "日"};
    private static final int COLOR_GOOD = 0xFF2F6B5E;
    private static final int COLOR_OK = 0xFFE8A13A;
    private static final int COLOR_BAD = 0xFFD9603C;

    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** 长度 7，最后一位是今天；0 表示没有记录 */
    private int[] moods = new int[7];
    private String[] labels = new String[7];

    public MoodStripView(Context context) {
        super(context);
        init();
    }

    public MoodStripView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float d = getResources().getDisplayMetrics().density;
        dotPaint.setStyle(Paint.Style.FILL);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(d * 1.4f);
        ringPaint.setColor(0xFFD3D1C7);
        labelPaint.setColor(0xFF9B9A93);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTextSize(d * 10);
        for (int i = 0; i < 7; i++) {
            labels[i] = WEEK[i];
        }
    }

    public void setMoods(int[] values, String[] weekLabels) {
        if (values != null) {
            this.moods = values;
        }
        if (weekLabels != null) {
            this.labels = weekLabels;
        }
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(widthMeasureSpec)
                : (int) (getResources().getDisplayMetrics().density * 300);
        int height = (int) (getResources().getDisplayMetrics().density * 52);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        if (w == 0) {
            return;
        }
        float d = getResources().getDisplayMetrics().density;
        float slot = (float) w / 7f;
        float radius = Math.min(slot * 0.28f, d * 11);
        float cy = radius + d * 4;

        for (int i = 0; i < 7; i++) {
            float cx = slot * i + slot / 2f;
            int level = i < moods.length ? moods[i] : 0;
            if (level == 0) {
                canvas.drawCircle(cx, cy, radius, ringPaint);
            } else {
                dotPaint.setColor(level == 1 ? COLOR_GOOD : level == 2 ? COLOR_OK : COLOR_BAD);
                canvas.drawCircle(cx, cy, radius, dotPaint);
            }
            if (i < labels.length && labels[i] != null) {
                canvas.drawText(labels[i], cx, getHeight() - d * 6, labelPaint);
            }
        }
    }
}

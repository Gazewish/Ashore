package com.example.ashore.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * 柱状图。
 * 不依赖任何图表库，全部用 Canvas 绘制：轴线、柱体、数值、日期标签。
 * values 与 labels 长度一致，按顺序从左到右排列。
 */
public class BarChartView extends View {

    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF barRect = new RectF();

    private int[] values = new int[0];
    private String[] labels = new String[0];
    private int maxValue = 1;
    private boolean showValues = true;
    private int barColor = 0xFF2F6B5E;

    public void setBarColor(int color) {
        this.barColor = color;
        barPaint.setColor(color);
        invalidate();
    }

    /** 小尺寸迷你图可以关掉柱顶数值，避免拥挤 */
    public void setShowValues(boolean show) {
        this.showValues = show;
        invalidate();
    }

    public BarChartView(Context context) {
        super(context);
        init();
    }

    public BarChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float d = getResources().getDisplayMetrics().density;
        barPaint.setColor(0xFF2F6B5E);
        emptyPaint.setColor(0xFFEDEBE4);
        valuePaint.setColor(0xFF6B6A64);
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setTextSize(d * 10);
        labelPaint.setColor(0xFF9B9A93);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTextSize(d * 10);
        axisPaint.setColor(0xFFE6E4DC);
        axisPaint.setStrokeWidth(d);
    }

    public void setData(String[] labels, int[] values) {
        this.labels = labels == null ? new String[0] : labels;
        this.values = values == null ? new int[0] : values;
        // 纵轴下限取 30 分钟，否则刚起步时一根 1 分钟的柱子会顶满整个画布
        maxValue = 30;
        for (int v : this.values) {
            if (v > maxValue) {
                maxValue = v;
            }
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (values.length == 0 || w == 0) {
            return;
        }
        float d = getResources().getDisplayMetrics().density;
        float labelArea = d * 18;
        float valueArea = d * 14;
        float bottom = h - labelArea;
        float top = valueArea;

        canvas.drawLine(0, bottom, w, bottom, axisPaint);

        float slot = (float) w / values.length;
        float barWidth = Math.min(slot * 0.46f, d * 22);
        float radius = barWidth / 2f;

        for (int i = 0; i < values.length; i++) {
            float centerX = slot * i + slot / 2f;
            if (values[i] > 0) {
                float usable = bottom - top;
                float barHeight = usable * values[i] / (float) maxValue;
                if (barHeight < d * 4) {
                    barHeight = d * 4;
                }
                barRect.set(centerX - barWidth / 2f, bottom - barHeight,
                        centerX + barWidth / 2f, bottom);
                canvas.drawRoundRect(barRect, radius, radius, barPaint);
                if (showValues) {
                    canvas.drawText(String.valueOf(values[i]), centerX,
                            bottom - barHeight - d * 4, valuePaint);
                }
            }
            if (i < labels.length && labels[i] != null) {
                canvas.drawText(labels[i], centerX, h - d * 4, labelPaint);
            }
        }
    }
}

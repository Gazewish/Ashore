package com.example.ashore.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * 环形饼图（甜甜圈）+ 右侧图例。
 * Canvas 自绘，按数值占比切分扇形，图例显示科目、分钟数与百分比。
 */
public class PieChartView extends View {

    private static final int[] COLORS = {
            0xFF2F6B5E, 0xFF7FB4A6, 0xFFE8A13A, 0xFFB4B2A9, 0xFF1F4A41
    };

    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint legendPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    private String[] labels = new String[0];
    private int[] values = new int[0];

    public PieChartView(Context context) {
        super(context);
        init();
    }

    public PieChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float d = getResources().getDisplayMetrics().density;
        arcPaint.setStyle(Paint.Style.FILL);
        holePaint.setColor(0xFFFFFFFF);
        legendPaint.setColor(0xFF6B6A64);
        legendPaint.setTextSize(d * 11);
        centerPaint.setColor(0xFF1C1C1A);
        centerPaint.setTextAlign(Paint.Align.CENTER);
        centerPaint.setTextSize(d * 13);
        centerPaint.setFakeBoldText(true);
        emptyPaint.setStyle(Paint.Style.STROKE);
        emptyPaint.setStrokeWidth(d * 18);
        emptyPaint.setColor(0xFFEDEBE4);
    }

    public void setData(String[] labels, int[] values) {
        this.labels = labels == null ? new String[0] : labels;
        this.values = values == null ? new int[0] : values;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            return;
        }
        float d = getResources().getDisplayMetrics().density;

        int total = 0;
        for (int v : values) {
            total += v;
        }

        float radius = Math.min(h / 2f, w * 0.26f) - d * 4;
        float cx = w * 0.27f;
        float cy = h / 2f;
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius);

        if (total <= 0) {
            canvas.drawArc(oval, 0, 360, false, emptyPaint);
            centerPaint.setColor(0xFF9B9A93);
            canvas.drawText("暂无数据", cx, cy + d * 4, centerPaint);
            return;
        }

        float start = -90f;
        for (int i = 0; i < values.length; i++) {
            if (values[i] <= 0) {
                continue;
            }
            float sweep = 360f * values[i] / total;
            arcPaint.setColor(COLORS[i % COLORS.length]);
            canvas.drawArc(oval, start, sweep, true, arcPaint);
            start += sweep;
        }

        // 中心挖空，形成甜甜圈
        canvas.drawCircle(cx, cy, radius * 0.56f, holePaint);
        centerPaint.setColor(0xFF1C1C1A);
        canvas.drawText(total + " 分", cx, cy + d * 5, centerPaint);

        // 右侧图例
        float legendX = w * 0.55f;
        float lineHeight = d * 22;
        float startY = cy - (values.length - 1) * lineHeight / 2f;
        for (int i = 0; i < labels.length && i < values.length; i++) {
            float y = startY + i * lineHeight;
            dotPaint.setColor(COLORS[i % COLORS.length]);
            canvas.drawCircle(legendX + d * 4, y, d * 4, dotPaint);
            int percent = Math.round(values[i] * 100f / total);
            canvas.drawText(labels[i] + "  " + values[i] + "分  " + percent + "%",
                    legendX + d * 14, y + d * 4, legendPaint);
        }
    }
}

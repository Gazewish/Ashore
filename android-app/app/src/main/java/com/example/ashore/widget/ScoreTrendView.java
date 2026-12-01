package com.example.ashore.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.ashore.R;

/**
 * 模考总分趋势折线图（纯 Canvas 自绘，含目标分数虚线参考线）。
 */
public class ScoreTrendView extends View {

    private String[] labels = new String[0];
    private int[] scores = new int[0];
    private int targetScore = 0;

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint targetPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint targetLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ScoreTrendView(Context context) {
        this(context, null);
    }

    public ScoreTrendView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ScoreTrendView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float d = getResources().getDisplayMetrics().density;

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.6f * d);
        linePaint.setColor(context.getColor(R.color.brand_primary));

        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(0x222F6B5E);

        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(context.getColor(R.color.brand_primary));

        dotInnerPaint.setStyle(Paint.Style.FILL);
        dotInnerPaint.setColor(context.getColor(R.color.bg_card));

        targetPaint.setStyle(Paint.Style.STROKE);
        targetPaint.setStrokeWidth(1.5f * d);
        targetPaint.setColor(context.getColor(R.color.brand_accent));
        targetPaint.setPathEffect(new DashPathEffect(new float[]{6 * d, 4 * d}, 0));

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * d);
        gridPaint.setColor(context.getColor(R.color.divider));

        textPaint.setColor(context.getColor(R.color.text_hint));
        textPaint.setTextSize(10f * d);
        textPaint.setTextAlign(Paint.Align.CENTER);

        valuePaint.setColor(context.getColor(R.color.brand_primary_dark));
        valuePaint.setTextSize(10.5f * d);
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setFakeBoldText(true);

        targetLabelPaint.setColor(context.getColor(R.color.brand_accent));
        targetLabelPaint.setTextSize(10f * d);
        targetLabelPaint.setTextAlign(Paint.Align.RIGHT);
    }

    public void setData(String[] labels, int[] scores, int targetScore) {
        this.labels = labels == null ? new String[0] : labels;
        this.scores = scores == null ? new int[0] : scores;
        this.targetScore = targetScore;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        if (scores.length == 0) {
            textPaint.setTextSize(12f * d);
            canvas.drawText("还没有模考记录，点右上角记一次试试", w / 2f, h / 2f, textPaint);
            textPaint.setTextSize(10f * d);
            return;
        }

        float left = 18f * d;
        float right = w - 18f * d;
        float top = 22f * d;
        float bottom = h - 24f * d;
        float chartW = Math.max(1f, right - left);
        float chartH = Math.max(1f, bottom - top);

        int maxVal = Math.max(targetScore, 100);
        int minVal = targetScore > 0 ? targetScore : scores[0];
        for (int s : scores) {
            if (s > maxVal) maxVal = s;
            if (s < minVal) minVal = s;
        }
        int span = Math.max(60, maxVal - minVal);
        float upper = maxVal + span * 0.15f;
        float lower = Math.max(0f, minVal - span * 0.25f);
        float range = Math.max(1f, upper - lower);

        // 底线
        canvas.drawLine(left, bottom, right, bottom, gridPaint);

        // 目标分虚线
        if (targetScore > 0) {
            float ty = bottom - (targetScore - lower) / range * chartH;
            if (ty >= top - 4 * d && ty <= bottom) {
                canvas.drawLine(left, ty, right, ty, targetPaint);
                canvas.drawText("目标 " + targetScore, right, ty - 4 * d, targetLabelPaint);
            }
        }

        int n = scores.length;
        float[] xs = new float[n];
        float[] ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = (n == 1) ? (left + chartW / 2f) : (left + chartW * i / (n - 1f));
            ys[i] = bottom - (scores[i] - lower) / range * chartH;
        }

        if (n >= 2) {
            Path area = new Path();
            Path line = new Path();
            area.moveTo(xs[0], bottom);
            area.lineTo(xs[0], ys[0]);
            line.moveTo(xs[0], ys[0]);
            for (int i = 1; i < n; i++) {
                area.lineTo(xs[i], ys[i]);
                line.lineTo(xs[i], ys[i]);
            }
            area.lineTo(xs[n - 1], bottom);
            area.close();
            canvas.drawPath(area, fillPaint);
            canvas.drawPath(line, linePaint);
        }

        float dotR = 4.5f * d;
        for (int i = 0; i < n; i++) {
            canvas.drawCircle(xs[i], ys[i], dotR, dotPaint);
            canvas.drawCircle(xs[i], ys[i], dotR * 0.45f, dotInnerPaint);
            canvas.drawText(String.valueOf(scores[i]), xs[i], ys[i] - 8f * d, valuePaint);
            if (i < labels.length && labels[i] != null) {
                canvas.drawText(labels[i], xs[i], h - 6f * d, textPaint);
            }
        }
    }
}

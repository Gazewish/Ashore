package com.example.ashore.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.Calendar;

/**
 * 签到日历热力图。
 * 按「周一起始」排布当月格子，颜色按当天专注分钟数分四档。
 * 高度随行数自适应，宽度撑满父容器。
 */
public class HeatmapView extends View {

    private static final int[] LEVEL_COLORS = {0xFFEDEBE4, 0xFFC8DFD8, 0xFF7FB4A6, 0xFF2F6B5E};
    private static final String[] WEEK = {"一", "二", "三", "四", "五", "六", "日"};

    private final Paint cellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint weekPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int year;
    private int month;
    private int[] minutes = new int[31];

    public HeatmapView(Context context) {
        super(context);
        init();
    }

    public HeatmapView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        Calendar c = Calendar.getInstance();
        year = c.get(Calendar.YEAR);
        month = c.get(Calendar.MONTH) + 1;
        weekPaint.setColor(0xFF9B9A93);
        weekPaint.setTextAlign(Paint.Align.CENTER);
        weekPaint.setTextSize(getResources().getDisplayMetrics().density * 10);
        dayPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(int year, int month, int[] minutesByDay) {
        this.year = year;
        this.month = month;
        this.minutes = minutesByDay == null ? new int[31] : minutesByDay;
        requestLayout();
        invalidate();
    }

    private int daysInMonth() {
        Calendar c = Calendar.getInstance();
        c.set(year, month - 1, 1);
        return c.getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    /** 当月 1 号是周几，周一记为 0 */
    private int offset() {
        Calendar c = Calendar.getInstance();
        c.set(year, month - 1, 1);
        int dow = c.get(Calendar.DAY_OF_WEEK); // 周日 = 1
        return (dow + 5) % 7;
    }

    private int rows() {
        return (int) Math.ceil((offset() + daysInMonth()) / 7.0);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(widthMeasureSpec)
                : (int) (getResources().getDisplayMetrics().density * 320);
        float gap = getResources().getDisplayMetrics().density * 4;
        float cell = (width - gap * 6) / 7f;
        float header = getResources().getDisplayMetrics().density * 16;
        int height = (int) (header + rows() * (cell + gap));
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
        float gap = d * 4;
        float header = d * 16;
        float cell = (w - gap * 6) / 7f;
        float radius = d * 5;

        for (int i = 0; i < 7; i++) {
            float cx = i * (cell + gap) + cell / 2f;
            canvas.drawText(WEEK[i], cx, header - d * 6, weekPaint);
        }

        int offset = offset();
        int days = daysInMonth();
        float textSize = Math.max(d * 9, cell * 0.34f);
        dayPaint.setTextSize(textSize);
        for (int day = 1; day <= days; day++) {
            int index = offset + day - 1;
            int col = index % 7;
            int row = index / 7;
            float left = col * (cell + gap);
            float top = header + row * (cell + gap);
            rect.set(left, top, left + cell, top + cell);
            int level = level(day);
            cellPaint.setColor(LEVEL_COLORS[level]);
            canvas.drawRoundRect(rect, radius, radius, cellPaint);

            // 深色格用白字，浅色格用深灰字
            dayPaint.setColor(level >= 2 ? 0xFFF2F7F4 : 0xFF6B6A64);
            canvas.drawText(String.valueOf(day), left + cell / 2f,
                    top + cell / 2f + textSize * 0.36f, dayPaint);
        }
    }

    private int level(int day) {
        int index = day - 1;
        if (index < 0 || index >= minutes.length) {
            return 0;
        }
        int m = minutes[index];
        if (m <= 0) {
            return 0;
        }
        if (m < 30) {
            return 1;
        }
        if (m < 120) {
            return 2;
        }
        return 3;
    }
}

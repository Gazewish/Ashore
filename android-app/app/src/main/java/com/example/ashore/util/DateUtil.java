package com.example.ashore.util;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * 日期时间工具。
 * 统一使用 Calendar / SimpleDateFormat，不依赖 java.time（minSdk 24 无需开启脱糖）。
 */
public class DateUtil {

    public static final String FMT_DATE = "yyyy-MM-dd";
    public static final String FMT_TIME = "HH:mm:ss";
    public static final String FMT_DATETIME = "yyyy-MM-dd HH:mm:ss";
    public static final String FMT_MONTH = "yyyy-MM";
    /** 默认考试日期（2028 考研初试，用户可在「我的」里修改） */
    public static final String DEFAULT_EXAM_DATE = "2027-12-18";

    /** 按考试日期自动推导考研届数标签（如 2027-12-18 -> 距 2028 考研初试） */
    public static String examLabelForDate(String examDate) {
        String d = (examDate == null || examDate.trim().isEmpty()) ? DEFAULT_EXAM_DATE : examDate.trim();
        try {
            String[] parts = d.split("-");
            int yr = Integer.parseInt(parts[0]);
            int mo = parts.length >= 2 ? Integer.parseInt(parts[1]) : 12;
            int sessionYear = mo >= 9 ? yr + 1 : yr;
            return "距 " + sessionYear + " 考研初试";
        } catch (Exception e) {
            return "距 2028 考研初试";
        }
    }

    private static SimpleDateFormat fmt(String pattern) {
        return new SimpleDateFormat(pattern, Locale.CHINA);
    }

    public static String today() {
        return fmt(FMT_DATE).format(new Date());
    }

    public static String nowTime() {
        return fmt(FMT_TIME).format(new Date());
    }

    public static String nowDateTime() {
        return fmt(FMT_DATETIME).format(new Date());
    }

    public static String currentMonth() {
        return fmt(FMT_MONTH).format(new Date());
    }

    public static int dayOfYear() {
        return Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
    }

    /** 距今 n 天前的日期字符串 */
    public static String dateBefore(int days) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -days);
        return fmt(FMT_DATE).format(c.getTime());
    }

    /** 距今 n 天后的日期字符串 */
    public static String dateAfter(int days) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, days);
        return fmt(FMT_DATE).format(c.getTime());
    }

    /**
     * 两个 yyyy-MM-dd 之间相差的天数（to - from）。
     * 两边都先归零到当天 0 点，避免时分秒造成误差。
     */
    public static int daysBetween(String from, String to) {
        try {
            Calendar a = toCalendar(from);
            Calendar b = toCalendar(to);
            if (a == null || b == null) {
                return 0;
            }
            long diff = b.getTimeInMillis() - a.getTimeInMillis();
            return (int) Math.round(diff / 86400000.0);
        } catch (Exception e) {
            return 0;
        }
    }

    private static Calendar toCalendar(String date) {
        try {
            Date d = fmt(FMT_DATE).parse(date);
            if (d == null) {
                return null;
            }
            Calendar c = Calendar.getInstance();
            c.setTime(d);
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    /** 毫秒 -> HH:mm:ss */
    public static String formatClock(long millis) {
        if (millis < 0) {
            millis = 0;
        }
        long total = millis / 1000L;
        long h = total / 3600L;
        long m = (total % 3600L) / 60L;
        long s = total % 60L;
        return String.format(Locale.CHINA, "%02d:%02d:%02d", h, m, s);
    }

    /** 毫秒 -> mm:ss */
    public static String formatMinSec(long millis) {
        if (millis < 0) {
            millis = 0;
        }
        long total = millis / 1000L;
        return String.format(Locale.CHINA, "%02d:%02d", total / 60L, total % 60L);
    }

    /** 根据当前小时判断签到类型：5-7 早起，23 点后深夜 */
    public static String checkinType() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 5 && hour < 8) {
            return "early";
        }
        if (hour >= 23 || hour < 5) {
            return "night";
        }
        return "normal";
    }

    public static String checkinTypeName(String type) {
        if ("early".equals(type)) {
            return "早起鸟";
        }
        if ("night".equals(type)) {
            return "夜猫子";
        }
        return "正常打卡";
    }

    public interface OnDatePicked {
        void onPicked(String date);
    }

    /** 弹出系统日期选择器，回调标准 yyyy-MM-dd 字符串 */
    public static void pickDate(android.content.Context context, String initialDate, OnDatePicked callback) {
        Calendar cal = toCalendar(initialDate);
        if (cal == null) {
            cal = Calendar.getInstance();
        }
        new android.app.DatePickerDialog(
                context,
                (view, year, month, dayOfMonth) -> {
                    String picked = String.format(Locale.CHINA, "%04d-%02d-%02d",
                            year, month + 1, dayOfMonth);
                    if (callback != null) {
                        callback.onPicked(picked);
                    }
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
        ).show();
    }
}

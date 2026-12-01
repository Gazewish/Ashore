package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.ashore.model.Session;

/**
 * 会话（打卡正计时 / 番茄钟专注）读写。
 * 时长统一以「秒」存储，展示时再换算成分钟，避免短时演示被四舍五入成 0。
 */
public class SessionDao {

    private final DBHelper helper;

    public SessionDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    /**
     * 开始一次会话，end_time 留空表示"进行中"。
     * 返回新记录 id，失败返回 -1。
     */
    public long open(String type, String subject, String startTime, String date) {
        ContentValues v = new ContentValues();
        v.put("user_id", DBHelper.DEFAULT_USER_ID);
        v.put("type", type);
        v.put("subject", subject);
        v.put("start_time", startTime);
        v.put("date", date);
        v.put("duration_sec", 0);
        return helper.getWritableDatabase().insert("session", null, v);
    }

    /** 结束会话，写入结束时间与实际时长（秒） */
    public void close(long id, String endTime, int durationSec) {
        ContentValues v = new ContentValues();
        v.put("end_time", endTime);
        v.put("duration_sec", durationSec);
        helper.getWritableDatabase().update("session", v, "id=?",
                new String[]{String.valueOf(id)});
    }

    /** 标记一次中断 */
    public void markInterrupt(long id, int interruptCount) {
        ContentValues v = new ContentValues();
        v.put("interrupted", 1);
        v.put("interrupt_count", interruptCount);
        helper.getWritableDatabase().update("session", v, "id=?",
                new String[]{String.valueOf(id)});
    }

    /** 查询当天仍在进行中的会话（App 被杀后可恢复计时状态） */
    public Session findOpen(String type, String date) {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("session", null,
                    "user_id=? AND type=? AND date=? AND end_time IS NULL",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), type, date},
                    null, null, "id DESC", "1");
            if (c.moveToFirst()) {
                Session s = new Session();
                s.id = c.getLong(c.getColumnIndexOrThrow("id"));
                s.type = c.getString(c.getColumnIndexOrThrow("type"));
                s.subject = c.getString(c.getColumnIndexOrThrow("subject"));
                s.startTime = c.getString(c.getColumnIndexOrThrow("start_time"));
                s.date = c.getString(c.getColumnIndexOrThrow("date"));
                return s;
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return null;
    }

    /** 某天某类型会话的总秒数 */
    public int sumSeconds(String date, String type) {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.rawQuery(
                    "SELECT IFNULL(SUM(duration_sec),0) FROM session "
                            + "WHERE user_id=? AND date=? AND type=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), date, type});
            if (c.moveToFirst()) {
                return c.getInt(0);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return 0;
    }

    /** 某天某类型会话的总分钟数；不足 1 分钟但确有记录时按 1 分钟计，避免演示时显示 0 */
    public int sumMinutes(String date, String type) {
        int sec = sumSeconds(date, type);
        if (sec <= 0) {
            return 0;
        }
        return Math.max(1, Math.round(sec / 60f));
    }

    /**
     * 距最近一次会话结束过了多少分钟，用于判断「摸鱼」状态。
     * 当天没有任何已结束会话时返回 0。
     */
    public int idleMinutes(String date) {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.rawQuery(
                    "SELECT (julianday('now','localtime') - julianday(MAX(end_time))) * 1440 "
                            + "FROM session WHERE user_id=? AND date=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), date});
            if (c.moveToFirst() && !c.isNull(0)) {
                return Math.max(0, (int) c.getDouble(0));
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return 0;
    }

    /**
     * 近 n 天各科目的专注分钟数，按分钟数降序。
     * 用于统计页的饼图。
     */
    public java.util.LinkedHashMap<String, Integer> focusMinutesBySubject(int days) {
        java.util.LinkedHashMap<String, Integer> map = new java.util.LinkedHashMap<>();
        Cursor c = null;
        try {
            c = helper.getReadableDatabase().rawQuery(
                    "SELECT IFNULL(NULLIF(subject,''),'其他') AS s, IFNULL(SUM(duration_sec),0) "
                            + "FROM session WHERE user_id=? AND type=? AND date>=? "
                            + "GROUP BY s ORDER BY 2 DESC",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID),
                            Session.TYPE_FOCUS,
                            com.example.ashore.util.DateUtil.dateBefore(days)});
            while (c.moveToNext()) {
                int sec = c.getInt(1);
                map.put(c.getString(0), sec <= 0 ? 0 : Math.max(1, Math.round(sec / 60f)));
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return map;
    }

    /** 某天某类型的会话次数 */
    public int countSessions(String date, String type) {
        return singleInt("SELECT COUNT(*) FROM session WHERE user_id=? AND date=? AND type=?",
                new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), date, type});
    }

    /** 某天某类型的累计中断次数 */
    public int sumInterrupts(String date, String type) {
        return singleInt("SELECT IFNULL(SUM(interrupt_count),0) FROM session "
                        + "WHERE user_id=? AND date=? AND type=?",
                new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), date, type});
    }

    private int singleInt(String sql, String[] args) {
        Cursor c = null;
        try {
            c = helper.getReadableDatabase().rawQuery(sql, args);
            if (c.moveToFirst()) {
                return c.getInt(0);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return 0;
    }

    /** 某月每天的总分钟数，下标 = 日 - 1。
     * 用于签到日历热力图。
     */
    public int[] minutesByDayOfMonth(int year, int month) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(year, month - 1, 1);
        int days = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH);
        int[] result = new int[days];
        String prefix = String.format(java.util.Locale.CHINA, "%04d-%02d-", year, month);
        Cursor c = null;
        try {
            c = helper.getReadableDatabase().rawQuery(
                    "SELECT date, IFNULL(SUM(duration_sec),0) FROM session "
                            + "WHERE user_id=? AND date LIKE ? GROUP BY date",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), prefix + "%"});
            while (c.moveToNext()) {
                String date = c.getString(0);
                if (date == null || date.length() < 10) {
                    continue;
                }
                int day = Integer.parseInt(date.substring(8, 10));
                if (day >= 1 && day <= days) {
                    int sec = c.getInt(1);
                    result[day - 1] = sec <= 0 ? 0 : Math.max(1, Math.round(sec / 60f));
                }
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return result;
    }

    /** 累计专注总分钟数（用于解锁百小时专注等徽章） */
    public int totalFocusMinutes() {
        int sec = singleInt(
                "SELECT IFNULL(SUM(duration_sec),0) FROM session WHERE user_id=? AND type=?",
                new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), Session.TYPE_FOCUS});
        return sec <= 0 ? 0 : sec / 60;
    }

    /** 最近 n 条已结束的专注记录，按时间倒序 */
    public java.util.List<Session> recentFocusSessions(int limit) {
        java.util.List<Session> list = new java.util.ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("session", null,
                    "user_id=? AND type=? AND end_time IS NOT NULL AND duration_sec>0",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), Session.TYPE_FOCUS},
                    null, null, "id DESC", String.valueOf(limit));
            while (c.moveToNext()) {
                Session s = new Session();
                s.id = c.getLong(c.getColumnIndexOrThrow("id"));
                s.type = c.getString(c.getColumnIndexOrThrow("type"));
                s.subject = c.getString(c.getColumnIndexOrThrow("subject"));
                s.startTime = c.getString(c.getColumnIndexOrThrow("start_time"));
                s.endTime = c.getString(c.getColumnIndexOrThrow("end_time"));
                int sec = c.getInt(c.getColumnIndexOrThrow("duration_sec"));
                s.durationMin = sec <= 0 ? 0 : Math.max(1, Math.round(sec / 60f));
                s.date = c.getString(c.getColumnIndexOrThrow("date"));
                s.interrupted = c.getInt(c.getColumnIndexOrThrow("interrupted"));
                s.interruptCount = c.getInt(c.getColumnIndexOrThrow("interrupt_count"));
                list.add(s);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return list;
    }

    /** 近 n 天每天的总分钟数，数组末尾为今天（按精确日期对齐，避免缺天错位） */
    public int[] lastDaysMinutes(int days, String type) {
        int[] result = new int[days];
        if (days <= 0) {
            return result;
        }
        java.util.HashMap<String, Integer> dateIndex = new java.util.HashMap<>();
        for (int i = 0; i < days; i++) {
            dateIndex.put(com.example.ashore.util.DateUtil.dateBefore(days - 1 - i), i);
        }
        String since = com.example.ashore.util.DateUtil.dateBefore(days - 1);
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.rawQuery(
                    "SELECT date, IFNULL(SUM(duration_sec),0) FROM session "
                            + "WHERE user_id=? AND type=? AND date>=? GROUP BY date",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), type, since});
            while (c.moveToNext()) {
                Integer idx = dateIndex.get(c.getString(0));
                if (idx != null) {
                    int sec = c.getInt(1);
                    result[idx] = sec <= 0 ? 0 : Math.max(1, Math.round(sec / 60f));
                }
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return result;
    }
}

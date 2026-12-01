package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

/**
 * 每日指标（咖啡 / 饮水 / 起身）读写。
 * 一张表存多种指标，靠 metric_type 区分。
 */
public class MetricDao {

    public static final String TYPE_COFFEE = "coffee";
    public static final String TYPE_WATER = "water";
    public static final String TYPE_STAND = "stand_up";
    /** 心情：1 好 / 2 一般 / 3 差 */
    public static final String TYPE_MOOD = "mood";

    private final DBHelper helper;

    public MetricDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    public int get(String date, String type) {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("daily_metric", new String[]{"value"},
                    "user_id=? AND date=? AND metric_type=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), date, type},
                    null, null, null);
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

    /** 设置某天某项指标的绝对值 */
    public void set(String date, String type, int value) {
        ContentValues v = new ContentValues();
        v.put("user_id", DBHelper.DEFAULT_USER_ID);
        v.put("date", date);
        v.put("metric_type", type);
        v.put("value", value);
        helper.getWritableDatabase().insertWithOnConflict(
                "daily_metric", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** 在原有值上累加，返回累加后的值 */
    public int add(String date, String type, int delta) {
        int value = Math.max(0, get(date, type) + delta);
        set(date, type, value);
        return value;
    }
}

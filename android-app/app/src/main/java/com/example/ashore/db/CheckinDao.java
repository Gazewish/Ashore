package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.ashore.model.Checkin;

/** 签到记录读写 */
public class CheckinDao {

    private final DBHelper helper;

    public CheckinDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    public Checkin findByDate(String date) {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("checkin", null, "user_id=? AND date=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), date},
                    null, null, null);
            if (c.moveToFirst()) {
                return read(c);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return null;
    }

    public Checkin latest() {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("checkin", null, "user_id=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)},
                    null, null, "date DESC", "1");
            if (c.moveToFirst()) {
                return read(c);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return null;
    }

    /** 插入签到，返回是否成功（date 有唯一约束，重复插入会被忽略） */
    public boolean insert(Checkin item) {
        ContentValues v = new ContentValues();
        v.put("user_id", DBHelper.DEFAULT_USER_ID);
        v.put("date", item.date);
        v.put("checkin_time", item.checkinTime);
        v.put("streak_days", item.streakDays);
        v.put("checkin_type", item.checkinType);
        long id = helper.getWritableDatabase().insertWithOnConflict(
                "checkin", null, v, SQLiteDatabase.CONFLICT_IGNORE);
        return id > 0;
    }

    public int countAll() {
        return count("user_id=?", new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }

    /** 本月签到次数，monthPrefix 形如 2026-11 */
    public int countInMonth(String monthPrefix) {
        return count("user_id=? AND date LIKE ?",
                new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), monthPrefix + "%"});
    }

    private int count(String where, String[] args) {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.rawQuery("SELECT COUNT(*) FROM checkin WHERE " + where, args);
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

    private Checkin read(Cursor c) {
        Checkin item = new Checkin();
        item.id = c.getLong(c.getColumnIndexOrThrow("id"));
        item.userId = c.getLong(c.getColumnIndexOrThrow("user_id"));
        item.date = c.getString(c.getColumnIndexOrThrow("date"));
        item.checkinTime = c.getString(c.getColumnIndexOrThrow("checkin_time"));
        item.streakDays = c.getInt(c.getColumnIndexOrThrow("streak_days"));
        item.checkinType = c.getString(c.getColumnIndexOrThrow("checkin_type"));
        return item;
    }
}

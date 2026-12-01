package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.ashore.model.User;

/** 用户与目标读写 */
public class UserDao {

    private final DBHelper helper;

    public UserDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    public User get() {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("user", null, "id=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)},
                    null, null, null);
            if (c.moveToFirst()) {
                User u = new User();
                u.id = c.getLong(c.getColumnIndexOrThrow("id"));
                u.nickname = c.getString(c.getColumnIndexOrThrow("nickname"));
                u.targetSchool = c.getString(c.getColumnIndexOrThrow("target_school"));
                u.targetMajor = c.getString(c.getColumnIndexOrThrow("target_major"));
                u.targetScore = c.getInt(c.getColumnIndexOrThrow("target_score"));
                u.examDate = c.getString(c.getColumnIndexOrThrow("exam_date"));
                u.motto = c.getString(c.getColumnIndexOrThrow("motto"));
                return u;
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return null;
    }

    public void update(User u) {
        ContentValues v = new ContentValues();
        v.put("nickname", u.nickname);
        v.put("target_school", u.targetSchool);
        v.put("target_major", u.targetMajor);
        v.put("target_score", u.targetScore);
        v.put("exam_date", u.examDate);
        v.put("motto", u.motto);
        helper.getWritableDatabase().update("user", v, "id=?",
                new String[]{String.valueOf(u.id)});
    }

    public void updateExamDate(String examDate) {
        ContentValues v = new ContentValues();
        v.put("exam_date", examDate);
        helper.getWritableDatabase().update("user", v, "id=?",
                new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }
}

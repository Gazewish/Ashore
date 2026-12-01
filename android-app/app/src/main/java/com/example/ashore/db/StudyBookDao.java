package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.ashore.model.StudyBook;
import com.example.ashore.util.DateUtil;

import java.util.ArrayList;
import java.util.List;

/** 四科教材 / 真题套卷复习进度读写 */
public class StudyBookDao {

    private final DBHelper helper;

    public StudyBookDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    public long insert(String subject, String name, String unit, int currentVal, int totalVal) {
        ContentValues v = new ContentValues();
        v.put("user_id", DBHelper.DEFAULT_USER_ID);
        v.put("subject", subject);
        v.put("name", name);
        v.put("unit", (unit == null || unit.isEmpty()) ? "页" : unit);
        v.put("current_val", Math.max(0, Math.min(currentVal, totalVal)));
        v.put("total_val", Math.max(1, totalVal));
        v.put("updated_at", DateUtil.nowDateTime());
        return helper.getWritableDatabase().insert("study_book", null, v);
    }

    public void updateProgress(long id, int newCurrent, int totalVal) {
        int safeTotal = Math.max(1, totalVal);
        int safeCur = Math.max(0, Math.min(newCurrent, safeTotal));
        ContentValues v = new ContentValues();
        v.put("current_val", safeCur);
        v.put("total_val", safeTotal);
        v.put("updated_at", DateUtil.nowDateTime());
        helper.getWritableDatabase().update("study_book", v, "id=? AND user_id=?",
                new String[]{String.valueOf(id), String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }

    public void delete(long id) {
        helper.getWritableDatabase().delete("study_book", "id=? AND user_id=?",
                new String[]{String.valueOf(id), String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }

    public List<StudyBook> listAll() {
        List<StudyBook> list = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("study_book", null,
                    "user_id=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)},
                    null, null, "id DESC");
            while (c.moveToNext()) {
                StudyBook b = new StudyBook();
                b.id = c.getLong(c.getColumnIndexOrThrow("id"));
                b.subject = c.getString(c.getColumnIndexOrThrow("subject"));
                b.name = c.getString(c.getColumnIndexOrThrow("name"));
                b.unit = c.getString(c.getColumnIndexOrThrow("unit"));
                b.currentVal = c.getInt(c.getColumnIndexOrThrow("current_val"));
                b.totalVal = c.getInt(c.getColumnIndexOrThrow("total_val"));
                b.updatedAt = c.getString(c.getColumnIndexOrThrow("updated_at"));
                list.add(b);
            }
        } finally {
            if (c != null) c.close();
        }
        return list;
    }
}

package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.ashore.model.MockExam;

import java.util.ArrayList;
import java.util.List;

/**
 * 模考 / 刷题成绩读写。
 */
public class MockExamDao {

    private final DBHelper helper;

    public MockExamDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    public long insert(MockExam exam) {
        ContentValues v = toValues(exam);
        v.put("user_id", DBHelper.DEFAULT_USER_ID);
        return helper.getWritableDatabase().insert("mock_exam", null, v);
    }

    public void update(MockExam exam) {
        ContentValues v = toValues(exam);
        helper.getWritableDatabase().update("mock_exam", v, "id=? AND user_id=?",
                new String[]{String.valueOf(exam.id), String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }

    public void delete(long id) {
        helper.getWritableDatabase().delete("mock_exam", "id=? AND user_id=?",
                new String[]{String.valueOf(id), String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }

    /** 按日期倒序返回全部模考记录 */
    public List<MockExam> listAllDesc() {
        return query("date DESC, id DESC", null);
    }

    /** 按日期正序返回最近 n 条模考记录（用于折线趋势图） */
    public List<MockExam> listRecentAsc(int limit) {
        List<MockExam> desc = query("date DESC, id DESC", String.valueOf(limit));
        java.util.Collections.reverse(desc);
        return desc;
    }

    private List<MockExam> query(String orderBy, String limit) {
        List<MockExam> list = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("mock_exam", null,
                    "user_id=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)},
                    null, null, orderBy, limit);
            while (c.moveToNext()) {
                MockExam m = new MockExam();
                m.id = c.getLong(c.getColumnIndexOrThrow("id"));
                m.examName = c.getString(c.getColumnIndexOrThrow("exam_name"));
                m.date = c.getString(c.getColumnIndexOrThrow("date"));
                m.politics = c.getInt(c.getColumnIndexOrThrow("politics"));
                m.english = c.getInt(c.getColumnIndexOrThrow("english"));
                m.math = c.getInt(c.getColumnIndexOrThrow("math"));
                m.major = c.getInt(c.getColumnIndexOrThrow("major"));
                m.total = c.getInt(c.getColumnIndexOrThrow("total"));
                m.note = c.getString(c.getColumnIndexOrThrow("note"));
                list.add(m);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return list;
    }

    private ContentValues toValues(MockExam e) {
        int total = e.total > 0 ? e.total : (e.politics + e.english + e.math + e.major);
        ContentValues v = new ContentValues();
        v.put("exam_name", e.examName);
        v.put("date", e.date);
        v.put("politics", e.politics);
        v.put("english", e.english);
        v.put("math", e.math);
        v.put("major", e.major);
        v.put("total", total);
        v.put("note", e.note);
        return v;
    }
}

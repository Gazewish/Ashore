package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.ashore.model.Task;

import java.util.ArrayList;
import java.util.List;

/** 每日任务读写 */
public class TaskDao {

    private final DBHelper helper;

    public TaskDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    public List<Task> listByDate(String date) {
        List<Task> list = new ArrayList<>();
        Cursor c = null;
        try {
            c = helper.getReadableDatabase().query("task", null,
                    "user_id=? AND date=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), date},
                    null, null, "done ASC, id ASC");
            while (c.moveToNext()) {
                Task t = new Task();
                t.id = c.getLong(c.getColumnIndexOrThrow("id"));
                t.date = c.getString(c.getColumnIndexOrThrow("date"));
                t.content = c.getString(c.getColumnIndexOrThrow("content"));
                t.subject = c.getString(c.getColumnIndexOrThrow("subject"));
                t.done = c.getInt(c.getColumnIndexOrThrow("done")) == 1;
                list.add(t);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return list;
    }

    public long insert(String date, String content) {
        ContentValues v = new ContentValues();
        v.put("user_id", DBHelper.DEFAULT_USER_ID);
        v.put("date", date);
        v.put("content", content);
        v.put("done", 0);
        return helper.getWritableDatabase().insert("task", null, v);
    }

    public void setDone(long id, boolean done) {
        ContentValues v = new ContentValues();
        v.put("done", done ? 1 : 0);
        helper.getWritableDatabase().update("task", v, "id=?",
                new String[]{String.valueOf(id)});
    }

    public void delete(long id) {
        helper.getWritableDatabase().delete("task", "id=?",
                new String[]{String.valueOf(id)});
    }

    /** 返回 {已完成数, 总数} */
    public int[] stats(String date) {
        int[] result = new int[2];
        Cursor c = null;
        try {
            c = helper.getReadableDatabase().rawQuery(
                    "SELECT COUNT(*), IFNULL(SUM(done),0) FROM task WHERE user_id=? AND date=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), date});
            if (c.moveToFirst()) {
                result[1] = c.getInt(0);
                result[0] = c.getInt(1);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return result;
    }
}

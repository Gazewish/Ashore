package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.ashore.model.Memo;

import java.util.ArrayList;
import java.util.List;

/**
 * 每日复盘 / 备忘录读写（对应已建好的 memo 表）。
 */
public class MemoDao {

    private final DBHelper helper;

    public MemoDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    public long insert(String date, String content) {
        ContentValues v = new ContentValues();
        v.put("user_id", DBHelper.DEFAULT_USER_ID);
        v.put("date", date);
        v.put("content", content);
        return helper.getWritableDatabase().insert("memo", null, v);
    }

    public void update(long id, String date, String content) {
        ContentValues v = new ContentValues();
        v.put("date", date);
        v.put("content", content);
        helper.getWritableDatabase().update("memo", v, "id=? AND user_id=?",
                new String[]{String.valueOf(id), String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }

    public void delete(long id) {
        helper.getWritableDatabase().delete("memo", "id=? AND user_id=?",
                new String[]{String.valueOf(id), String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }

    public List<Memo> listRecent(int limit) {
        List<Memo> list = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("memo", null,
                    "user_id=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)},
                    null, null, "date DESC, id DESC",
                    limit > 0 ? String.valueOf(limit) : null);
            while (c.moveToNext()) {
                Memo m = new Memo();
                m.id = c.getLong(c.getColumnIndexOrThrow("id"));
                m.date = c.getString(c.getColumnIndexOrThrow("date"));
                m.content = c.getString(c.getColumnIndexOrThrow("content"));
                list.add(m);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return list;
    }
}

package com.example.ashore.db;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.ashore.model.Quote;

import java.util.ArrayList;
import java.util.List;

/** 每日一句读取 */
public class QuoteDao {

    private final DBHelper helper;

    public QuoteDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    public List<Quote> all() {
        List<Quote> list = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("quote", null, null, null, null, null, "id ASC");
            while (c.moveToNext()) {
                Quote q = new Quote();
                q.id = c.getLong(c.getColumnIndexOrThrow("id"));
                q.cnText = c.getString(c.getColumnIndexOrThrow("cn_text"));
                q.enText = c.getString(c.getColumnIndexOrThrow("en_text"));
                q.author = c.getString(c.getColumnIndexOrThrow("author"));
                q.category = c.getString(c.getColumnIndexOrThrow("category"));
                list.add(q);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return list;
    }
}

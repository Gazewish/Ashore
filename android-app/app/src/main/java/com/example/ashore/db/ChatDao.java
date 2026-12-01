package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.ashore.model.ChatMessage;
import com.example.ashore.util.DateUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 小岸 AI 对话记录读写 */
public class ChatDao {

    private final DBHelper helper;

    public ChatDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    public long insert(String role, String content) {
        ContentValues v = new ContentValues();
        v.put("user_id", DBHelper.DEFAULT_USER_ID);
        v.put("role", role);
        v.put("content", content);
        v.put("created_at", DateUtil.nowDateTime());
        return helper.getWritableDatabase().insert("chat_message", null, v);
    }

    /** 按时间正序返回最近 n 条消息 */
    public List<ChatMessage> listRecent(int limit) {
        List<ChatMessage> list = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("chat_message", null,
                    "user_id=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)},
                    null, null, "id DESC", String.valueOf(limit));
            while (c.moveToNext()) {
                ChatMessage m = new ChatMessage();
                m.id = c.getLong(c.getColumnIndexOrThrow("id"));
                m.role = c.getString(c.getColumnIndexOrThrow("role"));
                m.content = c.getString(c.getColumnIndexOrThrow("content"));
                m.createdAt = c.getString(c.getColumnIndexOrThrow("created_at"));
                list.add(m);
            }
        } finally {
            if (c != null) c.close();
        }
        Collections.reverse(list);
        return list;
    }

    public void clearAll() {
        helper.getWritableDatabase().delete("chat_message", "user_id=?",
                new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }
}

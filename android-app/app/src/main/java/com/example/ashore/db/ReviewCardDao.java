package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.ashore.model.ReviewCard;
import com.example.ashore.util.DateUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 艾宾浩斯错题 / 背诵卡片读写。
 * 间隔阶梯：1 天 -> 2 天 -> 4 天 -> 7 天 -> 15 天 -> 30 天。
 */
public class ReviewCardDao {

    public static final int[] INTERVALS = {1, 2, 4, 7, 15, 30};

    private final DBHelper helper;

    public ReviewCardDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    public long insert(String subject, String title, String answer) {
        ContentValues v = new ContentValues();
        v.put("user_id", DBHelper.DEFAULT_USER_ID);
        v.put("subject", subject);
        v.put("title", title);
        v.put("answer", answer);
        v.put("stage", 0);
        // 新卡片默认今天即可首次复习
        v.put("next_review_date", DateUtil.today());
        v.put("created_at", DateUtil.nowDateTime());
        return helper.getWritableDatabase().insert("review_card", null, v);
    }

    public void updateContent(long id, String subject, String title, String answer) {
        ContentValues v = new ContentValues();
        v.put("subject", subject);
        v.put("title", title);
        v.put("answer", answer);
        helper.getWritableDatabase().update("review_card", v, "id=? AND user_id=?",
                new String[]{String.valueOf(id), String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }

    /** 记住了：推进到下一阶段，返回下次间隔天数 */
    public int markRemembered(ReviewCard card) {
        int idx = Math.min(card.stage, INTERVALS.length - 1);
        int days = INTERVALS[idx];
        int nextStage = Math.min(card.stage + 1, INTERVALS.length - 1);
        String nextDate = DateUtil.dateAfter(days);

        ContentValues v = new ContentValues();
        v.put("stage", nextStage);
        v.put("next_review_date", nextDate);
        helper.getWritableDatabase().update("review_card", v, "id=? AND user_id=?",
                new String[]{String.valueOf(card.id), String.valueOf(DBHelper.DEFAULT_USER_ID)});
        return days;
    }

    /** 没记住：重置到第 0 阶段，明天重新复习 */
    public void markForgot(long id) {
        ContentValues v = new ContentValues();
        v.put("stage", 0);
        v.put("next_review_date", DateUtil.dateAfter(1));
        helper.getWritableDatabase().update("review_card", v, "id=? AND user_id=?",
                new String[]{String.valueOf(id), String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }

    public void delete(long id) {
        helper.getWritableDatabase().delete("review_card", "id=? AND user_id=?",
                new String[]{String.valueOf(id), String.valueOf(DBHelper.DEFAULT_USER_ID)});
    }

    /** 今日及之前到期的待复习卡片 */
    public List<ReviewCard> listDue(String today) {
        return query("user_id=? AND next_review_date<=?",
                new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), today},
                "next_review_date ASC, id DESC");
    }

    public int countDue(String today) {
        Cursor c = null;
        try {
            c = helper.getReadableDatabase().rawQuery(
                    "SELECT COUNT(*) FROM review_card WHERE user_id=? AND next_review_date<=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID), today});
            if (c.moveToFirst()) return c.getInt(0);
        } finally {
            if (c != null) c.close();
        }
        return 0;
    }

    public List<ReviewCard> listAll() {
        return query("user_id=?",
                new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)},
                "next_review_date ASC, id DESC");
    }

    private List<ReviewCard> query(String sel, String[] args, String orderBy) {
        List<ReviewCard> list = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = null;
        try {
            c = db.query("review_card", null, sel, args, null, null, orderBy);
            while (c.moveToNext()) {
                ReviewCard r = new ReviewCard();
                r.id = c.getLong(c.getColumnIndexOrThrow("id"));
                r.subject = c.getString(c.getColumnIndexOrThrow("subject"));
                r.title = c.getString(c.getColumnIndexOrThrow("title"));
                r.answer = c.getString(c.getColumnIndexOrThrow("answer"));
                r.stage = c.getInt(c.getColumnIndexOrThrow("stage"));
                r.nextReviewDate = c.getString(c.getColumnIndexOrThrow("next_review_date"));
                r.createdAt = c.getString(c.getColumnIndexOrThrow("created_at"));
                list.add(r);
            }
        } finally {
            if (c != null) c.close();
        }
        return list;
    }
}

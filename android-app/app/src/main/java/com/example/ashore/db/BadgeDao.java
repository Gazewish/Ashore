package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

/**
 * 徽章读取与解锁。
 * 解锁策略：按条件值升序，把所有已满足但未拥有的 streak 类徽章一次性补发。
 */
public class BadgeDao {

    private final DBHelper helper;

    public BadgeDao(Context context) {
        this.helper = DBHelper.get(context);
    }

    public int countAll() {
        return count("SELECT COUNT(*) FROM badge");
    }

    public int countOwned() {
        return count("SELECT COUNT(*) FROM user_badge WHERE user_id="
                + DBHelper.DEFAULT_USER_ID);
    }

    /**
     * 按连续签到天数补发徽章。
     *
     * @return 本次新解锁的徽章名（顿号分隔），没有则返回 null
     */
    public String unlockByStreak(int streak) {
        return unlockByCondition("streak", streak);
    }

    /**
     * 按累计专注分钟数补发徽章（例如「百小时」6000 分钟）。
     *
     * @return 本次新解锁的徽章名（顿号分隔），没有则返回 null
     */
    public String unlockByFocusMinutes(int totalMinutes) {
        return unlockByCondition("focus_minutes", totalMinutes);
    }

    private String unlockByCondition(String conditionType, int currentValue) {
        SQLiteDatabase db = helper.getWritableDatabase();
        StringBuilder unlocked = new StringBuilder();
        Cursor c = null;
        try {
            c = db.rawQuery(
                    "SELECT b.id, b.name FROM badge b "
                            + "WHERE b.condition_type=? AND b.condition_value<=? "
                            + "AND b.id NOT IN (SELECT badge_id FROM user_badge WHERE user_id=?) "
                            + "ORDER BY b.condition_value ASC",
                    new String[]{conditionType,
                            String.valueOf(currentValue),
                            String.valueOf(DBHelper.DEFAULT_USER_ID)});
            while (c.moveToNext()) {
                long badgeId = c.getLong(0);
                String name = c.getString(1);
                ContentValues v = new ContentValues();
                v.put("user_id", DBHelper.DEFAULT_USER_ID);
                v.put("badge_id", badgeId);
                db.insertWithOnConflict("user_badge", null, v,
                        SQLiteDatabase.CONFLICT_IGNORE);
                if (unlocked.length() > 0) {
                    unlocked.append("、");
                }
                unlocked.append(name);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return unlocked.length() == 0 ? null : unlocked.toString();
    }

    /**
     * 距离下一个连续签到徽章还差几天。
     *
     * @return 形如 "七日之约|2"（名称|还差天数），已经全部解锁则返回 null
     */
    public String nextStreakBadge(int streak) {
        Cursor c = null;
        try {
            c = helper.getReadableDatabase().rawQuery(
                    "SELECT b.name, b.condition_value FROM badge b "
                            + "WHERE b.condition_type='streak' AND b.condition_value>? "
                            + "AND b.id NOT IN (SELECT badge_id FROM user_badge WHERE user_id=?) "
                            + "ORDER BY b.condition_value ASC LIMIT 1",
                    new String[]{String.valueOf(streak),
                            String.valueOf(DBHelper.DEFAULT_USER_ID)});
            if (c.moveToFirst()) {
                int need = c.getInt(1) - streak;
                return c.getString(0) + "|" + need;
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return null;
    }

    /** 全部徽章，附带当前用户是否已拥有 */
    public java.util.List<com.example.ashore.model.Badge> all() {
        java.util.List<com.example.ashore.model.Badge> list = new java.util.ArrayList<>();
        Cursor c = null;
        try {
            c = helper.getReadableDatabase().rawQuery(
                    "SELECT b.id, b.code, b.name, b.condition_type, b.condition_value, "
                            + "CASE WHEN ub.id IS NULL THEN 0 ELSE 1 END AS owned "
                            + "FROM badge b LEFT JOIN user_badge ub "
                            + "ON ub.badge_id=b.id AND ub.user_id=? "
                            + "ORDER BY b.condition_value ASC",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)});
            while (c.moveToNext()) {
                com.example.ashore.model.Badge b = new com.example.ashore.model.Badge();
                b.id = c.getLong(0);
                b.code = c.getString(1);
                b.name = c.getString(2);
                b.conditionType = c.getString(3);
                b.conditionValue = c.getInt(4);
                b.owned = c.getInt(5) == 1;
                list.add(b);
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return list;
    }

    /** 已拥有的徽章名列表，用于「我的」页面展示 */
    public java.util.List<String> ownedNames() {
        java.util.List<String> list = new java.util.ArrayList<>();
        Cursor c = null;
        try {
            c = helper.getReadableDatabase().rawQuery(
                    "SELECT b.name FROM user_badge ub JOIN badge b ON b.id=ub.badge_id "
                            + "WHERE ub.user_id=? ORDER BY b.condition_value ASC",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)});
            while (c.moveToNext()) {
                list.add(c.getString(0));
            }
        } finally {
            if (c != null) {
                c.close();
            }
        }
        return list;
    }

    private int count(String sql) {
        Cursor c = null;
        try {
            c = helper.getReadableDatabase().rawQuery(sql, null);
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
}

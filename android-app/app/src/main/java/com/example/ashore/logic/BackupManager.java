package com.example.ashore.logic;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.ashore.db.BadgeDao;
import com.example.ashore.db.CheckinDao;
import com.example.ashore.db.DBHelper;
import com.example.ashore.db.MockExamDao;
import com.example.ashore.db.SessionDao;
import com.example.ashore.db.UserDao;
import com.example.ashore.model.Checkin;
import com.example.ashore.model.MockExam;
import com.example.ashore.model.User;
import com.example.ashore.util.DateUtil;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.List;

/**
 * 本地数据备份 / 恢复 与 学习报告文本生成（零外部依赖，仅用 org.json + SQLite）。
 */
public class BackupManager {

    private static final int BACKUP_SCHEMA_VERSION = 1;

    /** 生成可分享 / 可复制的备考阶段学习报告 */
    public static String buildStudyReport(Context context) {
        UserDao userDao = new UserDao(context);
        SessionDao sessionDao = new SessionDao(context);
        CheckinDao checkinDao = new CheckinDao(context);
        BadgeDao badgeDao = new BadgeDao(context);
        MockExamDao mockExamDao = new MockExamDao(context);

        User u = userDao.get();
        String today = DateUtil.today();
        int totalFocusMin = sessionDao.totalFocusMinutes();

        Calendar c = Calendar.getInstance();
        int[] monthDays = sessionDao.minutesByDayOfMonth(
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1);
        int monthFocusMin = 0;
        for (int m : monthDays) {
            monthFocusMin += m;
        }

        Checkin latestCheckin = checkinDao.latest();
        int streak = latestCheckin == null ? 0 : latestCheckin.streakDays;
        int totalCheckins = checkinDao.countAll();
        List<String> badges = badgeDao.ownedNames();
        List<MockExam> mocks = mockExamDao.listAllDesc();

        StringBuilder sb = new StringBuilder();
        sb.append("【研岸 Ashore · 备考学习报告】\n");
        sb.append("生成日期：").append(today).append("\n\n");

        if (u != null) {
            int left = DateUtil.daysBetween(today, u.examDate);
            sb.append("目标院校：").append(orDash(u.targetSchool))
                    .append(" · ").append(orDash(u.targetMajor)).append("\n");
            if (u.targetScore > 0) {
                sb.append("目标分数：").append(u.targetScore).append(" 分\n");
            }
            sb.append("距考试日：").append(Math.max(0, left)).append(" 天（").append(u.examDate).append("）\n");
            if (u.motto != null && !u.motto.trim().isEmpty()) {
                sb.append("我的誓言：「").append(u.motto.trim()).append("」\n");
            }
            sb.append("\n");
        }

        sb.append("—— 学习与打卡 ——\n");
        sb.append("累计专注：").append(totalFocusMin).append(" 分钟（约 ")
                .append(String.format(java.util.Locale.CHINA, "%.1f", totalFocusMin / 60f))
                .append(" 小时）\n");
        sb.append("本月专注：").append(monthFocusMin).append(" 分钟\n");
        sb.append("签到统计：累计 ").append(totalCheckins).append(" 天，当前连续 ")
                .append(streak).append(" 天\n");
        sb.append("已获徽章：").append(badges.isEmpty() ? "暂无" : join(badges, "、")).append("\n");

        if (!mocks.isEmpty()) {
            int best = 0;
            for (MockExam m : mocks) {
                if (m.total > best) best = m.total;
            }
            MockExam last = mocks.get(0);
            sb.append("\n—— 模考追踪 ——\n");
            sb.append("记录次数：").append(mocks.size()).append(" 次\n");
            sb.append("最近一次：").append(last.examName).append("（").append(last.date)
                    .append("）总分 ").append(last.total).append(" 分\n");
            sb.append("历史最高：").append(best).append(" 分\n");
        }

        return sb.toString().trim();
    }

    /** 将本地全部用户数据序列化为 JSON 字符串 */
    public static String exportJson(Context context) throws JSONException {
        SQLiteDatabase db = DBHelper.get(context).getReadableDatabase();
        JSONObject root = new JSONObject();
        root.put("app", "Ashore");
        root.put("schema_version", BACKUP_SCHEMA_VERSION);
        root.put("exported_at", DateUtil.nowDateTime());

        root.put("user", dumpUser(db));
        root.put("session", dumpTable(db, "session",
                new String[]{"type", "subject", "start_time", "end_time",
                        "duration_sec", "date", "interrupted", "interrupt_count"}));
        root.put("checkin", dumpTable(db, "checkin",
                new String[]{"date", "checkin_time", "streak_days", "checkin_type"}));
        root.put("task", dumpTable(db, "task",
                new String[]{"date", "content", "subject", "done"}));
        root.put("daily_metric", dumpTable(db, "daily_metric",
                new String[]{"date", "metric_type", "value"}));
        root.put("memo", dumpTable(db, "memo",
                new String[]{"date", "content"}));
        root.put("mock_exam", dumpTable(db, "mock_exam",
                new String[]{"exam_name", "date", "politics", "english",
                        "math", "major", "total", "note"}));
        root.put("owned_badges", dumpOwnedBadgeCodes(db));

        return root.toString(2);
    }

    /** 从 JSON 字符串在事务中恢复全部用户数据 */
    public static String importJson(Context context, String jsonText) throws JSONException {
        JSONObject root = new JSONObject(jsonText);
        if (!"Ashore".equals(root.optString("app"))) {
            throw new JSONException("不是有效的研岸备份文件");
        }

        SQLiteDatabase db = DBHelper.get(context).getWritableDatabase();
        int sessions = 0, checkins = 0, tasks = 0, memos = 0, mocks = 0;

        db.beginTransaction();
        try {
            String uid = String.valueOf(DBHelper.DEFAULT_USER_ID);
            db.delete("session", "user_id=?", new String[]{uid});
            db.delete("checkin", "user_id=?", new String[]{uid});
            db.delete("task", "user_id=?", new String[]{uid});
            db.delete("daily_metric", "user_id=?", new String[]{uid});
            db.delete("memo", "user_id=?", new String[]{uid});
            db.delete("mock_exam", "user_id=?", new String[]{uid});
            db.delete("user_badge", "user_id=?", new String[]{uid});

            JSONObject u = root.optJSONObject("user");
            if (u != null) {
                ContentValues v = new ContentValues();
                v.put("nickname", u.optString("nickname", "考研人"));
                v.put("target_school", u.optString("target_school", ""));
                v.put("target_major", u.optString("target_major", ""));
                v.put("target_score", u.optInt("target_score", 380));
                v.put("exam_date", u.optString("exam_date", DateUtil.DEFAULT_EXAM_DATE));
                v.put("motto", u.optString("motto", ""));
                db.update("user", v, "id=?", new String[]{uid});
            }

            sessions = restoreSessions(db, root.optJSONArray("session"));
            checkins = restoreCheckins(db, root.optJSONArray("checkin"));
            tasks = restoreTasks(db, root.optJSONArray("task"));
            restoreMetrics(db, root.optJSONArray("daily_metric"));
            memos = restoreMemos(db, root.optJSONArray("memo"));
            mocks = restoreMockExams(db, root.optJSONArray("mock_exam"));
            restoreOwnedBadges(db, root.optJSONArray("owned_badges"));

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }

        return "恢复成功：" + sessions + " 条计时、" + checkins + " 条签到、"
                + tasks + " 条任务、" + memos + " 条复盘、" + mocks + " 条模考";
    }

    // ------------------------------------------------------------------ dump helpers

    private static JSONObject dumpUser(SQLiteDatabase db) throws JSONException {
        JSONObject obj = new JSONObject();
        Cursor c = null;
        try {
            c = db.query("user", null, "id=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)},
                    null, null, null, "1");
            if (c.moveToFirst()) {
                obj.put("nickname", c.getString(c.getColumnIndexOrThrow("nickname")));
                obj.put("target_school", c.getString(c.getColumnIndexOrThrow("target_school")));
                obj.put("target_major", c.getString(c.getColumnIndexOrThrow("target_major")));
                obj.put("target_score", c.getInt(c.getColumnIndexOrThrow("target_score")));
                obj.put("exam_date", c.getString(c.getColumnIndexOrThrow("exam_date")));
                obj.put("motto", c.getString(c.getColumnIndexOrThrow("motto")));
            }
        } finally {
            if (c != null) c.close();
        }
        return obj;
    }

    private static JSONArray dumpTable(SQLiteDatabase db, String table, String[] cols) throws JSONException {
        JSONArray arr = new JSONArray();
        Cursor c = null;
        try {
            c = db.query(table, cols, "user_id=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)},
                    null, null, "id ASC");
            while (c.moveToNext()) {
                JSONObject obj = new JSONObject();
                for (int i = 0; i < cols.length; i++) {
                    int type = c.getType(i);
                    if (type == Cursor.FIELD_TYPE_INTEGER) {
                        obj.put(cols[i], c.getLong(i));
                    } else if (type == Cursor.FIELD_TYPE_FLOAT) {
                        obj.put(cols[i], c.getDouble(i));
                    } else if (type == Cursor.FIELD_TYPE_STRING) {
                        obj.put(cols[i], c.getString(i));
                    }
                }
                arr.put(obj);
            }
        } finally {
            if (c != null) c.close();
        }
        return arr;
    }

    private static JSONArray dumpOwnedBadgeCodes(SQLiteDatabase db) {
        JSONArray arr = new JSONArray();
        Cursor c = null;
        try {
            c = db.rawQuery(
                    "SELECT b.code FROM user_badge ub JOIN badge b ON b.id=ub.badge_id WHERE ub.user_id=?",
                    new String[]{String.valueOf(DBHelper.DEFAULT_USER_ID)});
            while (c.moveToNext()) {
                arr.put(c.getString(0));
            }
        } finally {
            if (c != null) c.close();
        }
        return arr;
    }

    // ------------------------------------------------------------------ restore helpers

    private static int restoreSessions(SQLiteDatabase db, JSONArray arr) {
        if (arr == null) return 0;
        int count = 0;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            ContentValues v = new ContentValues();
            v.put("user_id", DBHelper.DEFAULT_USER_ID);
            v.put("type", o.optString("type", "focus"));
            v.put("subject", o.optString("subject", ""));
            v.put("start_time", o.optString("start_time", ""));
            if (o.has("end_time") && !o.isNull("end_time")) {
                v.put("end_time", o.optString("end_time"));
            }
            v.put("duration_sec", o.optInt("duration_sec", 0));
            v.put("date", o.optString("date", ""));
            v.put("interrupted", o.optInt("interrupted", 0));
            v.put("interrupt_count", o.optInt("interrupt_count", 0));
            if (db.insert("session", null, v) > 0) count++;
        }
        return count;
    }

    private static int restoreCheckins(SQLiteDatabase db, JSONArray arr) {
        if (arr == null) return 0;
        int count = 0;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            ContentValues v = new ContentValues();
            v.put("user_id", DBHelper.DEFAULT_USER_ID);
            v.put("date", o.optString("date", ""));
            v.put("checkin_time", o.optString("checkin_time", "08:00:00"));
            v.put("streak_days", o.optInt("streak_days", 1));
            v.put("checkin_type", o.optString("checkin_type", "normal"));
            if (db.insertWithOnConflict("checkin", null, v, SQLiteDatabase.CONFLICT_IGNORE) > 0) {
                count++;
            }
        }
        return count;
    }

    private static int restoreTasks(SQLiteDatabase db, JSONArray arr) {
        if (arr == null) return 0;
        int count = 0;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            ContentValues v = new ContentValues();
            v.put("user_id", DBHelper.DEFAULT_USER_ID);
            v.put("date", o.optString("date", ""));
            v.put("content", o.optString("content", ""));
            v.put("subject", o.optString("subject", ""));
            v.put("done", o.optInt("done", 0));
            if (db.insert("task", null, v) > 0) count++;
        }
        return count;
    }

    private static void restoreMetrics(SQLiteDatabase db, JSONArray arr) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            ContentValues v = new ContentValues();
            v.put("user_id", DBHelper.DEFAULT_USER_ID);
            v.put("date", o.optString("date", ""));
            v.put("metric_type", o.optString("metric_type", ""));
            v.put("value", o.optInt("value", 0));
            db.insertWithOnConflict("daily_metric", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        }
    }

    private static int restoreMemos(SQLiteDatabase db, JSONArray arr) {
        if (arr == null) return 0;
        int count = 0;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            ContentValues v = new ContentValues();
            v.put("user_id", DBHelper.DEFAULT_USER_ID);
            v.put("date", o.optString("date", ""));
            v.put("content", o.optString("content", ""));
            if (db.insert("memo", null, v) > 0) count++;
        }
        return count;
    }

    private static int restoreMockExams(SQLiteDatabase db, JSONArray arr) {
        if (arr == null) return 0;
        int count = 0;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            ContentValues v = new ContentValues();
            v.put("user_id", DBHelper.DEFAULT_USER_ID);
            v.put("exam_name", o.optString("exam_name", "全真模考"));
            v.put("date", o.optString("date", ""));
            v.put("politics", o.optInt("politics", 0));
            v.put("english", o.optInt("english", 0));
            v.put("math", o.optInt("math", 0));
            v.put("major", o.optInt("major", 0));
            v.put("total", o.optInt("total", 0));
            v.put("note", o.optString("note", ""));
            if (db.insert("mock_exam", null, v) > 0) count++;
        }
        return count;
    }

    private static void restoreOwnedBadges(SQLiteDatabase db, JSONArray arr) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            String code = arr.optString(i, "");
            if (code.isEmpty()) continue;
            Cursor c = null;
            try {
                c = db.query("badge", new String[]{"id"}, "code=?",
                        new String[]{code}, null, null, null, "1");
                if (c.moveToFirst()) {
                    ContentValues v = new ContentValues();
                    v.put("user_id", DBHelper.DEFAULT_USER_ID);
                    v.put("badge_id", c.getLong(0));
                    db.insertWithOnConflict("user_badge", null, v, SQLiteDatabase.CONFLICT_IGNORE);
                }
            } finally {
                if (c != null) c.close();
            }
        }
    }

    private static String orDash(String s) {
        return (s == null || s.trim().isEmpty()) ? "待填写" : s.trim();
    }

    private static String join(List<String> list, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(list.get(i));
        }
        return sb.toString();
    }
}

package com.example.ashore.logic;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.ashore.db.DBHelper;
import com.example.ashore.db.UserDao;
import com.example.ashore.model.User;
import com.example.ashore.util.DateUtil;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 研岸云账号客户端：统一对接 Spring Boot (:8080) 的登录、注册、会话校验、修改密码与目标同步接口。
 */
public class AuthClient {

    private static final String PREF = "ashore_cloud_auth";
    private static final String KEY_TOKEN = "token";
    private static final String KEY_USERNAME = "username";
    private static final String KEY_NICKNAME = "nickname";

    public interface AuthCallback {
        void onSuccess(String message);
        void onError(String error);
    }

    private final Context appContext;
    private final SharedPreferences sp;

    public AuthClient(Context context) {
        this.appContext = context.getApplicationContext();
        this.sp = appContext.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public String getToken() { return sp.getString(KEY_TOKEN, ""); }
    public String getUsername() { return sp.getString(KEY_USERNAME, ""); }
    public String getNickname() { return sp.getString(KEY_NICKNAME, ""); }
    public boolean hasSavedSession() { return !getToken().isEmpty() && !getUsername().isEmpty(); }

    public void logout() {
        sp.edit().clear().apply();
    }

    public String getBackendUrl() {
        return new AiCoachClient(appContext).getSpringUrl();
    }

    public void setBackendUrl(String url) {
        AiCoachClient ai = new AiCoachClient(appContext);
        ai.saveConfig(ai.isUseSpringBackend(), url, ai.getBaseUrl(), ai.getApiKey(), ai.getModel());
    }

    /** 校验本地已有 Token 在服务端是否依然有效（未过期且账号未被 Admin 禁用） */
    public void verifySession(AuthCallback cb) {
        String token = getToken();
        if (token.isEmpty()) {
            cb.onError("尚未登录");
            return;
        }
        new Thread(() -> {
            try {
                HttpResult r = request("GET", "/api/auth/me", null, token);
                if (r.code >= 200 && r.code < 300) {
                    JSONObject obj = new JSONObject(r.body);
                    JSONObject u = obj.optJSONObject("user");
                    if (u != null) {
                        saveSessionAndSyncLocal(token, u);
                    }
                    cb.onSuccess("会话有效");
                } else {
                    logout();
                    cb.onError(parseError(r.body, "登录状态已失效，请重新登录"));
                }
            } catch (Exception e) {
                cb.onError("无法连接服务器：" + e.getMessage());
            }
        }, "ashore-auth-me").start();
    }

    /** 登录 */
    public void login(String username, String password, AuthCallback cb) {
        new Thread(() -> {
            try {
                JSONObject req = new JSONObject();
                req.put("username", username);
                req.put("password", password);
                HttpResult r = request("POST", "/api/auth/login", req.toString(), null);
                if (r.code >= 200 && r.code < 300) {
                    JSONObject obj = new JSONObject(r.body);
                    String token = obj.optString("token", "");
                    JSONObject u = obj.optJSONObject("user");
                    saveSessionAndSyncLocal(token, u);
                    cb.onSuccess("登录成功");
                } else {
                    cb.onError(parseError(r.body, "账号或密码错误"));
                }
            } catch (Exception e) {
                cb.onError("连接研岸后端失败（" + getBackendUrl() + "）：" + e.getMessage());
            }
        }, "ashore-auth-login").start();
    }

    /** 注册新账号（自动附带当前本地目标信息） */
    public void register(String username, String password, String nickname, AuthCallback cb) {
        new Thread(() -> {
            try {
                User local = new UserDao(appContext).get();
                JSONObject req = new JSONObject();
                req.put("username", username);
                req.put("password", password);
                req.put("nickname", (nickname == null || nickname.trim().isEmpty()) ? username : nickname.trim());
                if (local != null) {
                    req.put("targetSchool", local.targetSchool);
                    req.put("targetMajor", local.targetMajor);
                    req.put("targetScore", local.targetScore);
                    req.put("examDate", local.examDate);
                }
                HttpResult r = request("POST", "/api/auth/register", req.toString(), null);
                if (r.code >= 200 && r.code < 300) {
                    JSONObject obj = new JSONObject(r.body);
                    String token = obj.optString("token", "");
                    JSONObject u = obj.optJSONObject("user");
                    saveSessionAndSyncLocal(token, u);
                    cb.onSuccess("注册成功，欢迎来到研岸！");
                } else {
                    cb.onError(parseError(r.body, "注册失败"));
                }
            } catch (Exception e) {
                cb.onError("连接研岸后端失败（" + getBackendUrl() + "）：" + e.getMessage());
            }
        }, "ashore-auth-reg").start();
    }

    /** 当前登录用户修改密码 */
    public void changePassword(String oldPassword, String newPassword, AuthCallback cb) {
        String token = getToken();
        if (token.isEmpty()) {
            cb.onError("请先登录");
            return;
        }
        new Thread(() -> {
            try {
                JSONObject req = new JSONObject();
                req.put("oldPassword", oldPassword);
                req.put("newPassword", newPassword);
                HttpResult r = request("POST", "/api/auth/change-password", req.toString(), token);
                if (r.code >= 200 && r.code < 300) {
                    logout();
                    cb.onSuccess("密码修改成功，请用新密码重新登录");
                } else {
                    cb.onError(parseError(r.body, "修改密码失败"));
                }
            } catch (Exception e) {
                cb.onError("网络异常：" + e.getMessage());
            }
        }, "ashore-auth-pwd").start();
    }

    /** 静默同步手机端修改后的目标院校/专业/分数/考试日期至 Spring 后端 */
    public void syncProfileAsync(User u) {
        String token = getToken();
        if (token.isEmpty() || u == null) return;
        new Thread(() -> {
            try {
                JSONObject req = new JSONObject();
                req.put("nickname", u.nickname);
                req.put("targetSchool", u.targetSchool);
                req.put("targetMajor", u.targetMajor);
                req.put("targetScore", u.targetScore);
                req.put("examDate", u.examDate);
                request("PUT", "/api/auth/profile", req.toString(), token);
            } catch (Exception ignored) {
            }
        }, "ashore-sync-profile").start();
    }

    /** 将本机 SQLite 全部学习看板数据异步同步至云端，供网页端 /studio/ 实时展示与 AI 引用 */
    public void syncStudySnapshotAsync(AuthCallback cb) {
        String token = getToken();
        if (token.isEmpty()) {
            if (cb != null) cb.onError("请先登录云账号");
            return;
        }
        new Thread(() -> {
            try {
                String payload = buildStudySnapshotJson();
                HttpResult r = request("POST", "/api/sync/my-snapshot", payload, token);
                if (r.code >= 200 && r.code < 300) {
                    if (cb != null) cb.onSuccess("已同步至云端，网页端刷新即可查看");
                } else {
                    if (cb != null) cb.onError(parseError(r.body, "同步失败（HTTP " + r.code + "）"));
                }
            } catch (Exception e) {
                if (cb != null) cb.onError("同步失败：" + e.getMessage());
            }
        }, "ashore-sync-snapshot").start();
    }

    private String buildStudySnapshotJson() throws Exception {
        String today = DateUtil.today();
        com.example.ashore.db.SessionDao sessionDao = new com.example.ashore.db.SessionDao(appContext);
        com.example.ashore.db.CheckinDao checkinDao = new com.example.ashore.db.CheckinDao(appContext);
        com.example.ashore.db.TaskDao taskDao = new com.example.ashore.db.TaskDao(appContext);
        com.example.ashore.db.StudyBookDao bookDao = new com.example.ashore.db.StudyBookDao(appContext);
        com.example.ashore.db.MockExamDao mockDao = new com.example.ashore.db.MockExamDao(appContext);
        com.example.ashore.db.ReviewCardDao reviewDao = new com.example.ashore.db.ReviewCardDao(appContext);
        com.example.ashore.db.MemoDao memoDao = new com.example.ashore.db.MemoDao(appContext);
        com.example.ashore.db.BadgeDao badgeDao = new com.example.ashore.db.BadgeDao(appContext);
        User u = new UserDao(appContext).get();

        JSONObject root = new JSONObject();
        root.put("synced", true);
        root.put("synced_at", DateUtil.nowDateTime());
        root.put("study_context", new AiCoachClient(appContext).buildStudyContext());

        JSONObject summary = new JSONObject();
        summary.put("today_focus_min", sessionDao.sumMinutes(today, com.example.ashore.model.Session.TYPE_FOCUS));
        summary.put("total_focus_min", sessionDao.totalFocusMinutes());
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int[] monthDays = sessionDao.minutesByDayOfMonth(
                cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1);
        int monthFocus = 0;
        for (int m : monthDays) monthFocus += m;
        summary.put("month_focus_min", monthFocus);

        com.example.ashore.model.Checkin latest = checkinDao.latest();
        summary.put("streak_days", latest == null ? 0 : latest.streakDays);
        summary.put("total_checkins", checkinDao.countAll());
        summary.put("checked_in_today", checkinDao.findByDate(today) != null);
        summary.put("due_reviews", reviewDao.countDue(today));
        summary.put("total_reviews", reviewDao.listAll().size());
        summary.put("days_left", u == null ? 0 : Math.max(0, DateUtil.daysBetween(today, u.examDate)));
        summary.put("target_score", u == null ? 380 : u.targetScore);

        org.json.JSONArray badgesArr = new org.json.JSONArray();
        for (String bName : badgeDao.ownedNames()) badgesArr.put(bName);
        summary.put("owned_badges", badgesArr);

        int[] last7 = sessionDao.lastDaysMinutes(7, com.example.ashore.model.Session.TYPE_FOCUS);
        org.json.JSONArray last7Arr = new org.json.JSONArray();
        org.json.JSONArray last7Dates = new org.json.JSONArray();
        for (int i = 0; i < 7; i++) {
            last7Arr.put(last7[i]);
            String d = DateUtil.dateBefore(6 - i);
            last7Dates.put(d.length() >= 10 ? d.substring(5, 10) : d);
        }
        summary.put("last7_minutes", last7Arr);
        summary.put("last7_dates", last7Dates);
        root.put("summary", summary);

        org.json.JSONArray tasksArr = new org.json.JSONArray();
        for (com.example.ashore.model.Task t : taskDao.listByDate(today)) {
            JSONObject o = new JSONObject();
            o.put("content", t.content);
            o.put("done", t.done);
            tasksArr.put(o);
        }
        root.put("tasks", tasksArr);

        org.json.JSONArray booksArr = new org.json.JSONArray();
        for (com.example.ashore.model.StudyBook b : bookDao.listAll()) {
            JSONObject o = new JSONObject();
            o.put("subject", b.subject);
            o.put("name", b.name);
            o.put("currentVal", b.currentVal);
            o.put("totalVal", b.totalVal);
            o.put("unit", b.unit);
            o.put("percent", b.percent());
            booksArr.put(o);
        }
        root.put("books", booksArr);

        org.json.JSONArray mocksArr = new org.json.JSONArray();
        java.util.List<com.example.ashore.model.MockExam> mocks = mockDao.listAllDesc();
        for (int i = 0; i < Math.min(mocks.size(), 6); i++) {
            com.example.ashore.model.MockExam m = mocks.get(i);
            JSONObject o = new JSONObject();
            o.put("examName", m.examName);
            o.put("date", m.date);
            o.put("politics", m.politics);
            o.put("english", m.english);
            o.put("math", m.math);
            o.put("major", m.major);
            o.put("total", m.total);
            mocksArr.put(o);
        }
        root.put("mocks", mocksArr);

        org.json.JSONArray memosArr = new org.json.JSONArray();
        for (com.example.ashore.model.Memo m : memoDao.listRecent(5)) {
            JSONObject o = new JSONObject();
            o.put("date", m.date);
            o.put("content", m.content);
            memosArr.put(o);
        }
        root.put("memos", memosArr);

        return root.toString();
    }

    private void saveSessionAndSyncLocal(String token, JSONObject uObj) {
        String username = uObj == null ? "" : uObj.optString("username", "");
        String nickname = uObj == null ? "" : uObj.optString("nickname", username);
        sp.edit()
                .putString(KEY_TOKEN, token)
                .putString(KEY_USERNAME, username)
                .putString(KEY_NICKNAME, nickname)
                .apply();

        if (uObj != null) {
            UserDao userDao = new UserDao(appContext);
            User local = userDao.get();
            if (local == null) {
                local = new User();
                local.id = DBHelper.DEFAULT_USER_ID;
                local.examDate = DateUtil.DEFAULT_EXAM_DATE;
            }
            if (!nickname.isEmpty()) local.nickname = nickname;
            String school = uObj.optString("targetSchool", "");
            String major = uObj.optString("targetMajor", "");
            int score = uObj.optInt("targetScore", 0);
            String examDate = uObj.optString("examDate", "");
            if (!school.isEmpty()) local.targetSchool = school;
            if (!major.isEmpty()) local.targetMajor = major;
            if (score > 0) local.targetScore = score;
            if (examDate.matches("\\d{4}-\\d{2}-\\d{2}")) local.examDate = examDate;
            userDao.update(local);
        }
    }

    private static class HttpResult {
        final int code;
        final String body;
        HttpResult(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private HttpResult request(String method, String path, String jsonBody, String bearerToken) throws Exception {
        URL url = new URL(getBackendUrl() + path);
        // 显式绕过系统/模拟器代理，避免 10.0.2.2 或局域网地址被转发到外部代理导致超时
        HttpURLConnection conn = (HttpURLConnection) url.openConnection(java.net.Proxy.NO_PROXY);
        conn.setRequestMethod(method);
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(12000);
        conn.setRequestProperty("Accept", "application/json");
        if (bearerToken != null && !bearerToken.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + bearerToken);
        }
        if (jsonBody != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
                os.flush();
            }
        }
        int code = conn.getResponseCode();
        InputStream in = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
        }
        conn.disconnect();
        return new HttpResult(code, sb.toString());
    }

    private String parseError(String body, String fallback) {
        try {
            String err = new JSONObject(body).optString("error", "");
            return err.isEmpty() ? fallback : err;
        } catch (Exception e) {
            return fallback;
        }
    }
}

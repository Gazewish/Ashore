package com.example.ashore.logic;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.ashore.db.CheckinDao;
import com.example.ashore.db.MockExamDao;
import com.example.ashore.db.ReviewCardDao;
import com.example.ashore.db.SessionDao;
import com.example.ashore.db.StudyBookDao;
import com.example.ashore.db.TaskDao;
import com.example.ashore.db.UserDao;
import com.example.ashore.model.ChatMessage;
import com.example.ashore.model.Checkin;
import com.example.ashore.model.MockExam;
import com.example.ashore.model.Session;
import com.example.ashore.model.StudyBook;
import com.example.ashore.model.Task;
import com.example.ashore.model.User;
import com.example.ashore.util.DateUtil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 「小岸」考研智能体核心客户端：
 * 1. 自动从本机 SQLite 汇总用户真实备考画像（倒计时、四科专注时长、模考分差、任务、待复习卡片、书单进度）；
 * 2. 若用户已配置兼容 OpenAI 格式的 API Key（DeepSeek / 通义千问 / 智谱 / OpenAI / 自定义代理），
 *    直接通过 HttpURLConnection 请求真实大模型；
 * 3. 若未配置 Key 或断网，自动降级为基于本机真实数据的本地智能分析引擎，确保点开即可实用。
 */
public class AiCoachClient {

    private static final String PREF = "ashore_ai_config";
    private static final String KEY_USE_SPRING = "use_spring_backend";
    private static final String KEY_SPRING_URL = "spring_backend_url";
    private static final String KEY_BASE_URL = "base_url";
    private static final String KEY_API_KEY = "api_key";
    private static final String KEY_MODEL = "model";

    /** 默认指向公网阿里云 Spring Boot 网关（也可在登录页底部随时改回本地 10.0.2.2:8080） */
    public static final String DEFAULT_SPRING_URL = "http://121.199.31.164:18080";
    public static final String DEFAULT_BASE_URL = "https://api.deepseek.com/v1";
    public static final String DEFAULT_MODEL = "deepseek-chat";

    public interface Callback {
        void onResult(String reply, boolean fromOnlineApi);
    }

    private final Context appContext;
    private final SharedPreferences sp;

    public AiCoachClient(Context context) {
        this.appContext = context.getApplicationContext();
        this.sp = appContext.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public boolean isUseSpringBackend() {
        return sp.getBoolean(KEY_USE_SPRING, true);
    }

    public String getSpringUrl() {
        return sp.getString(KEY_SPRING_URL, DEFAULT_SPRING_URL);
    }

    public String getBaseUrl() {
        return sp.getString(KEY_BASE_URL, DEFAULT_BASE_URL);
    }

    public String getApiKey() {
        return sp.getString(KEY_API_KEY, "");
    }

    public String getModel() {
        return sp.getString(KEY_MODEL, DEFAULT_MODEL);
    }

    public boolean isOnlineConfigured() {
        return !getApiKey().trim().isEmpty() && !getBaseUrl().trim().isEmpty();
    }

    public void saveConfig(boolean useSpring, String springUrl, String baseUrl, String apiKey, String model) {
        String cleanSpring = trimTrailingSlash(springUrl);
        String cleanUrl = trimTrailingSlash(baseUrl);
        sp.edit()
                .putBoolean(KEY_USE_SPRING, useSpring)
                .putString(KEY_SPRING_URL, cleanSpring.isEmpty() ? DEFAULT_SPRING_URL : cleanSpring)
                .putString(KEY_BASE_URL, cleanUrl.isEmpty() ? DEFAULT_BASE_URL : cleanUrl)
                .putString(KEY_API_KEY, apiKey == null ? "" : apiKey.trim())
                .putString(KEY_MODEL, (model == null || model.trim().isEmpty()) ? DEFAULT_MODEL : model.trim())
                .apply();
    }

    private String trimTrailingSlash(String s) {
        String r = s == null ? "" : s.trim();
        while (r.endsWith("/")) {
            r = r.substring(0, r.length() - 1);
        }
        return r;
    }

    /** 异步向小岸提问：优先走 Spring Boot -> Python AI 后端，其次直连大模型，最后本地诊断兜底 */
    public void ask(String userPrompt, List<ChatMessage> history, Callback callback) {
        new Thread(() -> {
            String contextSummary = buildStudyContext();
            if (isUseSpringBackend()) {
                try {
                    String springReply = callSpringBackend(contextSummary, history, userPrompt);
                    if (springReply != null && !springReply.trim().isEmpty()) {
                        callback.onResult(springReply.trim(), true);
                        return;
                    }
                } catch (Exception e) {
                    if (!isOnlineConfigured()) {
                        String fallback = buildLocalSmartReply(userPrompt)
                                + "\n\n（注：未连上 Spring 后端 " + getSpringUrl()
                                + "，已自动切换为手机本地诊断模式）";
                        callback.onResult(fallback, false);
                        return;
                    }
                }
            }
            if (isOnlineConfigured()) {
                try {
                    String onlineReply = callOpenAiCompatible(contextSummary, history, userPrompt);
                    if (onlineReply != null && !onlineReply.trim().isEmpty()) {
                        callback.onResult(onlineReply.trim(), true);
                        return;
                    }
                } catch (Exception e) {
                    String fallback = buildLocalSmartReply(userPrompt)
                            + "\n\n（注：在线大模型请求失败：" + e.getMessage()
                            + "，已自动切换为本地数据分析模式）";
                    callback.onResult(fallback, false);
                    return;
                }
            }
            callback.onResult(buildLocalSmartReply(userPrompt), false);
        }, "ashore-ai-worker").start();
    }

    /** 请求 Spring Boot 业务网关（/api/ai/chat），由 Spring 转发至 Python FastAPI AI 微服务 */
    private String callSpringBackend(String studyContext, List<ChatMessage> history, String userPrompt) throws Exception {
        URL url = new URL(getSpringUrl() + "/api/ai/chat");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection(java.net.Proxy.NO_PROXY);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(50000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

        JSONObject body = new JSONObject();
        body.put("message", userPrompt);
        body.put("study_context", studyContext);

        JSONArray histArr = new JSONArray();
        if (history != null) {
            int start = Math.max(0, history.size() - 8);
            for (int i = start; i < history.size(); i++) {
                ChatMessage m = history.get(i);
                JSONObject item = new JSONObject();
                item.put("role", ChatMessage.ROLE_USER.equals(m.role) ? "user" : "assistant");
                item.put("content", m.content);
                histArr.put(item);
            }
        }
        body.put("history", histArr);

        // 若用户在 App 里填了 API Key，也一并传给后端透传至 Python AI 服务
        if (isOnlineConfigured()) {
            body.put("api_key", getApiKey());
            body.put("base_url", getBaseUrl());
            body.put("model", getModel());
        }

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            os.flush();
        }

        int code = conn.getResponseCode();
        InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder resp = new StringBuilder();
        if (stream != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    resp.append(line);
                }
            }
        }
        conn.disconnect();

        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code + " " + resp.toString());
        }
        JSONObject root = new JSONObject(resp.toString());
        return root.optString("reply", "");
    }

    /** 汇总本机真实备考上下文，注入 System Prompt */
    public String buildStudyContext() {
        String today = DateUtil.today();
        User u = new UserDao(appContext).get();
        SessionDao sessionDao = new SessionDao(appContext);
        CheckinDao checkinDao = new CheckinDao(appContext);
        TaskDao taskDao = new TaskDao(appContext);
        MockExamDao mockDao = new MockExamDao(appContext);
        ReviewCardDao reviewDao = new ReviewCardDao(appContext);
        StudyBookDao bookDao = new StudyBookDao(appContext);

        StringBuilder sb = new StringBuilder();
        sb.append("当前日期：").append(today).append("\n");
        if (u != null) {
            int left = DateUtil.daysBetween(today, u.examDate);
            sb.append("目标院校/专业：").append(orDash(u.targetSchool))
                    .append(" / ").append(orDash(u.targetMajor)).append("\n");
            sb.append("目标总分：").append(u.targetScore).append(" 分，距初试还有 ")
                    .append(Math.max(0, left)).append(" 天（").append(u.examDate).append("）\n");
        }

        int todayFocus = sessionDao.sumMinutes(today, Session.TYPE_FOCUS);
        int totalFocus = sessionDao.totalFocusMinutes();
        Checkin latestCheckin = checkinDao.latest();
        int streak = latestCheckin == null ? 0 : latestCheckin.streakDays;
        sb.append("今日专注：").append(todayFocus).append(" 分钟；累计专注：")
                .append(totalFocus).append(" 分钟；连续签到：").append(streak).append(" 天\n");

        LinkedHashMap<String, Integer> subjMap = sessionDao.focusMinutesBySubject(14);
        sb.append("近 14 天各科专注时长（分钟）：");
        if (subjMap.isEmpty()) {
            sb.append("暂无记录\n");
        } else {
            for (Map.Entry<String, Integer> e : subjMap.entrySet()) {
                sb.append(e.getKey()).append("=").append(e.getValue()).append(" ");
            }
            sb.append("\n");
        }

        List<Task> tasks = taskDao.listByDate(today);
        int undone = 0;
        StringBuilder undoneNames = new StringBuilder();
        for (Task t : tasks) {
            if (!t.done) {
                undone++;
                if (undone <= 4) {
                    if (undoneNames.length() > 0) undoneNames.append("、");
                    undoneNames.append(t.content);
                }
            }
        }
        sb.append("今日任务：共 ").append(tasks.size()).append(" 项，未完成 ").append(undone).append(" 项");
        if (undoneNames.length() > 0) {
            sb.append("（").append(undoneNames).append("）");
        }
        sb.append("\n");

        List<MockExam> mocks = mockDao.listAllDesc();
        if (!mocks.isEmpty()) {
            MockExam last = mocks.get(0);
            sb.append("最近一次模考：").append(last.examName).append("（").append(last.date)
                    .append("）总分 ").append(last.total)
                    .append("（政").append(last.politics)
                    .append("/英").append(last.english)
                    .append("/数").append(last.math)
                    .append("/专").append(last.major).append("）\n");
        }

        int dueReviews = reviewDao.countDue(today);
        sb.append("艾宾浩斯待复习卡片：").append(dueReviews).append(" 张\n");

        List<StudyBook> books = bookDao.listAll();
        if (!books.isEmpty()) {
            sb.append("在刷书单进度：");
            int lim = Math.min(books.size(), 4);
            for (int i = 0; i < lim; i++) {
                StudyBook b = books.get(i);
                sb.append(b.subject).append("《").append(b.name).append("》")
                        .append(b.currentVal).append("/").append(b.totalVal).append(b.unit).append("；");
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private String callOpenAiCompatible(String studyContext, List<ChatMessage> history, String userPrompt) throws Exception {
        String endpoint = getBaseUrl() + "/chat/completions";
        URL url = new URL(endpoint);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(45000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("Authorization", "Bearer " + getApiKey());

        JSONObject body = new JSONObject();
        body.put("model", getModel());
        body.put("temperature", 0.65);

        JSONArray messages = new JSONArray();
        JSONObject sys = new JSONObject();
        sys.put("role", "system");
        sys.put("content", "你是「研岸」App 的专属考研智能体「小岸」（一只务实、温暖、懂考研的陪考小海獭）。\n"
                + "要求：\n"
                + "1. 回答务必务实、具体、可执行，切忌假大空鸡汤；\n"
                + "2. 结合下面提供的用户真实备考数据进行个性化分析；\n"
                + "3. 当用户要求制定学习计划时，请用简洁的「1. ...」「2. ...」清单列出具体任务，方便 App 一键导入今日任务；\n"
                + "4. 回答尽量控制在 400 字以内，条理清晰。\n\n"
                + "【用户当前真实备考数据】\n" + studyContext);
        messages.put(sys);

        if (history != null) {
            int start = Math.max(0, history.size() - 8);
            for (int i = start; i < history.size(); i++) {
                ChatMessage m = history.get(i);
                JSONObject item = new JSONObject();
                item.put("role", ChatMessage.ROLE_USER.equals(m.role) ? "user" : "assistant");
                item.put("content", m.content);
                messages.put(item);
            }
        }

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", userPrompt);
        messages.put(userMsg);

        body.put("messages", messages);

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            os.flush();
        }

        int code = conn.getResponseCode();
        InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder resp = new StringBuilder();
        if (stream != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    resp.append(line);
                }
            }
        }
        conn.disconnect();

        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code + " " + resp.toString());
        }

        JSONObject root = new JSONObject(resp.toString());
        JSONArray choices = root.optJSONArray("choices");
        if (choices != null && choices.length() > 0) {
            JSONObject msg = choices.getJSONObject(0).optJSONObject("message");
            if (msg != null) {
                return msg.optString("content", "");
            }
        }
        return null;
    }

    /** 未配置 API Key 或离线时的本地真实数据智能分析引擎 */
    private String buildLocalSmartReply(String prompt) {
        String p = prompt == null ? "" : prompt.trim();
        String today = DateUtil.today();
        User u = new UserDao(appContext).get();
        SessionDao sessionDao = new SessionDao(appContext);
        MockExamDao mockDao = new MockExamDao(appContext);
        ReviewCardDao reviewDao = new ReviewCardDao(appContext);
        StudyBookDao bookDao = new StudyBookDao(appContext);
        LinkedHashMap<String, Integer> map = sessionDao.focusMinutesBySubject(14);

        // 1. 诊断偏科与进度
        if (p.contains("诊断") || p.contains("偏科") || p.contains("进度") || p.contains("分析")) {
            StringBuilder sb = new StringBuilder();
            sb.append("我刚翻了你最近 14 天的真实学习记录，诊断如下：\n\n");
            String[] subjects = {"数学", "专业课", "英语", "政治"};
            String weakest = "专业课";
            int minVal = Integer.MAX_VALUE;
            int sum = 0;
            for (String s : subjects) {
                int m = map.containsKey(s) ? map.get(s) : 0;
                sum += m;
                if (m < minVal) {
                    minVal = m;
                    weakest = s;
                }
                sb.append("· ").append(s).append("：").append(m).append(" 分钟\n");
            }
            if (sum == 0) {
                sb.append("\n近期还没有专注计时记录，建议先在「专注」页完成 1 个 45 分钟番茄钟建立基线。");
            } else {
                sb.append("\n最需要补强的是「").append(weakest).append("」（近 14 天仅 ").append(minVal).append(" 分钟）。");
            }
            List<MockExam> mocks = mockDao.listAllDesc();
            if (!mocks.isEmpty() && u != null && u.targetScore > 0) {
                MockExam last = mocks.get(0);
                int gap = u.targetScore - last.total;
                sb.append("\n最近一次模考 ").append(last.total).append(" 分，")
                        .append(gap > 0 ? "距目标 " + u.targetScore + " 分还差 " + gap + " 分，建议把提分重点放在数学和专业课大题。"
                                : "已超过目标线 " + (-gap) + " 分，稳住正确率即可！");
            }
            int due = reviewDao.countDue(today);
            if (due > 0) {
                sb.append("\n另外你还有 ").append(due).append(" 张艾宾浩斯卡片今天到期，记得去「签到」页清掉。");
            }
            return sb.toString();
        }

        // 2. 排明日计划（返回可直接一键导入今日任务的清单格式）
        if (p.contains("计划") || p.contains("安排") || p.contains("明日") || p.contains("明天")) {
            int due = reviewDao.countDue(today);
            List<StudyBook> books = bookDao.listAll();
            String bookHint = books.isEmpty() ? "核心真题/习题册 1 组" : "《" + books.get(0).name + "》推进 1 节";
            return "结合你当前的备考节奏，明天建议按「上午数学/专业课、下午英语、晚上复盘」排布：\n\n"
                    + "1. 上午 90 分钟专注：攻克数学或专业课高分大题（" + bookHint + "）\n"
                    + "2. 下午 45 分钟专注：精读 2 篇考研英语真题阅读并整理生词\n"
                    + "3. 下午 25 分钟专注：刷政治选择题 30 道并标注错题考点\n"
                    + "4. 晚间 20 分钟：清完今日艾宾浩斯复习卡" + (due > 0 ? "（当前待复习 " + due + " 张）" : "") + "并写一条复盘\n\n"
                    + "点击下方「导入今日任务」可直接把这 4 条加入首页任务清单。";
        }

        // 3. 英语作文 / 长难句
        if (p.contains("作文") || p.contains("英语") || p.contains("翻译") || p.contains("长难句")) {
            return "考研英语提分最务实的自检清单（配好右上角大模型 Key 后可直接贴全文逐句精批）：\n\n"
                    + "1. 先查时态与主谓一致，消灭低级语法扣分；\n"
                    + "2. 把高频平庸词替换（如 think -> argue/maintain，important -> crucial/indispensable）；\n"
                    + "3. 每段至少放 1 个非谓语或定语从句，避免全篇简单句；\n"
                    + "4. 长难句先找主干（主谓宾），再剥离介词短语和从句。\n\n"
                    + "把你的句子或段落贴上来，配置 DeepSeek / 通义千问 Key 后我可以按考研阅卷标准逐句改写并打分。";
        }

        // 4. 错题 / 考点拆解
        if (p.contains("错题") || p.contains("考点") || p.contains("口诀") || p.contains("不会")) {
            return "高效拆解错题的四步法（建议同时记进「签到」页的艾宾浩斯复习本）：\n\n"
                    + "1. 定位考点：写清楚这道题考的是哪一章的哪个定理/概念；\n"
                    + "2. 标出卡壳点：是审题漏条件、公式记混，还是计算失误；\n"
                    + "3. 提炼触发词：下次看到什么题干关键词，就立刻联想到这个解法；\n"
                    + "4. 48 小时重做：不看答案独立重算一遍，能做对才算真掌握。\n\n"
                    + "在右上角配置大模型 API Key 后，你可以直接把具体题目或专业课概念发给我，我来逐行给你讲透。";
        }

        // 5. 心态疏导
        if (p.contains("焦虑") || p.contains("心态") || p.contains("累") || p.contains("学不进去")) {
            int totalMin = sessionDao.totalFocusMinutes();
            int left = u == null ? 0 : Math.max(0, DateUtil.daysBetween(today, u.examDate));
            return "深呼吸，先停下来 5 分钟。\n\n"
                    + "你已经累计专注了 " + totalMin + " 分钟，距考试还有 " + left + " 天，每一步都算数。"
                    + "学不进去的时候，别逼自己直接啃最难的大题，按下面三步重启状态：\n"
                    + "1. 喝一杯温水，离开书桌走动 3 分钟；\n"
                    + "2. 只定一个 25 分钟的小专注，从最容易上手的背单词或整理错题开始；\n"
                    + "3. 今天允许只完成 60%，不断档就是胜利。";
        }

        // 默认回复
        return "我收到你的问题啦：「" + p + "」。\n\n"
                + "目前处于【本地数据诊断模式】，我已经可以结合你的本机记录帮你做「诊断偏科」「排明日计划」「焦虑疏导」。\n"
                + "如果你希望我直接为你**讲解数学/政治/专业课具体题目、逐句批改英语作文**，点右上角「配置 AI」填入 DeepSeek / 通义千问 / 智谱等兼容 OpenAI 的 API Key，立刻就能开启完整在线大模型问答！";
    }

    /** 从小岸回复中提取以 1. / 2. / - / • 开头的具体任务项，用于一键导入今日任务 */
    public static List<String> extractActionTasks(String reply) {
        List<String> tasks = new ArrayList<>();
        if (reply == null) return tasks;
        String[] lines = reply.split("\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.matches("^([1-9][.、)）]|[-•*])\\s*.+")) {
                String cleaned = line.replaceFirst("^([1-9][.、)）]|[-•*])\\s*", "").trim();
                cleaned = cleaned.replace("**", "");
                if (cleaned.length() >= 4) {
                    if (cleaned.length() > 48) {
                        cleaned = cleaned.substring(0, 48) + "…";
                    }
                    tasks.add(cleaned);
                }
            }
            if (tasks.size() >= 5) break;
        }
        return tasks;
    }

    private static String orDash(String s) {
        return (s == null || s.trim().isEmpty()) ? "待填写" : s.trim();
    }
}

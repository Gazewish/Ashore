package com.example.ashore.logic;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.example.ashore.db.CheckinDao;
import com.example.ashore.db.MemoDao;
import com.example.ashore.db.ReviewCardDao;
import com.example.ashore.db.SessionDao;
import com.example.ashore.db.TaskDao;
import com.example.ashore.db.UserDao;
import com.example.ashore.model.Memo;
import com.example.ashore.model.Session;
import com.example.ashore.model.Task;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 研岸 × 桌面智能机器小狗联动核心管理器：
 * 1. 汇总考研倒计时、未完成今日任务、最新备忘便签与到期艾宾浩斯复习卡，生成语音与通知播报稿；
 * 2. 通过局域网 HTTP (端口 8088) 与 ESP32-S3 ai-dog-s3 固件通信（与独立小狗 App 共享固件，互不冲突）；
 * 3. 内置虚拟模拟模式，硬件未焊好时同样支持全链路交互与提示。
 */
public class DogCompanionManager {

    private static final String PREF = "ashore_dog_link";
    public static final int MODE_SIM = 0;
    public static final int MODE_LAN = 1;
    public static final int MODE_CLOUD = 2;

    private static final String KEY_CONN_MODE = "conn_mode";
    private static final String KEY_SIM_MODE = "sim_mode";
    private static final String KEY_DOG_IP = "dog_ip";
    private static final String KEY_DOG_PORT = "dog_port";
    private static final String KEY_CLOUD_URL = "cloud_url";
    private static final String KEY_AUTO_LINK = "auto_link";
    private static final String KEY_TTS_ENABLED = "tts_enabled";
    private static final String KEY_REMINDER_ENABLED = "reminder_enabled";
    private static final String KEY_REMINDER_HOUR = "reminder_hour";
    private static final String KEY_REMINDER_MINUTE = "reminder_minute";
    private static final String KEY_LAST_ACTION = "last_action";

    public static class StudyBriefing {
        public String examLabel;
        public int daysLeft;
        public String targetSchool;
        public List<String> pendingTasks = new ArrayList<>();
        public int totalTodayTasks;
        public List<String> recentMemos = new ArrayList<>();
        public int dueReviewCards;
        public boolean checkedInToday;
        public int todayFocusMinutes;
        public String compactBadge;
        public String spokenScript;
        public String notificationBody;
    }

    public interface Callback {
        void onResult(boolean ok, String message);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private final Context appContext;
    private final SharedPreferences sp;
    private final Handler mainHandler;

    public DogCompanionManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.sp = appContext.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    // ==================== 配置读写 ====================

    public int getConnMode() {
        if (sp.contains(KEY_CONN_MODE)) {
            return sp.getInt(KEY_CONN_MODE, MODE_SIM);
        }
        return sp.getBoolean(KEY_SIM_MODE, true) ? MODE_SIM : MODE_LAN;
    }

    public void setConnMode(int mode) {
        sp.edit()
                .putInt(KEY_CONN_MODE, mode)
                .putBoolean(KEY_SIM_MODE, mode == MODE_SIM)
                .apply();
    }

    public boolean isSimMode() { return getConnMode() == MODE_SIM; }
    public boolean isCloudMode() { return getConnMode() == MODE_CLOUD; }
    public boolean isLanMode() { return getConnMode() == MODE_LAN; }

    public void setSimMode(boolean sim) {
        setConnMode(sim ? MODE_SIM : MODE_LAN);
    }

    public String getDogIp() { return sp.getString(KEY_DOG_IP, "192.168.43.100"); }
    public void setDogIp(String ip) { sp.edit().putString(KEY_DOG_IP, ip == null ? "" : ip.trim()).apply(); }

    public int getDogPort() { return sp.getInt(KEY_DOG_PORT, 8088); }
    public void setDogPort(int port) { sp.edit().putInt(KEY_DOG_PORT, port <= 0 ? 8088 : port).apply(); }

    public String getCloudUrl() { return sp.getString(KEY_CLOUD_URL, "http://121.199.31.164:18095"); }
    public void setCloudUrl(String url) {
        String clean = url == null ? "" : url.trim();
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        sp.edit().putString(KEY_CLOUD_URL, clean.isEmpty() ? "http://121.199.31.164:18095" : clean).apply();
    }

    public String getBaseUrl() {
        if (isCloudMode()) return getCloudUrl();
        return "http://" + getDogIp() + ":" + getDogPort();
    }

    public boolean isAutoLinkEnabled() { return sp.getBoolean(KEY_AUTO_LINK, true); }
    public void setAutoLinkEnabled(boolean enabled) { sp.edit().putBoolean(KEY_AUTO_LINK, enabled).apply(); }

    public boolean isTtsEnabled() { return sp.getBoolean(KEY_TTS_ENABLED, true); }
    public void setTtsEnabled(boolean enabled) { sp.edit().putBoolean(KEY_TTS_ENABLED, enabled).apply(); }

    public boolean isReminderEnabled() { return sp.getBoolean(KEY_REMINDER_ENABLED, false); }
    public void setReminderEnabled(boolean enabled) { sp.edit().putBoolean(KEY_REMINDER_ENABLED, enabled).apply(); }

    public int getReminderHour() { return sp.getInt(KEY_REMINDER_HOUR, 20); }
    public int getReminderMinute() { return sp.getInt(KEY_REMINDER_MINUTE, 30); }
    public void setReminderTime(int hour, int minute) {
        sp.edit().putInt(KEY_REMINDER_HOUR, hour).putInt(KEY_REMINDER_MINUTE, minute).apply();
    }

    public String getLastActionLabel() { return sp.getString(KEY_LAST_ACTION, "站立陪学"); }

    public String getConnectionBadge() {
        int m = getConnMode();
        if (m == MODE_CLOUD) return "云端中继 18095";
        if (m == MODE_LAN) return "热点/局域网 " + getDogIp();
        return "模拟桌宠在线";
    }

    // ==================== 考研伴学简报生成（倒计时 + 未完成便签/任务 + 复习卡） ====================

    public StudyBriefing buildStudyBriefing() {
        String today = DateUtil.today();
        User user = new UserDao(appContext).get();
        String examDate = (user == null || user.examDate == null || user.examDate.trim().isEmpty())
                ? DateUtil.DEFAULT_EXAM_DATE : user.examDate.trim();
        String school = (user == null || user.targetSchool == null) ? "" : user.targetSchool.trim();
        int daysLeft = Math.max(0, DateUtil.daysBetween(today, examDate));
        String examLabel = DateUtil.examLabelForDate(examDate);

        List<Task> tasks = new TaskDao(appContext).listByDate(today);
        List<String> pendingTasks = new ArrayList<>();
        for (Task t : tasks) {
            if (!t.done && t.content != null && !t.content.trim().isEmpty()) {
                pendingTasks.add(t.content.trim());
            }
        }

        List<Memo> memos = new MemoDao(appContext).listRecent(3);
        List<String> recentMemos = new ArrayList<>();
        for (Memo m : memos) {
            if (m.content != null && !m.content.trim().isEmpty()) {
                recentMemos.add(m.content.trim());
            }
        }

        int dueReviews = new ReviewCardDao(appContext).countDue(today);
        boolean checkedIn = new CheckinDao(appContext).findByDate(today) != null;
        int focusMin = new SessionDao(appContext).sumMinutes(today, Session.TYPE_FOCUS);

        return composeBriefing(examLabel, daysLeft, school, pendingTasks, tasks.size(),
                recentMemos, dueReviews, checkedIn, focusMin);
    }

    /** 纯函数拼装简报，便于单元测试验证 */
    public static StudyBriefing composeBriefing(
            String examLabel, int daysLeft, String targetSchool,
            List<String> pendingTasks, int totalTasks,
            List<String> recentMemos, int dueReviews,
            boolean checkedIn, int focusMinutes) {
        StudyBriefing b = new StudyBriefing();
        b.examLabel = examLabel;
        b.daysLeft = daysLeft;
        b.targetSchool = targetSchool;
        b.pendingTasks = pendingTasks != null ? new ArrayList<>(pendingTasks) : new ArrayList<>();
        b.totalTodayTasks = totalTasks;
        b.recentMemos = recentMemos != null ? new ArrayList<>(recentMemos) : new ArrayList<>();
        b.dueReviewCards = dueReviews;
        b.checkedInToday = checkedIn;
        b.todayFocusMinutes = focusMinutes;

        // 紧凑摘要条（用于首页）
        b.compactBadge = examLabel + " " + daysLeft + " 天 · 未完成任务 " + b.pendingTasks.size()
                + " 项 · 便签 " + b.recentMemos.size() + " 条"
                + (dueReviews > 0 ? " · 待复习 " + dueReviews + " 张" : "");

        // 语音播报完整口语脚本
        StringBuilder spoken = new StringBuilder();
        spoken.append("汪！小岸来报时啦！").append(examLabel).append("还有 ").append(daysLeft).append(" 天");
        if (targetSchool != null && !targetSchool.isEmpty()) {
            spoken.append("，目标").append(targetSchool);
        }
        spoken.append("。");

        if (!checkedIn) {
            spoken.append("今天还没在研岸签到盖章哦。");
        }

        if (b.pendingTasks.isEmpty()) {
            spoken.append(totalTasks == 0
                    ? "今日任务清单还是空的，快安排第一件学习任务吧。"
                    : "太棒了！今天的 " + totalTasks + " 项学习任务已经全部清空！");
        } else {
            spoken.append("今天还有 ").append(b.pendingTasks.size()).append(" 项未完成待办：");
            int show = Math.min(3, b.pendingTasks.size());
            for (int i = 0; i < show; i++) {
                spoken.append("第").append(i + 1).append("，").append(b.pendingTasks.get(i)).append("；");
            }
            if (b.pendingTasks.size() > show) {
                spoken.append("等共 ").append(b.pendingTasks.size()).append(" 项。");
            }
        }

        if (dueReviews > 0) {
            spoken.append("艾宾浩斯复习本还有 ").append(dueReviews).append(" 张卡片今天到期。");
        }

        if (!b.recentMemos.isEmpty()) {
            String topMemo = b.recentMemos.get(0);
            if (topMemo.length() > 36) topMemo = topMemo.substring(0, 36) + "…";
            spoken.append("你最近的备忘便签提醒：").append(topMemo).append("。");
        }

        spoken.append("小岸在桌上陪着你，我们一项一项拿下，稳稳上岸！");
        b.spokenScript = spoken.toString();

        // 通知栏提醒正文
        StringBuilder notif = new StringBuilder();
        if (b.pendingTasks.isEmpty()) {
            notif.append("今日待办已清零");
        } else {
            notif.append("未完成待办(").append(b.pendingTasks.size()).append(")：").append(b.pendingTasks.get(0));
            if (b.pendingTasks.size() > 1) notif.append(" 等");
        }
        if (dueReviews > 0) {
            notif.append(" | 到期复习 ").append(dueReviews).append(" 张");
        }
        if (!b.recentMemos.isEmpty()) {
            String m = b.recentMemos.get(0);
            if (m.length() > 24) m = m.substring(0, 24) + "…";
            notif.append("\n便签：").append(m);
        }
        b.notificationBody = notif.toString();

        return b;
    }

    // ==================== 研岸业务事件 → 桌宠联动 ====================

    public static class DirectCommand {
        public final String actionKey;
        public final String ledMode;
        public final boolean isBriefing;
        public final boolean isBatteryToggle;
        public final String replySpeech;
        public final String uiFeedback;

        public DirectCommand(String actionKey, String ledMode, boolean isBriefing,
                             boolean isBatteryToggle, String replySpeech, String uiFeedback) {
            this.actionKey = actionKey;
            this.ledMode = ledMode;
            this.isBriefing = isBriefing;
            this.isBatteryToggle = isBatteryToggle;
            this.replySpeech = replySpeech;
            this.uiFeedback = uiFeedback;
        }
    }

    /** 解析自然语言直发指令（首页指令条与小岸 AI 对话页共用） */
    public static DirectCommand parseDirectCommand(String input) {
        if (input == null) return null;
        String t = input.trim();
        if (t.isEmpty()) return null;

        // 1. 考研倒计时 / 未完成便签 / 待办播报指令
        if (t.contains("倒计时") || t.contains("未完成") || t.contains("便签") || t.contains("报时")
                || (t.contains("待办") && (t.contains("报") || t.contains("读") || t.contains("查") || t.contains("提醒")))) {
            return new DirectCommand("greet", "breathe_on", true, false, "", "播报考研倒计时与未完成便签");
        }
        // 2. 灯光与电量
        if (t.contains("呼吸灯")) {
            boolean off = t.contains("关");
            return new DirectCommand("", off ? "breathe_off" : "breathe_on", false, false,
                    off ? "好哒，呼吸灯已经关掉啦。" : "4 角呼吸灯亮起来啦，陪你安心学习！",
                    off ? "关闭呼吸灯 (0x47)" : "开启呼吸灯 (0x46)");
        }
        if (t.contains("开灯") || t.contains("亮灯")) {
            return new DirectCommand("", "on", false, false, "咔哒，4 角氛围灯全打开啦！", "开启常亮灯 (0x44)");
        }
        if (t.contains("关灯")) {
            return new DirectCommand("", "off", false, false, "灯关好啦，眼睛注意休息哦。", "关闭灯光 (0x45)");
        }
        if (t.contains("电量") || t.contains("多少电")) {
            return new DirectCommand("", "", false, true, "已经在我的 OLED 眼睛屏上切换电量显示啦！", "切换 OLED 电量 (0x50)");
        }
        // 3. 动作指令
        if (t.contains("摇尾巴") || t.contains("摇尾")) {
            return new DirectCommand("wag_tail", "", false, false, "汪！尾巴已经摇成小风扇啦！", "开心摇尾巴 (0x40)");
        }
        if (t.contains("打招呼") || t.contains("握手") || t.equals("你好") || t.equals("哈喽")) {
            return new DirectCommand("greet", "", false, false, "汪汪！伸出小爪爪和你握个手，今天也要稳稳上岸！", "打招呼握手 (0x43)");
        }
        if (t.contains("坐下") || t.contains("蹲下")) {
            return new DirectCommand("sit", "", false, false, "好嘞，小岸乖乖坐好陪你看书！", "乖巧坐下 (0x30)");
        }
        if (t.contains("趴下") || t.contains("陪学")) {
            return new DirectCommand("lie_down", "breathe_on", false, false, "收到，我趴在书桌边安安静静陪你学习。", "趴下陪学 (0x32)");
        }
        if (t.contains("站立") || t.contains("站起来") || t.equals("停")) {
            return new DirectCommand("stand", "", false, false, "立正站好，随时听候差遣！", "立正站立 (0x31)");
        }
        if (t.contains("前进") || t.contains("往前走")) {
            return new DirectCommand("forward", "", false, false, "迈开四条小短腿向前走咯，别让我掉下书桌呀！", "前进走路 (0x33)");
        }
        if (t.contains("后退") || t.contains("往后退")) {
            return new DirectCommand("backward", "", false, false, "倒车请注意，小岸正在往后退！", "后退走路 (0x34)");
        }
        if (t.contains("左转") || t.contains("往左")) {
            return new DirectCommand("turn_left", "", false, false, "向左转弯完成！", "向左转弯 (0x35)");
        }
        if (t.contains("右转") || t.contains("往右")) {
            return new DirectCommand("turn_right", "", false, false, "向右转弯完成！", "向右转弯 (0x36)");
        }
        if (t.contains("向后跳")) {
            return new DirectCommand("jump_backward", "", false, false, "咻，向后轻巧一跳！", "向后跳跃 (0x42)");
        }
        if (t.contains("向前跳") || t.contains("跳一下") || t.equals("跳")) {
            return new DirectCommand("jump_forward", "", false, false, "嘿呀，起跳庆祝！离上岸又近了一步！", "向前跳跃 (0x41)");
        }
        if (t.contains("伸懒腰") || t.contains("拉伸")) {
            return new DirectCommand("stretch", "", false, false, "跟我一起伸个大大的懒腰，活动肩颈再继续冲！", "伸懒腰 (0x48)");
        }
        if (t.contains("撒娇") || t.contains("摇摆") || t.contains("哄哄")) {
            return new DirectCommand("wiggle", "breathe_on", false, false, "呜呜贴贴！小岸摇摇屁股给你充个电，烦恼都走开！", "摇摆撒娇 (0x37)");
        }
        if (t.contains("睡觉") || t.contains("晚安")) {
            return new DirectCommand("sleep", "off", false, false, "晚安，早点睡巩固记忆，明天继续一起上岸！", "休眠睡觉 (0x29)");
        }
        return null;
    }

    /** 根据 AI 提问与分析回答的内容，自动匹配小狗情绪动作 */
    public static String matchActionForAiReply(String prompt, String reply) {
        String combined = (prompt == null ? "" : prompt) + " " + (reply == null ? "" : reply);
        if (combined.contains("焦虑") || combined.contains("累") || combined.contains("难") || combined.contains("压力")) {
            return "wiggle";
        }
        if (combined.contains("休息") || combined.contains("拉伸") || combined.contains("久坐")) {
            return "stretch";
        }
        if (combined.contains("计划") || combined.contains("安排") || combined.contains("诊断") || combined.contains("分析")) {
            return "greet";
        }
        if (combined.contains("太棒") || combined.contains("恭喜") || combined.contains("突破") || combined.contains("上岸")) {
            return "jump_forward";
        }
        return "wag_tail";
    }

    /** 心情按钮即时反馈：1 开心摇尾巴 / 2 一般坐下陪伴 / 3 有点难摇摆撒娇+呼吸灯安慰 */
    public String onMoodSelected(int moodLevel, Callback cb) {
        if (moodLevel == 1) {
            sendEvent("mood_happy", "wag_tail", "breathe_on", "主人心情开心，小狗摇尾巴庆祝", cb);
            return "太棒啦！小岸开心得尾巴摇成小风扇，趁手感好拿下今天重点！";
        } else if (moodLevel == 3) {
            sendEvent("mood_hard", "wiggle", "breathe_on", "主人今天有点难，小狗摇摆安慰并开呼吸灯", cb);
            return "摸摸头别硬扛，小岸摇摇屁股给你充个电，哪怕只完成一小步也很厉害。";
        } else {
            sendEvent("mood_ok", "sit", "", "主人心情一般，小狗乖乖坐下陪学", cb);
            return "平平淡淡也是扎实的一天，小岸乖乖坐在桌边陪你稳步推进。";
        }
    }

    /** 喝水 / 起身 / 咖啡按钮即时反馈 */
    public String onMetricAction(String type, int newTotal, Callback cb) {
        if ("water".equals(type)) {
            sendEvent("metric_water", "wag_tail", "", "主人喝水啦，摇尾巴点赞", cb);
            return "多喝水大脑更清醒！小岸摇尾巴给你点赞！";
        } else if ("stand".equals(type)) {
            sendEvent("metric_stand", "stretch", "", "主人起身活动，小狗一起伸懒腰", cb);
            return "太好了，小岸陪你一起伸个大大的懒腰，活动一下肩颈！";
        } else if ("coffee".equals(type)) {
            if (newTotal >= 4) {
                sendEvent("metric_coffee_high", "wiggle", "on", "咖啡喝多啦，摇摆提醒喝水", cb);
                return "今天已经 " + newTotal + " 杯咖啡啦！小岸晃晃身子提醒你先喝口温水缓一缓。";
            }
            sendEvent("metric_coffee", "stand", "", "续航补给，立正打气", cb);
            return "咖啡补给到位，小岸立正给你打气，冲！";
        }
        return "";
    }

    /** 上下班打卡机联动反馈 */
    public String onWorkToggle(boolean started, int minutes, Callback cb) {
        if (started) {
            sendEvent("work_start", "lie_down", "breathe_on", "开始学习上班，小狗趴下开呼吸灯陪学", cb);
            return "已进入学习状态！小岸乖乖趴在书桌边，点亮呼吸灯陪你。";
        } else {
            sendEvent("work_end", "stretch", "off", "结束学习，伸懒腰放松", cb);
            return "本次专注学习 " + Math.max(1, minutes) + " 分钟，辛苦啦！跟小岸一起伸个懒腰放松下吧。";
        }
    }

    public void toggleBatteryDisplay(Callback cb) {
        EXECUTOR.execute(() -> {
            boolean sim = isSimMode();
            boolean ok;
            String msg;
            if (sim) {
                ok = true;
                msg = "模拟桌宠已切换 OLED 电量显示 (0x50)";
            } else {
                HttpResp r = postJson(getBaseUrl() + "/api/battery/toggle", "{}");
                ok = r.ok;
                msg = r.ok ? "真机已切换 OLED 电量显示 (0x50)" : "真机未连接（" + r.message + "）";
            }
            if (ok) sp.edit().putString(KEY_LAST_ACTION, "切换 OLED 电量 (0x50)").apply();
            if (cb != null) {
                boolean finalOk = ok;
                String finalMsg = msg;
                mainHandler.post(() -> cb.onResult(finalOk, finalMsg));
            }
        });
    }

    public void onPatDog(Callback cb) {
        sendEvent("pat", "wag_tail", "breathe_on", "主人摸摸小岸啦", cb);
    }

    public void onCheckinSuccess(int streakDays, Callback cb) {
        if (!isAutoLinkEnabled()) return;
        sendEvent("checkin", "jump_forward", "breathe_on", "连续签到第 " + streakDays + " 天，向前跳庆祝！", cb);
    }

    public void onFocusStart(String subject, int minutes, Callback cb) {
        if (!isAutoLinkEnabled()) return;
        sendEvent("focus_start", "lie_down", "breathe_on", "开始专注 " + subject + " " + minutes + " 分钟，小狗趴下安静陪学", cb);
    }

    public void onFocusFinish(boolean completed, int usedMinutes, Callback cb) {
        if (!isAutoLinkEnabled()) return;
        if (completed) {
            sendEvent("focus_done", "greet", "breathe_on", "专注完成 " + usedMinutes + " 分钟，握手庆祝！", cb);
        } else {
            sendEvent("focus_pause", "stretch", "on", "暂歇一下，伸个懒腰活动活动", cb);
        }
    }

    public void onTaskCompleted(String taskTitle, Callback cb) {
        if (!isAutoLinkEnabled()) return;
        sendEvent("task_done", "wag_tail", "", "完成任务：" + taskTitle, cb);
    }

    public void onMascotStateSync(int state, Callback cb) {
        if (!isAutoLinkEnabled()) return;
        switch (state) {
            case MascotStateMachine.STATE_PROUD:
                sendEvent("state_proud", "greet", "breathe_on", "连签骄傲状态", cb);
                break;
            case MascotStateMachine.STATE_TIRED:
                sendEvent("state_tired", "stretch", "breathe_on", "学习辛苦了，伸个懒腰休息一下", cb);
                break;
            case MascotStateMachine.STATE_HYPE:
                sendEvent("state_hype", "wiggle", "on", "咖啡喝多啦，喝口水缓一缓", cb);
                break;
            case MascotStateMachine.STATE_IDLE:
                sendEvent("state_idle", "jump_forward", "breathe_on", "好久没动静啦，跳一下喊你看书", cb);
                break;
            default:
                break;
        }
    }

    public void onStudyBriefingTrigger(StudyBriefing briefing, Callback cb) {
        String action = briefing.pendingTasks.isEmpty() ? "greet" : "wiggle";
        sendEvent("briefing", action, "breathe_on", briefing.spokenScript, cb);
    }

    public void onReminderTriggered(StudyBriefing briefing, Callback cb) {
        sendEvent("reminder", "wiggle", "breathe_on", briefing.spokenScript, cb);
    }

    public void sendManualAction(String actionKey, String label, Callback cb) {
        sendEvent("manual", actionKey, "", label, cb);
    }

    public void sendManualLed(String ledMode, String label, Callback cb) {
        sendEvent("manual_led", "", ledMode, label, cb);
    }

    public void sendEvent(String eventName, String actionKey, String ledMode, String noticeText, Callback cb) {
        EXECUTOR.execute(() -> {
            boolean sim = isSimMode();
            boolean ok;
            String msg;
            String actionDisplay = labelOfAction(actionKey, ledMode);
            if (sim) {
                ok = true;
                msg = "模拟桌宠已响应：" + actionDisplay;
            } else {
                JSONObject req = new JSONObject();
                try {
                    req.put("event", eventName);
                    if (actionKey != null && !actionKey.isEmpty()) req.put("action", actionKey);
                    if (ledMode != null && !ledMode.isEmpty()) req.put("led", ledMode);
                    if (noticeText != null && !noticeText.isEmpty()) req.put("text", noticeText);
                } catch (Exception ignored) {}
                HttpResp r = postJson(getBaseUrl() + "/api/ashore/event", req.toString());
                ok = r.ok;
                msg = r.ok ? "真机桌宠已联动：" + actionDisplay : "真机未连接（" + r.message + "）";
            }
            if (ok) {
                sp.edit().putString(KEY_LAST_ACTION, actionDisplay).apply();
            }
            if (cb != null) {
                boolean finalOk = ok;
                String finalMsg = msg;
                mainHandler.post(() -> cb.onResult(finalOk, finalMsg));
            }
        });
    }

    public void pingDevice(Callback cb) {
        EXECUTOR.execute(() -> {
            if (isSimMode()) {
                if (cb != null) mainHandler.post(() -> cb.onResult(true, "当前为模拟桌宠模式，所有研岸联动动作已就绪"));
                return;
            }
            HttpResp r = getJson(getBaseUrl() + "/api/status");
            String msg = r.ok
                    ? "已连接真机 ai-dog-s3（" + getDogIp() + ":" + getDogPort() + "）"
                    : "连接失败：" + r.message;
            if (cb != null) mainHandler.post(() -> cb.onResult(r.ok, msg));
        });
    }

    private static String labelOfAction(String action, String led) {
        if ("greet".equals(action)) return "打招呼握手 (0x43)";
        if ("wag_tail".equals(action)) return "摇尾巴 (0x40)";
        if ("wiggle".equals(action)) return "摇摆提醒 (0x37)";
        if ("jump_forward".equals(action)) return "向前跳跃 (0x41)";
        if ("lie_down".equals(action)) return "趴下陪学 (0x32)";
        if ("stretch".equals(action)) return "伸懒腰 (0x48)";
        if ("sleep".equals(action)) return "休眠睡觉 (0x29)";
        if ("stand".equals(action)) return "立正站立 (0x31)";
        if ("sit".equals(action)) return "乖巧坐下 (0x30)";
        if ("breathe_on".equals(led)) return "开启呼吸灯 (0x46)";
        if ("off".equals(led)) return "关闭灯光 (0x45)";
        return "桌宠待命";
    }

    private static class HttpResp {
        boolean ok;
        String message;
    }

    private HttpResp getJson(String urlStr) {
        HttpResp r = new HttpResp();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(2200);
            conn.setReadTimeout(2500);
            int code = conn.getResponseCode();
            r.ok = code >= 200 && code < 300;
            r.message = r.ok ? "OK" : "HTTP " + code;
        } catch (Exception e) {
            r.ok = false;
            r.message = e.getMessage() == null ? "无法访问设备 IP" : e.getMessage();
        } finally {
            if (conn != null) conn.disconnect();
        }
        return r;
    }

    private HttpResp postJson(String urlStr, String body) {
        HttpResp r = new HttpResp();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(2200);
            conn.setReadTimeout(3000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
            int code = conn.getResponseCode();
            String resp = readStream(code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream());
            r.ok = code >= 200 && code < 300;
            r.message = r.ok ? "OK" : ("HTTP " + code + " " + resp);
        } catch (Exception e) {
            r.ok = false;
            r.message = e.getMessage() == null ? "设备离线或 IP 未配置" : e.getMessage();
        } finally {
            if (conn != null) conn.disconnect();
        }
        return r;
    }

    private static String readStream(InputStream is) {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        } catch (Exception ignored) {}
        return sb.toString();
    }
}

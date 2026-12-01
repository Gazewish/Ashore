package com.example.ashore.logic;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.ashore.util.DateUtil;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 吉祥物「小岸」陪伴与轻养成系统：
 * - 贝壳积分（shells）：通过每日签到、完成专注、写复盘、每日摸摸头获得
 * - 成长等级（Lv.1 ~ Lv.5）：按累计获得贝壳（exp）自动升级
 * - 专属装扮（Accessories）：可用贝壳兑换并随时佩戴，展示在首页小岸卡片与陪伴屋中
 * - 场景化互动文案：结合时间段、心情、连签与专注状态主动回应
 */
public class MascotCompanion {

    private static final String PREF = "ashore_mascot";
    private static final String KEY_SHELLS = "shells";
    private static final String KEY_EXP = "exp";
    private static final String KEY_OWNED = "owned_items";
    private static final String KEY_EQUIPPED = "equipped_item";
    private static final String KEY_LAST_PAT_DATE = "last_pat_date";
    private static final String KEY_SEEDED = "seeded_welcome";

    public static class Accessory {
        public final String id;
        public final String icon;
        public final String name;
        public final String desc;
        public final int cost;

        public Accessory(String id, String icon, String name, String desc, int cost) {
            this.id = id;
            this.icon = icon;
            this.name = name;
            this.desc = desc;
            this.cost = cost;
        }
    }

    public static final Accessory[] ACCESSORIES = {
            new Accessory("headphone", "🎧", "降噪耳机", "屏蔽杂音，一秒入定", 0),
            new Accessory("scarf", "🧣", "墨绿围巾", "研岸同款，温暖备考", 25),
            new Accessory("grad_cap", "🎓", "上岸学士帽", "提前预习毕业照", 50),
            new Accessory("coffee", "☕", "手冲咖啡杯", "适度续命，保持清醒", 75),
            new Accessory("lamp", "🏮", "暖光小台灯", "照亮自习室的每一页", 110),
            new Accessory("flag", "🚩", "上岸小红旗", "目标就在眼前，冲！", 160)
    };

    private static final int[] LEVEL_EXP = {0, 40, 110, 220, 400};
    private static final String[] LEVEL_NAMES = {
            "浅滩启程", "破浪学徒", "灯塔守望", "远航水手", "上岸在望"
    };

    private final SharedPreferences sp;

    public MascotCompanion(Context context) {
        this.sp = context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
        ensureInit();
    }

    private void ensureInit() {
        if (!sp.getBoolean(KEY_SEEDED, false)) {
            Set<String> owned = new HashSet<>();
            owned.add("headphone");
            sp.edit()
                    .putBoolean(KEY_SEEDED, true)
                    .putInt(KEY_SHELLS, 20) // 见面礼 20 贝壳
                    .putInt(KEY_EXP, 20)
                    .putStringSet(KEY_OWNED, owned)
                    .putString(KEY_EQUIPPED, "headphone")
                    .apply();
        }
    }

    public int getShells() {
        return sp.getInt(KEY_SHELLS, 0);
    }

    public int getExp() {
        return sp.getInt(KEY_EXP, 0);
    }

    public int getLevel() {
        int exp = getExp();
        int lv = 1;
        for (int i = LEVEL_EXP.length - 1; i >= 0; i--) {
            if (exp >= LEVEL_EXP[i]) {
                lv = i + 1;
                break;
            }
        }
        return lv;
    }

    public String getLevelTitle() {
        int lv = getLevel();
        return "Lv." + lv + " " + LEVEL_NAMES[Math.min(lv - 1, LEVEL_NAMES.length - 1)];
    }

    /** 当前等级到下一级的进度（0~100） */
    public int getLevelProgressPercent() {
        int lv = getLevel();
        if (lv >= LEVEL_EXP.length) {
            return 100;
        }
        int curBase = LEVEL_EXP[lv - 1];
        int nextBase = LEVEL_EXP[lv];
        int span = Math.max(1, nextBase - curBase);
        return Math.min(100, Math.max(0, (getExp() - curBase) * 100 / span));
    }

    public int getExpToNextLevel() {
        int lv = getLevel();
        if (lv >= LEVEL_EXP.length) {
            return 0;
        }
        return Math.max(0, LEVEL_EXP[lv] - getExp());
    }

    /** 增加贝壳与成长经验 */
    public void earnShells(int amount) {
        if (amount <= 0) return;
        sp.edit()
                .putInt(KEY_SHELLS, getShells() + amount)
                .putInt(KEY_EXP, getExp() + amount)
                .apply();
    }

    /** 每日首次抚摸小岸奖励 +3 贝壳，已领则返回 0 */
    public int patToday() {
        String today = DateUtil.today();
        if (today.equals(sp.getString(KEY_LAST_PAT_DATE, ""))) {
            return 0;
        }
        sp.edit().putString(KEY_LAST_PAT_DATE, today).apply();
        earnShells(3);
        return 3;
    }

    public boolean isOwned(String id) {
        Set<String> set = sp.getStringSet(KEY_OWNED, null);
        return set != null && set.contains(id);
    }

    public String getEquippedId() {
        return sp.getString(KEY_EQUIPPED, "headphone");
    }

    public Accessory getEquippedAccessory() {
        String id = getEquippedId();
        for (Accessory a : ACCESSORIES) {
            if (a.id.equals(id)) {
                return a;
            }
        }
        return ACCESSORIES[0];
    }

    /** 购买并穿戴，或直接穿戴已拥有装扮 */
    public boolean unlockOrEquip(Accessory item) {
        if (item == null) return false;
        if (isOwned(item.id)) {
            sp.edit().putString(KEY_EQUIPPED, item.id).apply();
            return true;
        }
        int shells = getShells();
        if (shells < item.cost) {
            return false;
        }
        Set<String> nextOwned = new HashSet<>(sp.getStringSet(KEY_OWNED, new HashSet<>(Arrays.asList("headphone"))));
        nextOwned.add(item.id);
        sp.edit()
                .putInt(KEY_SHELLS, shells - item.cost)
                .putStringSet(KEY_OWNED, nextOwned)
                .putString(KEY_EQUIPPED, item.id)
                .apply();
        return true;
    }

    /** 根据当前时间段、心情、打卡与专注情况，生成贴心场景互动台词 */
    public static String contextualLine(int hour, int mood, int focusMinutes, boolean checkedInToday, int streakDays) {
        if (hour >= 23 || hour < 5) {
            return "已经很晚啦，大脑需要睡眠来巩固记忆。合上书，早点休息吧。";
        }
        if (mood == 3) {
            return "感觉你今天有点累、有点难。没关系，小岸陪你坐一会儿，哪怕只背 10 个词也很棒。";
        }
        if (hour >= 5 && hour < 8 && !checkedInToday) {
            return "早起鸟上线！趁着清晨头脑最清醒，先去签到盖个章吧。";
        }
        if (focusMinutes >= 180) {
            return "今天已经专注 " + focusMinutes + " 分钟啦，手感火热！记得起来拉伸一下肩膀。";
        }
        if (!checkedInToday && hour >= 10) {
            return "今天还没在「签到」页盖章呢，别让连续记录断掉啦。";
        }
        if (streakDays >= 7) {
            return "已经连续打卡 " + streakDays + " 天，这种稳稳的节奏就是上岸的底气！";
        }
        return null;
    }
}

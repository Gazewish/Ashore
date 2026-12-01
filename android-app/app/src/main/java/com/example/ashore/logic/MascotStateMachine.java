package com.example.ashore.logic;

import com.example.ashore.R;

/**
 * 吉祥物「小岸」状态机。
 * 五条规则按优先级自上而下判定，第一条命中即返回（对应报告中的判定表）。
 */
public class MascotStateMachine {

    public static final int STATE_NORMAL = 0;
    public static final int STATE_PROUD = 1;
    public static final int STATE_TIRED = 2;
    public static final int STATE_HYPE = 3;
    public static final int STATE_IDLE = 4;

    /** 每杯咖啡按 80mg 咖啡因估算 */
    public static final int CAFFEINE_PER_CUP = 80;

    public static int state(int focusMinutes, int streakDays, int coffeeCups, int idleMinutes) {
        int caffeine = coffeeCups * CAFFEINE_PER_CUP;
        if (caffeine >= 400) {
            return STATE_HYPE;
        }
        if (focusMinutes >= 240) {
            return STATE_TIRED;
        }
        if (streakDays >= 7) {
            return STATE_PROUD;
        }
        if (idleMinutes >= 120) {
            return STATE_IDLE;
        }
        return STATE_NORMAL;
    }

    public static int drawableOf(int state) {
        switch (state) {
            case STATE_PROUD:
                return R.drawable.mascot_proud;
            case STATE_TIRED:
                return R.drawable.mascot_tired;
            case STATE_HYPE:
                return R.drawable.mascot_hype;
            case STATE_IDLE:
                return R.drawable.mascot_idle;
            default:
                return R.drawable.mascot_normal;
        }
    }

    public static String textOf(int state, int streakDays) {
        switch (state) {
            case STATE_PROUD:
                return "连续 " + streakDays + " 天了，你自己可能都没发现，小岸看见了。";
            case STATE_TIRED:
                return "今天的量已经够了。放下笔，去走两步，脑子比手更需要休息。";
            case STATE_HYPE:
                return "咖啡喝得有点多了。手在抖吧？喝口水，缓十分钟。";
            case STATE_IDLE:
                return "两个小时没动静了。不用骂自己，先做一个最小的事：翻开那一页。";
            default:
                return "小岸在这儿。今天也慢慢来，先把第一件事做完。";
        }
    }
}

package com.example.ashore.logic;

import com.example.ashore.model.Checkin;
import com.example.ashore.util.DateUtil;

/**
 * 连续签到天数计算。
 * 独立成类，便于单元测试，也便于在报告中单独说明算法。
 */
public class StreakCalculator {

    /**
     * 计算"今天签到之后"的连续天数。
     *
     * @param today 今天 yyyy-MM-dd
     * @param last  最近一次签到记录，没有则传 null
     */
    public static int next(String today, Checkin last) {
        if (last == null) {
            return 1;
        }
        if (today.equals(last.date)) {
            return last.streakDays;
        }
        int diff = DateUtil.daysBetween(last.date, today);
        if (diff == 1) {
            return last.streakDays + 1;
        }
        return 1;
    }
}

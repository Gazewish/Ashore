package com.example.ashore.logic;

import com.example.ashore.model.Quote;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 每日一句选取。
 * 1) 先按当前状态挑一个分类；
 * 2) 再用"日期哈希取模"在该分类内固定今天这一条 —— 保证同一天多次打开看到的是同一句。
 */
public class QuotePicker {

    public static Quote pick(List<Quote> all, String today, String preferredCategory) {
        if (all == null || all.isEmpty()) {
            return null;
        }
        List<Quote> pool = new ArrayList<>();
        if (preferredCategory != null) {
            for (Quote q : all) {
                if (preferredCategory.equals(q.category)) {
                    pool.add(q);
                }
            }
        }
        if (pool.isEmpty()) {
            pool = all;
        }
        int day = dayOfYear(today);
        int index = Math.abs(day * 7 + 3) % pool.size();
        return pool.get(index);
    }

    /**
     * 根据当前状态决定推送哪一类句子。
     * 刚起步且今天还没专注 -> 焦虑类；专注过久或咖啡过多 -> 疲惫类；
     * 连续签到到 7 天 -> 自信类；其余 -> 坚持类。
     */
    public static String categoryFor(int focusMinutes, int streakDays, int coffeeCups) {
        if (coffeeCups * 80 >= 400 || focusMinutes >= 240) {
            return Quote.CAT_TIRED;
        }
        if (streakDays >= 7) {
            return Quote.CAT_CONFIDENT;
        }
        if (focusMinutes == 0) {
            return Quote.CAT_ANXIOUS;
        }
        return Quote.CAT_PERSIST;
    }

    private static int dayOfYear(String date) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).parse(date);
            if (d == null) {
                return Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
            }
            Calendar c = Calendar.getInstance();
            c.setTime(d);
            return c.get(Calendar.DAY_OF_YEAR);
        } catch (Exception e) {
            return Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
        }
    }
}

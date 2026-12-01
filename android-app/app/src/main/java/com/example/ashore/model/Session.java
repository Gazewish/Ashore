package com.example.ashore.model;

/**
 * 会话记录。
 * type = work  ：打卡机的正计时（开始上班 -> 结束上班）
 * type = focus ：番茄钟专注
 * 两者共用一张表，字段一致，report 中称为「会话模型的统一抽象」。
 */
public class Session {
    public static final String TYPE_WORK = "work";
    public static final String TYPE_FOCUS = "focus";

    public long id;
    public long userId;
    public String type;
    public String subject;
    public String startTime;
    public String endTime;
    public int durationMin;
    public String date;
    public int interrupted;
    public int interruptCount;
}

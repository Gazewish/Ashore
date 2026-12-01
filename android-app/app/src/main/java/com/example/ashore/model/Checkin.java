package com.example.ashore.model;

/** 每日签到记录，一天一条（date 唯一） */
public class Checkin {
    public long id;
    public long userId;
    public String date;
    public String checkinTime;
    public int streakDays;
    public String checkinType;
}

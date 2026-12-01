package com.example.ashore.model;

/** 四科教材 / 真题套卷复习进度 */
public class StudyBook {
    public long id;
    public String subject;
    public String name;
    public String unit;
    public int currentVal;
    public int totalVal;
    public String updatedAt;

    public int percent() {
        if (totalVal <= 0) return 0;
        return Math.min(100, Math.max(0, currentVal * 100 / totalVal));
    }
}

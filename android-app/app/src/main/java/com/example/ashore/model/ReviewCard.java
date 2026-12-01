package com.example.ashore.model;

/** 艾宾浩斯错题 / 背诵记忆卡片 */
public class ReviewCard {
    public long id;
    public String subject;
    public String title;
    public String answer;
    /** 复习阶段：0->1天, 1->2天, 2->4天, 3->7天, 4->15天, 5->30天 */
    public int stage;
    public String nextReviewDate;
    public String createdAt;
}

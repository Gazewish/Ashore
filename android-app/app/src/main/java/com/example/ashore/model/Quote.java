package com.example.ashore.model;

/** 每日一句，一条记录同时含中文与英文 */
public class Quote {
    public static final String CAT_PERSIST = "persist";
    public static final String CAT_ANXIOUS = "anxious";
    public static final String CAT_TIRED = "tired";
    public static final String CAT_CONFIDENT = "confident";

    public long id;
    public String cnText;
    public String enText;
    public String author;
    public String category;
}

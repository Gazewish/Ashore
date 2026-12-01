package com.example.ashore.model;

/** 徽章定义 + 当前用户是否已拥有 */
public class Badge {
    public long id;
    public String code;
    public String name;
    public String conditionType;
    public int conditionValue;
    public boolean owned;
}

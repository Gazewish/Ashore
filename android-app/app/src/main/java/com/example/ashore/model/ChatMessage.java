package com.example.ashore.model;

/** 小岸 AI 智能体对话消息 */
public class ChatMessage {
    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";

    public long id;
    public String role;
    public String content;
    public String createdAt;
}

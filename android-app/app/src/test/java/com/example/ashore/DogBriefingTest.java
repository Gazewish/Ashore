package com.example.ashore;

import com.example.ashore.logic.DogCompanionManager;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class DogBriefingTest {

    @Test
    public void briefingIncludesCountdownTasksMemosAndReviews() {
        DogCompanionManager.StudyBriefing b = DogCompanionManager.composeBriefing(
                "距 2028 考研初试", 374, "浙江大学",
                Arrays.asList("背完 50 个核心词", "高数极限 10 题"), 3,
                Collections.singletonList("明天早上 8 点做英语真题阅读"),
                2, false, 45);

        assertTrue(b.spokenScript.contains("374 天"));
        assertTrue(b.spokenScript.contains("浙江大学"));
        assertTrue(b.spokenScript.contains("2 项未完成待办"));
        assertTrue(b.spokenScript.contains("背完 50 个核心词"));
        assertTrue(b.spokenScript.contains("2 张卡片"));
        assertTrue(b.spokenScript.contains("明天早上 8 点做英语真题阅读"));
        assertTrue(b.compactBadge.contains("374 天"));
        assertTrue(b.notificationBody.contains("背完 50 个核心词"));
    }

    @Test
    public void briefingCelebratesAllTasksCompleted() {
        DogCompanionManager.StudyBriefing b = DogCompanionManager.composeBriefing(
                "距 2028 考研初试", 100, "",
                Collections.<String>emptyList(), 4,
                Collections.<String>emptyList(),
                0, true, 120);

        assertTrue(b.spokenScript.contains("全部清空"));
        assertTrue(b.notificationBody.contains("今日待办已清零"));
    }

    @Test
    public void directCommandAndAiMoodMatcherWork() {
        DogCompanionManager.DirectCommand wag = DogCompanionManager.parseDirectCommand("小狗摇尾巴");
        assertNotNull(wag);
        assertEquals("wag_tail", wag.actionKey);

        DogCompanionManager.DirectCommand brief = DogCompanionManager.parseDirectCommand("报一下倒计时和未完成便签");
        assertNotNull(brief);
        assertTrue(brief.isBriefing);

        assertNull(DogCompanionManager.parseDirectCommand("帮我分析一下考研数学一的线代重点"));
        assertEquals("wiggle", DogCompanionManager.matchActionForAiReply("最近好焦虑怎么办", "放轻松"));
        assertEquals("greet", DogCompanionManager.matchActionForAiReply("帮我诊断一下偏科", "建议加强数学"));
    }
}

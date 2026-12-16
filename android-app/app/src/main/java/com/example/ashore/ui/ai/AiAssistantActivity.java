package com.example.ashore.ui.ai;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.ashore.R;
import com.example.ashore.db.ChatDao;
import com.example.ashore.db.TaskDao;
import com.example.ashore.logic.AiCoachClient;
import com.example.ashore.model.ChatMessage;
import com.example.ashore.util.DateUtil;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;

/**
 * 「小岸」考研智能体全屏对话页：
 * - 自动读取本机备考画像
 * - 支持在线大模型 API 与本地数据诊断双模式
 * - 支持一键将 AI 规划的任务导入首页「今日任务」
 */
public class AiAssistantActivity extends AppCompatActivity {

    public static final String EXTRA_AUTO_PROMPT = "extra_auto_prompt";

    private TextView tvAiMode;
    private MaterialButton btnSpeaker;
    private ScrollView scrollChat;
    private LinearLayout llMessages;
    private EditText etInput;
    private MaterialButton btnSend;

    private ChatDao chatDao;
    private TaskDao taskDao;
    private AiCoachClient aiClient;
    private com.example.ashore.logic.DogCompanionManager dogManager;
    private com.example.ashore.logic.DogSpeakerBridge dogSpeaker;
    private boolean requesting = false;
    private View thinkingBubble;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_assistant);

        tvAiMode = findViewById(R.id.tv_ai_mode);
        btnSpeaker = findViewById(R.id.btn_ai_speaker);
        scrollChat = findViewById(R.id.scroll_chat);
        llMessages = findViewById(R.id.ll_chat_messages);
        etInput = findViewById(R.id.et_chat_input);
        btnSend = findViewById(R.id.btn_chat_send);

        chatDao = new ChatDao(this);
        taskDao = new TaskDao(this);
        aiClient = new AiCoachClient(this);
        dogManager = new com.example.ashore.logic.DogCompanionManager(this);
        dogSpeaker = new com.example.ashore.logic.DogSpeakerBridge(this);

        findViewById(R.id.btn_ai_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_ai_config).setOnClickListener(v -> showConfigDialog());
        findViewById(R.id.btn_ai_clear).setOnClickListener(v -> confirmClear());
        if (btnSpeaker != null) {
            updateSpeakerButton();
            btnSpeaker.setOnClickListener(v -> {
                boolean next = !dogManager.isTtsEnabled();
                dogManager.setTtsEnabled(next);
                if (!next) dogSpeaker.stop();
                updateSpeakerButton();
                Toast.makeText(this, next ? "已开启小狗喇叭自动回复" : "已静音小狗喇叭", Toast.LENGTH_SHORT).show();
            });
        }
        btnSend.setOnClickListener(v -> sendCurrentInput());

        View chipBrief = findViewById(R.id.chip_quick_briefing);
        if (chipBrief != null) {
            chipBrief.setOnClickListener(v -> sendPrompt("报一下考研倒计时和未完成便签"));
        }
        findViewById(R.id.chip_quick_diagnose).setOnClickListener(v ->
                sendPrompt("结合我最近的专注时长和模考记录，帮我诊断一下偏科和复习进度。"));
        findViewById(R.id.chip_quick_plan).setOnClickListener(v ->
                sendPrompt("结合我当前的薄弱科目和待复习卡片，帮我排一份明天可执行的复习计划。"));
        findViewById(R.id.chip_quick_english).setOnClickListener(v -> {
            etInput.setText("请按考研英语标准帮我精批下面这段作文/翻译，指出语法问题并给高分表达：\n");
            etInput.setSelection(etInput.getText().length());
            etInput.requestFocus();
        });
        findViewById(R.id.chip_quick_mistake).setOnClickListener(v -> {
            etInput.setText("这道题/考点我总记混，请帮我拆解考点、记忆口诀和易错坑：\n");
            etInput.setSelection(etInput.getText().length());
            etInput.requestFocus();
        });
        findViewById(R.id.chip_quick_mood).setOnClickListener(v ->
                sendPrompt("最近复习有点焦虑、学不进去，给我一点务实的调整建议。"));

        updateModeLabel();
        loadHistoryOrWelcome();

        String autoPrompt = getIntent().getStringExtra(EXTRA_AUTO_PROMPT);
        if (autoPrompt != null && !autoPrompt.trim().isEmpty()) {
            sendPrompt(autoPrompt.trim());
        }
    }

    private void updateSpeakerButton() {
        if (btnSpeaker == null) return;
        btnSpeaker.setText(dogManager.isTtsEnabled() ? "🔊 喇叭开" : "🔇 静音");
    }

    @Override
    protected void onDestroy() {
        if (dogSpeaker != null) {
            dogSpeaker.release();
        }
        super.onDestroy();
    }

    private void updateModeLabel() {
        if (aiClient.isUseSpringBackend()) {
            tvAiMode.setText("Spring Boot + Python AI 后端");
        } else if (aiClient.isOnlineConfigured()) {
            tvAiMode.setText("端侧直连大模型 · " + aiClient.getModel());
        } else {
            tvAiMode.setText("本地数据诊断模式 · 点右上角可配置后端/大模型");
        }
    }

    private void loadHistoryOrWelcome() {
        llMessages.removeAllViews();
        List<ChatMessage> history = chatDao.listRecent(40);
        if (history.isEmpty()) {
            String welcome = "汪！我是你的桌面机械小狗「小岸」！我已经同步了你的考研倒计时、未完成待办、备忘便签、各科专注时长和艾宾浩斯复习进度。\n\n"
                    + "你可以直接点下方快捷指令让我帮你「诊断偏科」或「排明日计划」，也可以在右上角「配置 AI」接入 DeepSeek / 通义千问等大模型直接问真题、改英语作文。";
            chatDao.insert(ChatMessage.ROLE_ASSISTANT, welcome);
            history = chatDao.listRecent(40);
        }
        for (ChatMessage m : history) {
            appendBubble(m.role, m.content);
        }
        scrollToBottom();
    }

    private void sendCurrentInput() {
        String text = etInput.getText() == null ? "" : etInput.getText().toString().trim();
        if (text.isEmpty()) return;
        etInput.setText("");
        sendPrompt(text);
    }

    private void sendPrompt(String text) {
        if (requesting) {
            Toast.makeText(this, "小岸正在回复上一条消息…", Toast.LENGTH_SHORT).show();
            return;
        }
        List<ChatMessage> history = chatDao.listRecent(12);
        chatDao.insert(ChatMessage.ROLE_USER, text);
        appendBubble(ChatMessage.ROLE_USER, text);
        scrollToBottom();

        // 优先识别直接小狗指令（摇尾巴/坐下/前进/开灯/报倒计时与未完成便签等）
        com.example.ashore.logic.DogCompanionManager.DirectCommand cmd =
                com.example.ashore.logic.DogCompanionManager.parseDirectCommand(text);
        if (cmd != null) {
            String reply;
            if (cmd.isBriefing) {
                com.example.ashore.logic.DogCompanionManager.StudyBriefing b = dogManager.buildStudyBriefing();
                reply = b.spokenScript;
                dogManager.onStudyBriefingTrigger(b, null);
            } else if (cmd.isBatteryToggle) {
                reply = cmd.replySpeech;
                dogManager.toggleBatteryDisplay(null);
            } else {
                reply = cmd.replySpeech;
                dogManager.sendEvent("ai_cmd", cmd.actionKey, cmd.ledMode, reply, null);
            }
            chatDao.insert(ChatMessage.ROLE_ASSISTANT, reply);
            appendBubble(ChatMessage.ROLE_ASSISTANT, reply);
            scrollToBottom();
            dogSpeaker.speak(reply, st -> tvAiMode.setText(st));
            return;
        }

        showThinking(true);
        requesting = true;
        btnSend.setEnabled(false);

        aiClient.ask(text, history, (reply, fromOnline) -> runOnUiThread(() -> {
            requesting = false;
            btnSend.setEnabled(true);
            showThinking(false);
            chatDao.insert(ChatMessage.ROLE_ASSISTANT, reply);
            appendBubble(ChatMessage.ROLE_ASSISTANT, reply);
            scrollToBottom();

            // 提问或备考分析完成后：自动匹配情绪动作 + 自动通过小狗喇叭回复！
            String action = com.example.ashore.logic.DogCompanionManager.matchActionForAiReply(text, reply);
            String led = "wiggle".equals(action) ? "breathe_on" : "";
            dogManager.sendEvent("ai_reply", action, led, reply, null);
            dogSpeaker.speak(reply, st -> tvAiMode.setText(st));
        }));
    }

    private void showThinking(boolean show) {
        if (show) {
            if (thinkingBubble == null) {
                TextView tv = new TextView(this);
                tv.setText("小岸正在结合你的备考数据思考中…");
                tv.setTextColor(getColor(R.color.text_hint));
                tv.setTextSize(12.5f);
                tv.setPadding(dp(12), dp(8), dp(12), dp(8));
                thinkingBubble = tv;
            }
            if (thinkingBubble.getParent() == null) {
                llMessages.addView(thinkingBubble);
            }
        } else if (thinkingBubble != null && thinkingBubble.getParent() != null) {
            llMessages.removeView(thinkingBubble);
        }
    }

    private void appendBubble(String role, String content) {
        boolean isUser = ChatMessage.ROLE_USER.equals(role);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams outerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        outerLp.bottomMargin = dp(12);
        container.setGravity(isUser ? Gravity.END : Gravity.START);

        LinearLayout bubble = new LinearLayout(this);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setPadding(dp(14), dp(11), dp(14), dp(11));
        bubble.setBackgroundResource(isUser ? R.drawable.bg_hero : R.drawable.bg_card);
        bubble.setElevation(dp(1));

        TextView tv = new TextView(this);
        tv.setText(content);
        tv.setTextColor(getColor(isUser ? R.color.on_ink : R.color.text_primary));
        tv.setTextSize(14f);
        tv.setLineSpacing(dp(4), 1f);
        tv.setTextIsSelectable(true);
        bubble.addView(tv);

        if (!isUser) {
            List<String> extracted = AiCoachClient.extractActionTasks(content);
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, dp(8), 0, 0);

            TextView btnSpeak = makeActionChip("🔊 喇叭播报");
            btnSpeak.setOnClickListener(v -> {
                String act = com.example.ashore.logic.DogCompanionManager.matchActionForAiReply("", content);
                dogManager.sendEvent("ai_replay", act, "", content, null);
                dogSpeaker.speak(content, st -> tvAiMode.setText(st));
            });
            actions.addView(btnSpeak);

            TextView btnCopy = makeActionChip("复制");
            LinearLayout.LayoutParams lpCopy = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpCopy.leftMargin = dp(8);
            btnCopy.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("xiaoan_reply", content));
                    Toast.makeText(this, "已复制回答", Toast.LENGTH_SHORT).show();
                }
            });
            actions.addView(btnCopy, lpCopy);

            if (!extracted.isEmpty()) {
                TextView btnImport = makeActionChip("+ 导入今日任务(" + extracted.size() + ")");
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.leftMargin = dp(8);
                btnImport.setOnClickListener(v -> {
                    String today = DateUtil.today();
                    for (String t : extracted) {
                        taskDao.insert(today, t);
                    }
                    Toast.makeText(this, "已将 " + extracted.size() + " 条计划导入首页「今日任务」",
                            Toast.LENGTH_LONG).show();
                });
                actions.addView(btnImport, lp);
            }
            bubble.addView(actions);
        }

        LinearLayout.LayoutParams bubbleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (isUser) {
            bubbleLp.leftMargin = dp(48);
        } else {
            bubbleLp.rightMargin = dp(24);
        }
        container.addView(bubble, bubbleLp);
        llMessages.addView(container, outerLp);
    }

    private TextView makeActionChip(String label) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(getColor(R.color.on_tile_green));
        tv.setTextSize(11.5f);
        tv.setBackgroundResource(R.drawable.bg_tile_green);
        tv.setPadding(dp(10), dp(4), dp(10), dp(4));
        return tv;
    }

    private void showConfigDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_ai_config, null, false);
        com.google.android.material.materialswitch.MaterialSwitch swSpring = view.findViewById(R.id.sw_use_spring);
        TextInputEditText etSpringUrl = view.findViewById(R.id.et_spring_url);
        TextInputEditText etUrl = view.findViewById(R.id.et_ai_url);
        TextInputEditText etModel = view.findViewById(R.id.et_ai_model);
        TextInputEditText etKey = view.findViewById(R.id.et_ai_key);

        swSpring.setChecked(aiClient.isUseSpringBackend());
        etSpringUrl.setText(aiClient.getSpringUrl());
        etUrl.setText(aiClient.getBaseUrl());
        etModel.setText(aiClient.getModel());
        etKey.setText(aiClient.getApiKey());

        view.findViewById(R.id.btn_preset_deepseek).setOnClickListener(v -> {
            etUrl.setText("https://api.deepseek.com/v1");
            etModel.setText("deepseek-chat");
        });
        view.findViewById(R.id.btn_preset_qwen).setOnClickListener(v -> {
            etUrl.setText("https://dashscope.aliyuncs.com/compatible-mode/v1");
            etModel.setText("qwen-plus");
        });
        view.findViewById(R.id.btn_preset_glm).setOnClickListener(v -> {
            etUrl.setText("https://open.bigmodel.cn/api/paas/v4");
            etModel.setText("glm-4-flash");
        });

        new MaterialAlertDialogBuilder(this)
                .setTitle("配置后端与 AI 大模型")
                .setView(view)
                .setPositiveButton("保存", (d, w) -> {
                    aiClient.saveConfig(swSpring.isChecked(), textOf(etSpringUrl),
                            textOf(etUrl), textOf(etKey), textOf(etModel));
                    updateModeLabel();
                    Toast.makeText(this, "配置已保存", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmClear() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("清空对话记录")
                .setMessage("确定清空和小岸的历史聊天吗？")
                .setPositiveButton("清空", (d, w) -> {
                    chatDao.clearAll();
                    loadHistoryOrWelcome();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void scrollToBottom() {
        scrollChat.post(() -> scrollChat.fullScroll(View.FOCUS_DOWN));
    }

    private String textOf(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}

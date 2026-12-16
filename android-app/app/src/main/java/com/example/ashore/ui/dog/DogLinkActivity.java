package com.example.ashore.ui.dog;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.ashore.R;
import com.example.ashore.logic.DogCompanionManager;
import com.example.ashore.logic.DogReminderScheduler;
import com.example.ashore.logic.DogSpeakerBridge;
import com.example.ashore.service.DogReminderReceiver;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.Locale;

/**
 * 研岸 × 机器小狗伴学联动中心：
 * 支持三模式切换（虚拟模拟 / 手机热点局域网直连 / 阿里云 18095 公网中继）、
 * 考研倒计时与未完成便签播报、每日定时督学提醒及快捷动作测试。
 */
public class DogLinkActivity extends AppCompatActivity {

    private DogCompanionManager dogManager;
    private DogSpeakerBridge dogSpeaker;

    private TextView tvConnBadge;
    private TextView tvCountdown;
    private TextView tvStats;
    private TextView tvLastAction;
    private TextView tvBriefingDetail;
    private TextView tvReminderTime;
    private TextView tvPingResult;

    private SwitchMaterial swReminder;
    private RadioButton rbModeSim;
    private RadioButton rbModeLan;
    private RadioButton rbModeCloud;
    private SwitchMaterial swAutoLink;
    private SwitchMaterial swTts;
    private EditText etDogIp;
    private EditText etDogPort;
    private EditText etCloudUrl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dog_link);

        android.view.View contentView = findViewById(R.id.content_dog_link);
        final int padL = contentView.getPaddingLeft();
        final int padT = contentView.getPaddingTop();
        final int padR = contentView.getPaddingRight();
        final int padB = contentView.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root_dog_link), (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            contentView.setPadding(padL, padT + sys.top, padR, padB + sys.bottom);
            return insets;
        });

        dogManager = new DogCompanionManager(this);
        dogSpeaker = new DogSpeakerBridge(this);

        tvConnBadge = findViewById(R.id.tv_dog_conn_badge);
        tvCountdown = findViewById(R.id.tv_briefing_countdown);
        tvStats = findViewById(R.id.tv_briefing_stats);
        tvLastAction = findViewById(R.id.tv_dog_last_action);
        tvBriefingDetail = findViewById(R.id.tv_briefing_detail);
        tvReminderTime = findViewById(R.id.tv_reminder_time);
        tvPingResult = findViewById(R.id.tv_ping_result);

        swReminder = findViewById(R.id.sw_reminder);
        rbModeSim = findViewById(R.id.rb_mode_sim);
        rbModeLan = findViewById(R.id.rb_mode_lan);
        rbModeCloud = findViewById(R.id.rb_mode_cloud);
        swAutoLink = findViewById(R.id.sw_auto_link);
        swTts = findViewById(R.id.sw_tts);
        etDogIp = findViewById(R.id.et_dog_ip);
        etDogPort = findViewById(R.id.et_dog_port);
        etCloudUrl = findViewById(R.id.et_cloud_url);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_broadcast_now).setOnClickListener(v -> broadcastBriefing());
        findViewById(R.id.btn_send_test_notice).setOnClickListener(v -> {
            DogReminderReceiver.postReminderNow(this);
            Toast.makeText(this, "已发送小岸考研督学提醒，并联动桌宠！", Toast.LENGTH_SHORT).show();
            refreshAll();
        });

        swReminder.setOnCheckedChangeListener((buttonView, isChecked) -> {
            dogManager.setReminderEnabled(isChecked);
            if (isChecked) {
                DogReminderScheduler.scheduleDaily(this, dogManager.getReminderHour(), dogManager.getReminderMinute());
                Toast.makeText(this, "已开启每日 " + formatTime(dogManager.getReminderHour(), dogManager.getReminderMinute()) + " 督学提醒", Toast.LENGTH_SHORT).show();
            } else {
                DogReminderScheduler.cancel(this);
                Toast.makeText(this, "已关闭每日定时提醒", Toast.LENGTH_SHORT).show();
            }
        });

        findViewById(R.id.btn_pick_time).setOnClickListener(v -> new TimePickerDialog(this, (view, hourOfDay, minute) -> {
            dogManager.setReminderTime(hourOfDay, minute);
            tvReminderTime.setText("每日提醒时间：" + formatTime(hourOfDay, minute));
            if (dogManager.isReminderEnabled()) {
                DogReminderScheduler.scheduleDaily(this, hourOfDay, minute);
            }
            Toast.makeText(this, "提醒时间已更新为 " + formatTime(hourOfDay, minute), Toast.LENGTH_SHORT).show();
        }, dogManager.getReminderHour(), dogManager.getReminderMinute(), true).show());

        findViewById(R.id.btn_save_dog).setOnClickListener(v -> {
            int mode = DogCompanionManager.MODE_SIM;
            if (rbModeLan.isChecked()) mode = DogCompanionManager.MODE_LAN;
            else if (rbModeCloud.isChecked()) mode = DogCompanionManager.MODE_CLOUD;
            dogManager.setConnMode(mode);
            dogManager.setAutoLinkEnabled(swAutoLink.isChecked());
            dogManager.setTtsEnabled(swTts.isChecked());
            dogManager.setDogIp(etDogIp.getText().toString());
            int port = 8088;
            try {
                port = Integer.parseInt(etDogPort.getText().toString().trim());
            } catch (Exception ignored) {}
            dogManager.setDogPort(port);
            dogManager.setCloudUrl(etCloudUrl.getText().toString());
            refreshAll();
            Toast.makeText(this, "小岸桌宠配置已保存", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btn_ping_dog).setOnClickListener(v -> {
            tvPingResult.setText("正在探测 " + dogManager.getBaseUrl() + " ...");
            dogManager.pingDevice((ok, msg) -> tvPingResult.setText((ok ? "✅ " : "⚠️ ") + msg));
        });

        setupQuickActions();
        loadConfig();
        refreshAll();
    }

    private void setupQuickActions() {
        GridLayout grid = findViewById(R.id.grid_quick_actions);
        float d = getResources().getDisplayMetrics().density;
        int m = Math.round(4 * d);
        String[][] actions = {
                {"greet", "👋 打招呼 0x43", "action"},
                {"wag_tail", "🐾 摇尾巴 0x40", "action"},
                {"lie_down", "📖 趴下陪学 0x32", "action"},
                {"stretch", "🧘 伸懒腰 0x48", "action"},
                {"jump_forward", "🎉 向前跳 0x41", "action"},
                {"wiggle", "🔔 摇摆提醒 0x37", "action"},
                {"breathe_on", "✨ 呼吸灯 0x46", "led"},
                {"sleep", "🌙 晚安睡觉 0x29", "action"}
        };
        for (String[] a : actions) {
            MaterialButton btn = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText(a[1]);
            btn.setTextSize(12f);
            btn.setMaxLines(1);
            btn.setInsetTop(0);
            btn.setInsetBottom(0);
            btn.setCornerRadius(Math.round(12 * d));
            btn.setPadding(Math.round(6 * d), 0, Math.round(6 * d), 0);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.height = Math.round(42 * d);
            lp.setMargins(m, m, m, m);
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            btn.setLayoutParams(lp);
            btn.setOnClickListener(v -> {
                if ("led".equals(a[2])) {
                    dogManager.sendManualLed(a[0], a[1], (ok, msg) -> {
                        tvLastAction.setText("最近动作：" + dogManager.getLastActionLabel());
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                    });
                } else {
                    dogManager.sendManualAction(a[0], a[1], (ok, msg) -> {
                        tvLastAction.setText("最近动作：" + dogManager.getLastActionLabel());
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                    });
                }
            });
            grid.addView(btn);
        }
    }

    private void loadConfig() {
        swReminder.setChecked(dogManager.isReminderEnabled());
        tvReminderTime.setText("每日提醒时间：" + formatTime(dogManager.getReminderHour(), dogManager.getReminderMinute()));
        int mode = dogManager.getConnMode();
        rbModeSim.setChecked(mode == DogCompanionManager.MODE_SIM);
        rbModeLan.setChecked(mode == DogCompanionManager.MODE_LAN);
        rbModeCloud.setChecked(mode == DogCompanionManager.MODE_CLOUD);
        swAutoLink.setChecked(dogManager.isAutoLinkEnabled());
        swTts.setChecked(dogManager.isTtsEnabled());
        etDogIp.setText(dogManager.getDogIp());
        etDogPort.setText(String.valueOf(dogManager.getDogPort()));
        etCloudUrl.setText(dogManager.getCloudUrl());
    }

    private void refreshAll() {
        tvConnBadge.setText(dogManager.getConnectionBadge());
        tvLastAction.setText("最近动作：" + dogManager.getLastActionLabel());

        DogCompanionManager.StudyBriefing b = dogManager.buildStudyBriefing();
        tvCountdown.setText(b.examLabel + "还有 " + b.daysLeft + " 天");
        tvStats.setText("未完成待办 " + b.pendingTasks.size() + " 项 · 备忘便签 " + b.recentMemos.size()
                + " 条 · 到期复习 " + b.dueReviewCards + " 张");

        StringBuilder detail = new StringBuilder();
        detail.append("【小岸口播稿预览】\n").append(b.spokenScript);
        if (!b.pendingTasks.isEmpty()) {
            detail.append("\n\n【今日未完成待办】");
            for (int i = 0; i < b.pendingTasks.size(); i++) {
                detail.append("\n• ").append(b.pendingTasks.get(i));
            }
        }
        if (!b.recentMemos.isEmpty()) {
            detail.append("\n\n【最近备忘便签】");
            for (String m : b.recentMemos) {
                detail.append("\n📝 ").append(m);
            }
        }
        tvBriefingDetail.setText(detail.toString());
    }

    private void broadcastBriefing() {
        DogCompanionManager.StudyBriefing b = dogManager.buildStudyBriefing();
        dogSpeaker.speak(b.spokenScript, st -> tvPingResult.setText(st));
        dogManager.onStudyBriefingTrigger(b, (ok, msg) -> {
            tvLastAction.setText("最近动作：" + dogManager.getLastActionLabel());
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        });
    }

    private static String formatTime(int h, int m) {
        return String.format(Locale.CHINA, "%02d:%02d", h, m);
    }

    @Override
    protected void onDestroy() {
        if (dogSpeaker != null) {
            dogSpeaker.release();
        }
        super.onDestroy();
    }
}

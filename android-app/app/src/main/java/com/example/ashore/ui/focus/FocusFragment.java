package com.example.ashore.ui.focus;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.ashore.R;
import com.example.ashore.db.BadgeDao;
import com.example.ashore.db.SessionDao;
import com.example.ashore.logic.NoisePlayer;
import com.example.ashore.model.Session;
import com.example.ashore.util.DateUtil;
import com.example.ashore.widget.RingProgressView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;

import java.util.List;

/**
 * 专注页：科目 / 时长（含自定义） / 声景选择 + 环形倒计时（支持暂停/继续） + 中断检测 + 结算与徽章补发 + 近期记录。
 *
 * 计时采用「当前时刻 - 开始时刻 - 累计暂停时长」求差，切后台不会偏掉。
 */
public class FocusFragment extends Fragment {

    private RingProgressView ring;
    private MaterialButton btnFocus;
    private MaterialButton btnPause;
    private TextView tvTodayMinutes;
    private TextView tvSessionCount;
    private TextView tvInterruptTotal;
    private TextView tvHistoryEmpty;
    private LinearLayout llFocusHistory;

    private Chip chipPolitics;
    private Chip chipEnglish;
    private Chip chipMath;
    private Chip chipMajor;
    private Chip chip25;
    private Chip chip45;
    private Chip chip90;
    private Chip chipCustomDur;
    private Chip chipNoiseNone;
    private Chip chipNoiseBrown;
    private Chip chipNoisePink;
    private Chip chipNoiseWhite;

    private View cardOptions;
    private View cardSummary;
    private View cardHistory;

    private final NoisePlayer noise = new NoisePlayer();
    private int noiseType = NoisePlayer.TYPE_BROWN;

    private SessionDao sessionDao;
    private BadgeDao badgeDao;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private long sessionId = -1L;
    private long startMillis;
    private long pausedTotalMillis = 0L;
    private long pauseStartMillis = 0L;
    private int totalSec = 25 * 60;
    private int customMinutes = 60;
    private String subject = "政治";
    private int interruptCount = 0;
    private boolean running = false;
    private boolean paused = false;

    private long lastNotifySec = -1L;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!running || paused) {
                return;
            }
            long elapsed = elapsedSeconds();
            long remain = totalSec - elapsed;
            if (remain <= 0) {
                finish(true);
                return;
            }
            String formatted = DateUtil.formatMinSec(remain * 1000L);
            ring.setTimeText(formatted);
            ring.setProgress(elapsed / (float) totalSec);
            if (remain != lastNotifySec && getContext() != null) {
                lastNotifySec = remain;
                com.example.ashore.service.FocusTimerService.update(
                        getContext(), subject, formatted, false);
            }
            handler.postDelayed(this, 500L);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_focus, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ring = view.findViewById(R.id.ring_progress);
        btnFocus = view.findViewById(R.id.btn_focus);
        btnPause = view.findViewById(R.id.btn_pause);
        tvTodayMinutes = view.findViewById(R.id.tv_today_minutes);
        tvSessionCount = view.findViewById(R.id.tv_session_count);
        tvInterruptTotal = view.findViewById(R.id.tv_interrupt_total);
        tvHistoryEmpty = view.findViewById(R.id.tv_history_empty);
        llFocusHistory = view.findViewById(R.id.ll_focus_history);

        chipPolitics = view.findViewById(R.id.chip_politics);
        chipEnglish = view.findViewById(R.id.chip_english);
        chipMath = view.findViewById(R.id.chip_math);
        chipMajor = view.findViewById(R.id.chip_major);
        chip25 = view.findViewById(R.id.chip_25);
        chip45 = view.findViewById(R.id.chip_45);
        chip90 = view.findViewById(R.id.chip_90);
        chipCustomDur = view.findViewById(R.id.chip_custom_dur);
        chipNoiseNone = view.findViewById(R.id.chip_noise_none);
        chipNoiseBrown = view.findViewById(R.id.chip_noise_brown);
        chipNoisePink = view.findViewById(R.id.chip_noise_pink);
        chipNoiseWhite = view.findViewById(R.id.chip_noise_white);

        cardOptions = view.findViewById(R.id.card_options);
        cardSummary = view.findViewById(R.id.card_summary);
        cardHistory = view.findViewById(R.id.card_history);

        sessionDao = new SessionDao(requireContext());
        badgeDao = new BadgeDao(requireContext());

        View.OnClickListener subjectClick = v -> subject = ((Chip) v).getText().toString();
        chipPolitics.setOnClickListener(subjectClick);
        chipEnglish.setOnClickListener(subjectClick);
        chipMath.setOnClickListener(subjectClick);
        chipMajor.setOnClickListener(subjectClick);

        chip25.setOnClickListener(v -> selectDuration(25));
        chip45.setOnClickListener(v -> selectDuration(45));
        chip90.setOnClickListener(v -> selectDuration(90));
        chipCustomDur.setOnClickListener(v -> showCustomDurationDialog());

        chipNoiseNone.setOnClickListener(v -> selectNoise(NoisePlayer.TYPE_NONE));
        chipNoiseBrown.setOnClickListener(v -> selectNoise(NoisePlayer.TYPE_BROWN));
        chipNoisePink.setOnClickListener(v -> selectNoise(NoisePlayer.TYPE_PINK));
        chipNoiseWhite.setOnClickListener(v -> selectNoise(NoisePlayer.TYPE_WHITE));

        btnFocus.setOnClickListener(v -> {
            if (running) {
                finish(false);
            } else {
                start();
            }
        });

        btnPause.setOnClickListener(v -> togglePause());

        ring.setTimeText(DateUtil.formatMinSec(totalSec * 1000L));
        ring.setSubText("待开始");
        refreshSummary();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && sessionDao != null) {
            refreshSummary();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (sessionDao != null && !running) {
            refreshSummary();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        // 专注期间（非暂停状态）切出应用，记一次中断
        if (running && !paused && sessionId > 0) {
            interruptCount++;
            sessionDao.markInterrupt(sessionId, interruptCount);
        }
    }

    @Override
    public void onDestroyView() {
        handler.removeCallbacks(ticker);
        noise.stop();
        if (getContext() != null) {
            com.example.ashore.service.FocusTimerService.stop(getContext());
        }
        super.onDestroyView();
    }

    // ------------------------------------------------------------------ 选项联动

    private void selectDuration(int minutes) {
        totalSec = minutes * 60;
        if (!running) {
            ring.setProgress(0f);
            ring.setTimeText(DateUtil.formatMinSec(totalSec * 1000L));
            ring.setSubText("待开始");
        }
    }

    private void showCustomDurationDialog() {
        EditText et = new EditText(requireContext());
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setHint("请输入 5 ~ 180 之间的分钟数");
        et.setText(String.valueOf(customMinutes));
        int pad = dp(20);
        LinearLayout wrap = new LinearLayout(requireContext());
        wrap.setPadding(pad, dp(10), pad, 0);
        wrap.addView(et, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("自定义专注时长（分钟）")
                .setView(wrap)
                .setPositiveButton("确定", (d, w) -> {
                    String raw = et.getText() == null ? "" : et.getText().toString().trim();
                    try {
                        int min = Integer.parseInt(raw);
                        if (min < 5 || min > 180) {
                            Toast.makeText(requireContext(), "请填写 5 ~ 180 分钟", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        customMinutes = min;
                        chipCustomDur.setText(min + " 分钟");
                        selectDuration(min);
                    } catch (Exception e) {
                        Toast.makeText(requireContext(), "请输入有效数字", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void selectNoise(int newType) {
        noiseType = newType;
        noise.setType(newType);
        if (running && !paused) {
            if (newType == NoisePlayer.TYPE_NONE) {
                noise.stop();
            } else if (!noise.isPlaying()) {
                noise.start();
            }
        }
    }

    // ------------------------------------------------------------------ 开始 / 暂停 / 结束

    private long elapsedSeconds() {
        long pausedSoFar = pausedTotalMillis;
        if (paused && pauseStartMillis > 0L) {
            pausedSoFar += (System.currentTimeMillis() - pauseStartMillis);
        }
        return Math.max(0L, (System.currentTimeMillis() - startMillis - pausedSoFar) / 1000L);
    }

    private void start() {
        sessionId = sessionDao.open(Session.TYPE_FOCUS, subject,
                DateUtil.nowDateTime(), DateUtil.today());
        if (sessionId <= 0) {
            return;
        }
        startMillis = System.currentTimeMillis();
        pausedTotalMillis = 0L;
        pauseStartMillis = 0L;
        interruptCount = 0;
        running = true;
        paused = false;

        ring.setProgress(0f);
        ring.setTimeText(DateUtil.formatMinSec(totalSec * 1000L));
        ring.setSubText("专注中 · " + subject);
        btnFocus.setText("提前结束");
        btnPause.setText("暂停");
        btnPause.setVisibility(View.VISIBLE);
        setChipsEnabled(false);
        enterImmersive();
        lastNotifySec = -1L;
        com.example.ashore.service.FocusTimerService.update(
                requireContext(), subject, DateUtil.formatMinSec(totalSec * 1000L), false);
        new com.example.ashore.logic.DogCompanionManager(requireContext())
                .onFocusStart(subject, totalSec / 60, null);
        handler.post(ticker);
    }

    private void togglePause() {
        if (!running) {
            return;
        }
        if (!paused) {
            paused = true;
            pauseStartMillis = System.currentTimeMillis();
            handler.removeCallbacks(ticker);
            noise.stop();
            btnPause.setText("继续");
            ring.setSubText("已暂停 · " + subject);
            long remain = Math.max(0L, totalSec - elapsedSeconds());
            com.example.ashore.service.FocusTimerService.update(
                    requireContext(), subject, DateUtil.formatMinSec(remain * 1000L), true);
        } else {
            if (pauseStartMillis > 0L) {
                pausedTotalMillis += (System.currentTimeMillis() - pauseStartMillis);
                pauseStartMillis = 0L;
            }
            paused = false;
            btnPause.setText("暂停");
            ring.setSubText("专注中 · " + subject);
            if (noiseType != NoisePlayer.TYPE_NONE) {
                noise.setType(noiseType);
                noise.start();
            }
            handler.post(ticker);
        }
    }

    /** 进入沉浸：隐藏设定卡片，圆环放大，可选播放实时合成声景 */
    private void enterImmersive() {
        cardOptions.setVisibility(View.GONE);
        cardSummary.setVisibility(View.GONE);
        cardHistory.setVisibility(View.GONE);
        ring.animate().scaleX(1.14f).scaleY(1.14f).setDuration(280L).start();
        if (noiseType != NoisePlayer.TYPE_NONE) {
            noise.setType(noiseType);
            noise.start();
        }
    }

    private void exitImmersive() {
        cardOptions.setVisibility(View.VISIBLE);
        cardSummary.setVisibility(View.VISIBLE);
        cardHistory.setVisibility(View.VISIBLE);
        ring.animate().scaleX(1f).scaleY(1f).setDuration(280L).start();
        noise.stop();
    }

    private void finish(boolean completed) {
        if (!running) {
            return;
        }
        long elapsed = elapsedSeconds();
        running = false;
        paused = false;
        handler.removeCallbacks(ticker);
        exitImmersive();
        com.example.ashore.service.FocusTimerService.stop(requireContext());

        int usedSec = (int) Math.min(Math.max(elapsed, 1L), totalSec);

        sessionDao.close(sessionId, DateUtil.nowDateTime(), usedSec);
        if (interruptCount > 0) {
            sessionDao.markInterrupt(sessionId, interruptCount);
        }

        // 检查专注累计时长徽章（例如百小时）并发放贝壳奖励
        String unlockedBadge = badgeDao.unlockByFocusMinutes(sessionDao.totalFocusMinutes());
        int earnedShells = usedSec >= 60 ? (10 + (usedSec / 600) * 2) : 3;
        new com.example.ashore.logic.MascotCompanion(requireContext()).earnShells(earnedShells);
        new com.example.ashore.logic.DogCompanionManager(requireContext())
                .onFocusFinish(completed, Math.max(1, usedSec / 60), null);

        ring.setProgress(completed ? 1f : usedSec / (float) totalSec);
        ring.setTimeText(DateUtil.formatMinSec(usedSec * 1000L));
        ring.setSubText(completed ? "已完成" : "已提前结束");
        btnFocus.setText("开始专注");
        btnPause.setVisibility(View.GONE);
        setChipsEnabled(true);

        showResultDialog(usedSec, completed, unlockedBadge, earnedShells);
        refreshSummary();
        new com.example.ashore.logic.AuthClient(requireContext()).syncStudySnapshotAsync(null);
    }

    private void showResultDialog(int usedSec, boolean completed,
                                  @Nullable String unlockedBadge, int earnedShells) {
        String title = completed ? "专注完成" : "本次提前结束";
        StringBuilder sb = new StringBuilder();
        sb.append("科目：").append(subject)
                .append("\n本次时长：").append(DateUtil.formatMinSec(usedSec * 1000L))
                .append("\n中断次数：").append(interruptCount).append(" 次")
                .append("\n小岸奖励：+").append(earnedShells).append(" 贝壳 🐚");
        if (unlockedBadge != null) {
            sb.append("\n\n解锁新徽章：").append(unlockedBadge);
        }
        sb.append(interruptCount > 0 ? "\n\n下次把手机扣在桌上试试。" : "\n\n一次没断，这就是状态。");
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(sb.toString())
                .setPositiveButton("知道了", null)
                .show();
    }

    private void setChipsEnabled(boolean enabled) {
        chipPolitics.setEnabled(enabled);
        chipEnglish.setEnabled(enabled);
        chipMath.setEnabled(enabled);
        chipMajor.setEnabled(enabled);
        chip25.setEnabled(enabled);
        chip45.setEnabled(enabled);
        chip90.setEnabled(enabled);
        chipCustomDur.setEnabled(enabled);
    }

    private void refreshSummary() {
        String today = DateUtil.today();
        tvTodayMinutes.setText(String.valueOf(sessionDao.sumMinutes(today, Session.TYPE_FOCUS)));
        tvSessionCount.setText(String.valueOf(sessionDao.countSessions(today, Session.TYPE_FOCUS)));
        tvInterruptTotal.setText(String.valueOf(sessionDao.sumInterrupts(today, Session.TYPE_FOCUS)));
        renderHistory();
    }

    private void renderHistory() {
        llFocusHistory.removeAllViews();
        List<Session> list = sessionDao.recentFocusSessions(8);
        if (list.isEmpty()) {
            tvHistoryEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvHistoryEmpty.setVisibility(View.GONE);
        int textPrimary = requireContext().getColor(R.color.text_primary);
        int textSecondary = requireContext().getColor(R.color.text_secondary);
        int brandPrimary = requireContext().getColor(R.color.brand_primary);
        int dividerColor = requireContext().getColor(R.color.divider);

        for (int i = 0; i < list.size(); i++) {
            Session s = list.get(i);
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(9), 0, dp(9));

            LinearLayout left = new LinearLayout(requireContext());
            left.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

            TextView tvSub = new TextView(requireContext());
            String subj = (s.subject == null || s.subject.isEmpty()) ? "专注" : s.subject;
            tvSub.setText(subj + (s.interruptCount == 0 ? " · 零中断" : " · 中断 " + s.interruptCount + " 次"));
            tvSub.setTextColor(textPrimary);
            tvSub.setTextSize(14f);

            TextView tvTime = new TextView(requireContext());
            String timeLabel = s.startTime != null && s.startTime.length() >= 16
                    ? s.startTime.substring(5, 16) : s.date;
            tvTime.setText(timeLabel);
            tvTime.setTextColor(textSecondary);
            tvTime.setTextSize(11f);
            left.addView(tvSub);
            left.addView(tvTime);

            TextView tvDur = new TextView(requireContext());
            int min = Math.max(1, s.durationMin);
            tvDur.setText(min + " 分钟");
            tvDur.setTextColor(brandPrimary);
            tvDur.setTextSize(13f);
            tvDur.setTypeface(null, android.graphics.Typeface.BOLD);
            tvDur.setGravity(android.view.Gravity.CENTER_VERTICAL);

            row.addView(left, lpLeft);
            row.addView(tvDur);
            llFocusHistory.addView(row);

            if (i < list.size() - 1) {
                View div = new View(requireContext());
                div.setBackgroundColor(dividerColor);
                llFocusHistory.addView(div, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1));
            }
        }
    }

    private int dp(int v) {
        return Math.round(v * requireContext().getResources().getDisplayMetrics().density);
    }
}

package com.example.ashore.ui.checkin;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.ashore.R;
import com.example.ashore.db.BadgeDao;
import com.example.ashore.db.CheckinDao;
import com.example.ashore.db.MemoDao;
import com.example.ashore.db.SessionDao;
import com.example.ashore.logic.StreakCalculator;
import com.example.ashore.model.Checkin;
import com.example.ashore.model.Memo;
import com.example.ashore.util.DateUtil;
import com.example.ashore.widget.HeatmapView;
import com.google.android.material.button.MaterialButton;

import java.util.Calendar;
import java.util.List;

/**
 * 签到：连续天数、今日签到（含印章动画）、本月热力图、概览与每日复盘备忘录。
 */
public class CheckInFragment extends Fragment {

    private TextView tvStreak;
    private TextView tvCheckinHint;
    private TextView tvMonthDays;
    private TextView tvBadgeCount;
    private TextView tvTotalDays;
    private TextView tvMemoEmpty;
    private LinearLayout llMemos;
    private TextView tvReviewBadge;
    private TextView tvReviewEmpty;
    private LinearLayout llReviews;
    private MaterialButton btnCheckin;
    private MaterialButton btnAddMemo;
    private MaterialButton btnAddReview;
    private HeatmapView heatmap;
    private FrameLayout stampOverlay;
    private TextView tvStamp;

    private CheckinDao checkinDao;
    private BadgeDao badgeDao;
    private SessionDao sessionDao;
    private MemoDao memoDao;
    private com.example.ashore.db.ReviewCardDao reviewDao;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_checkin, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvStreak = view.findViewById(R.id.tv_streak);
        tvCheckinHint = view.findViewById(R.id.tv_checkin_hint);
        tvMonthDays = view.findViewById(R.id.tv_month_days);
        tvBadgeCount = view.findViewById(R.id.tv_badge_count);
        tvTotalDays = view.findViewById(R.id.tv_total_days);
        tvMemoEmpty = view.findViewById(R.id.tv_memo_empty);
        llMemos = view.findViewById(R.id.ll_memos);
        tvReviewBadge = view.findViewById(R.id.tv_review_badge);
        tvReviewEmpty = view.findViewById(R.id.tv_review_empty);
        llReviews = view.findViewById(R.id.ll_reviews);
        btnCheckin = view.findViewById(R.id.btn_checkin);
        btnAddMemo = view.findViewById(R.id.btn_add_memo);
        btnAddReview = view.findViewById(R.id.btn_add_review);
        heatmap = view.findViewById(R.id.heatmap);
        stampOverlay = view.findViewById(R.id.stamp_overlay);
        tvStamp = view.findViewById(R.id.tv_stamp);

        checkinDao = new CheckinDao(requireContext());
        badgeDao = new BadgeDao(requireContext());
        sessionDao = new SessionDao(requireContext());
        memoDao = new MemoDao(requireContext());
        reviewDao = new com.example.ashore.db.ReviewCardDao(requireContext());

        btnCheckin.setOnClickListener(v -> doCheckin());
        btnAddMemo.setOnClickListener(v -> showMemoDialog(null));
        btnAddReview.setOnClickListener(v -> showReviewEditDialog(null));
        stampOverlay.setOnClickListener(v -> hideStamp());

        refresh();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && checkinDao != null) {
            refresh();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (checkinDao != null) {
            refresh();
        }
    }

    private void refresh() {
        String today = DateUtil.today();
        Checkin todayCheckin = checkinDao.findByDate(today);
        Checkin latest = checkinDao.latest();

        tvStreak.setText(String.valueOf(latest == null ? 0 : latest.streakDays));

        if (todayCheckin != null) {
            btnCheckin.setEnabled(false);
            btnCheckin.setText("今天已经签过啦");
            tvCheckinHint.setText("打卡时间 " + todayCheckin.checkinTime
                    + " · " + DateUtil.checkinTypeName(todayCheckin.checkinType));
        } else {
            btnCheckin.setEnabled(true);
            btnCheckin.setText("今日签到");
            int after = StreakCalculator.next(today, latest);
            String hint = latest == null
                    ? "这是第一次，签下去就是第 1 天"
                    : "签下去就是连续第 " + after + " 天";
            String next = badgeDao.nextStreakBadge(after);
            if (next != null) {
                String[] parts = next.split("\\|");
                hint = hint + "\n下一个徽章「" + parts[0] + "」还差 " + parts[1] + " 天";
            } else {
                hint = hint + "\n连续签到的徽章已经全部拿到";
            }
            tvCheckinHint.setText(hint);
        }

        tvMonthDays.setText(String.valueOf(checkinDao.countInMonth(DateUtil.currentMonth())));
        tvBadgeCount.setText(String.valueOf(badgeDao.countOwned()));
        tvTotalDays.setText(String.valueOf(checkinDao.countAll()));

        Calendar c = Calendar.getInstance();
        int year = c.get(Calendar.YEAR);
        int month = c.get(Calendar.MONTH) + 1;
        heatmap.setData(year, month, sessionDao.minutesByDayOfMonth(year, month));

        renderReviews();
        renderMemos();
    }

    private void renderReviews() {
        llReviews.removeAllViews();
        String today = DateUtil.today();
        List<com.example.ashore.model.ReviewCard> due = reviewDao.listDue(today);
        List<com.example.ashore.model.ReviewCard> all = reviewDao.listAll();
        tvReviewBadge.setText("今日待复习 " + due.size());

        if (all.isEmpty()) {
            tvReviewEmpty.setVisibility(View.VISIBLE);
            tvReviewEmpty.setText("按 1/2/4/7/15/30 天遗忘曲线自动排期。把总忘的政治考点、英语单词或数学错题记下来。");
            return;
        }
        if (due.isEmpty()) {
            tvReviewEmpty.setVisibility(View.VISIBLE);
            com.example.ashore.model.ReviewCard next = all.get(0);
            tvReviewEmpty.setText("今日到期复习已清空（共收藏 " + all.size() + " 张卡片）。下一张到期："
                    + next.nextReviewDate + "《" + next.title + "》");
            return;
        }

        tvReviewEmpty.setVisibility(View.GONE);
        int textPrimary = requireContext().getColor(R.color.text_primary);
        int textSecondary = requireContext().getColor(R.color.text_secondary);
        int brandPrimary = requireContext().getColor(R.color.brand_primary);
        int dividerColor = requireContext().getColor(R.color.divider);

        int showCount = Math.min(due.size(), 6);
        for (int i = 0; i < showCount; i++) {
            final com.example.ashore.model.ReviewCard card = due.get(i);
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(10), 0, dp(10));

            LinearLayout left = new LinearLayout(requireContext());
            left.setOrientation(LinearLayout.VERTICAL);
            TextView tvTitle = new TextView(requireContext());
            tvTitle.setText("[" + card.subject + "] " + card.title);
            tvTitle.setTextColor(textPrimary);
            tvTitle.setTextSize(13.5f);
            TextView tvMeta = new TextView(requireContext());
            tvMeta.setText("第 " + (card.stage + 1) + " 轮复习 · 点此开始自测");
            tvMeta.setTextColor(textSecondary);
            tvMeta.setTextSize(11f);
            left.addView(tvTitle);
            left.addView(tvMeta);

            TextView tvGo = new TextView(requireContext());
            tvGo.setText("去复习");
            tvGo.setTextColor(brandPrimary);
            tvGo.setTextSize(12f);
            tvGo.setTypeface(null, android.graphics.Typeface.BOLD);
            tvGo.setBackgroundResource(R.drawable.bg_tile_green);
            tvGo.setPadding(dp(10), dp(4), dp(10), dp(4));

            row.addView(left, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tvGo);
            row.setOnClickListener(v -> showQuizDialog(card));
            row.setOnLongClickListener(v -> {
                showReviewEditDialog(card);
                return true;
            });

            llReviews.addView(row);
            if (i < showCount - 1) {
                View div = new View(requireContext());
                div.setBackgroundColor(dividerColor);
                llReviews.addView(div, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1));
            }
        }
    }

    private void showQuizDialog(com.example.ashore.model.ReviewCard card) {
        String ans = (card.answer == null || card.answer.trim().isEmpty())
                ? "（未填写背面答案，长按列表项可补充）" : card.answer;
        int nextDays = com.example.ashore.db.ReviewCardDao.INTERVALS[
                Math.min(card.stage, com.example.ashore.db.ReviewCardDao.INTERVALS.length - 1)];

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("[" + card.subject + "] " + card.title)
                .setMessage("参考答案 / 思路：\n\n" + ans)
                .setPositiveButton("记住了（" + nextDays + " 天后复查）", (d, w) -> {
                    int days = reviewDao.markRemembered(card);
                    new com.example.ashore.logic.MascotCompanion(requireContext()).earnShells(3);
                    renderReviews();
                    Toast.makeText(requireContext(),
                            "已掌握！安排在 " + days + " 天后复习（贝壳 +3）", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("忘了（明天重背）", (d, w) -> {
                    reviewDao.markForgot(card.id);
                    renderReviews();
                    Toast.makeText(requireContext(), "已重置，明天再次提醒复习", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("编辑", (d, w) -> showReviewEditDialog(card))
                .show();
    }

    private void showReviewEditDialog(@Nullable com.example.ashore.model.ReviewCard existing) {
        View view = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_review_card, null, false);
        com.google.android.material.textfield.TextInputEditText etSubject = view.findViewById(R.id.et_card_subject);
        com.google.android.material.textfield.TextInputEditText etTitle = view.findViewById(R.id.et_card_title);
        com.google.android.material.textfield.TextInputEditText etAnswer = view.findViewById(R.id.et_card_answer);

        if (existing != null) {
            etSubject.setText(existing.subject);
            etTitle.setText(existing.title);
            etAnswer.setText(existing.answer);
        } else {
            etSubject.setText("政治");
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(existing == null ? "新增艾宾浩斯复习卡" : "编辑复习卡")
                .setView(view)
                .setPositiveButton("保存", (d, w) -> {
                    String subj = etSubject.getText() == null ? "专业课" : etSubject.getText().toString().trim();
                    String title = etTitle.getText() == null ? "" : etTitle.getText().toString().trim();
                    String answer = etAnswer.getText() == null ? "" : etAnswer.getText().toString().trim();
                    if (title.isEmpty()) {
                        Toast.makeText(requireContext(), "请填写错题或考点名称", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (existing == null) {
                        reviewDao.insert(subj.isEmpty() ? "专业课" : subj, title, answer);
                    } else {
                        reviewDao.updateContent(existing.id, subj.isEmpty() ? "专业课" : subj, title, answer);
                    }
                    renderReviews();
                })
                .setNegativeButton("取消", null);
        if (existing != null) {
            builder.setNeutralButton("删除", (d, w) -> {
                reviewDao.delete(existing.id);
                renderReviews();
            });
        }
        builder.show();
    }

    private void renderMemos() {
        llMemos.removeAllViews();
        List<Memo> list = memoDao.listRecent(10);
        if (list.isEmpty()) {
            tvMemoEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvMemoEmpty.setVisibility(View.GONE);
        int textPrimary = requireContext().getColor(R.color.text_primary);
        int textHint = requireContext().getColor(R.color.text_hint);
        int dividerColor = requireContext().getColor(R.color.divider);

        for (int i = 0; i < list.size(); i++) {
            final Memo m = list.get(i);
            LinearLayout item = new LinearLayout(requireContext());
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, dp(10), 0, dp(10));

            TextView tvDate = new TextView(requireContext());
            tvDate.setText(m.date == null ? "" : m.date);
            tvDate.setTextColor(textHint);
            tvDate.setTextSize(11f);

            TextView tvContent = new TextView(requireContext());
            tvContent.setText(m.content);
            tvContent.setTextColor(textPrimary);
            tvContent.setTextSize(13.5f);
            tvContent.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(3);

            item.addView(tvDate);
            item.addView(tvContent, lp);

            item.setOnClickListener(v -> showMemoDialog(m));
            item.setOnLongClickListener(v -> {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("删除复盘记录")
                        .setMessage("确定删除这条记录吗？")
                        .setPositiveButton("删除", (d, w) -> {
                            memoDao.delete(m.id);
                            renderMemos();
                            Toast.makeText(requireContext(), "已删除", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("取消", null)
                        .show();
                return true;
            });

            llMemos.addView(item);

            if (i < list.size() - 1) {
                View div = new View(requireContext());
                div.setBackgroundColor(dividerColor);
                llMemos.addView(div, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1));
            }
        }
    }

    private void showMemoDialog(@Nullable Memo existing) {
        LinearLayout wrap = new LinearLayout(requireContext());
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        wrap.setPadding(pad, dp(10), pad, 0);

        final TextView tvDatePick = new TextView(requireContext());
        String initDate = (existing != null && existing.date != null) ? existing.date : DateUtil.today();
        tvDatePick.setText("日期：" + initDate + "（点此切换）");
        tvDatePick.setTag(initDate);
        tvDatePick.setTextColor(requireContext().getColor(R.color.brand_primary));
        tvDatePick.setTextSize(13f);
        tvDatePick.setPadding(0, dp(4), 0, dp(10));
        tvDatePick.setOnClickListener(v -> DateUtil.pickDate(
                requireContext(), (String) tvDatePick.getTag(), picked -> {
                    tvDatePick.setTag(picked);
                    tvDatePick.setText("日期：" + picked + "（点此切换）");
                }));

        final EditText et = new EditText(requireContext());
        et.setHint("写下今日复盘、错题总结或备考备忘…");
        et.setMinLines(3);
        et.setMaxLines(6);
        et.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        if (existing != null && existing.content != null) {
            et.setText(existing.content);
            et.setSelection(existing.content.length());
        }

        wrap.addView(tvDatePick);
        wrap.addView(et, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(existing == null ? "新增复盘 / 备忘" : "编辑复盘 / 备忘")
                .setView(wrap)
                .setPositiveButton("保存", (d, w) -> {
                    String text = et.getText() == null ? "" : et.getText().toString().trim();
                    if (text.isEmpty()) {
                        Toast.makeText(requireContext(), "内容不能为空", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String date = (String) tvDatePick.getTag();
                    if (existing == null) {
                        memoDao.insert(date, text);
                        new com.example.ashore.logic.MascotCompanion(requireContext()).earnShells(8);
                        Toast.makeText(requireContext(), "已保存复盘，小岸送你 +8 贝壳", Toast.LENGTH_SHORT).show();
                    } else {
                        memoDao.update(existing.id, date, text);
                    }
                    renderMemos();
                    new com.example.ashore.logic.AuthClient(requireContext()).syncStudySnapshotAsync(null);
                })
                .setNegativeButton("取消", null);
        if (existing != null) {
            builder.setNeutralButton("删除", (d, w) -> {
                memoDao.delete(existing.id);
                renderMemos();
                Toast.makeText(requireContext(), "已删除", Toast.LENGTH_SHORT).show();
            });
        }
        builder.show();
    }

    private void doCheckin() {
        String today = DateUtil.today();
        if (checkinDao.findByDate(today) != null) {
            return;
        }
        Checkin item = new Checkin();
        item.date = today;
        item.checkinTime = DateUtil.nowTime();
        item.streakDays = StreakCalculator.next(today, checkinDao.latest());
        item.checkinType = DateUtil.checkinType();

        if (checkinDao.insert(item)) {
            new com.example.ashore.logic.MascotCompanion(requireContext()).earnShells(15);
            new com.example.ashore.logic.DogCompanionManager(requireContext()).onCheckinSuccess(item.streakDays, null);
            String badge = badgeDao.unlockByStreak(item.streakDays);
            refresh();
            playStamp();
            new com.example.ashore.logic.AuthClient(requireContext()).syncStudySnapshotAsync(null);
            if (badge != null) {
                Toast.makeText(requireContext(), "解锁徽章：" + badge + "（贝壳 +15）", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(requireContext(), "签到成功，连续第 " + item.streakDays + " 天 · 贝壳 +15",
                        Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** 印章盖下：从大到小回弹 + 轻微旋转回正 + 淡入，停 0.7 秒后淡出 */
    private void playStamp() {
        stampOverlay.setAlpha(1f);
        stampOverlay.setVisibility(View.VISIBLE);

        tvStamp.setScaleX(1.9f);
        tvStamp.setScaleY(1.9f);
        tvStamp.setAlpha(0f);
        tvStamp.setRotation(-32f);

        tvStamp.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .rotation(-16f)
                .setDuration(320L)
                .start();

        tvStamp.postDelayed(() -> stampOverlay.animate()
                .alpha(0f)
                .setDuration(260L)
                .withEndAction(this::hideStamp)
                .start(), 720L);
    }

    private void hideStamp() {
        stampOverlay.setVisibility(View.GONE);
        stampOverlay.setAlpha(1f);
    }

    private int dp(int v) {
        return Math.round(v * requireContext().getResources().getDisplayMetrics().density);
    }
}

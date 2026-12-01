package com.example.ashore.ui.stats;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.ashore.R;
import com.example.ashore.db.CheckinDao;
import com.example.ashore.db.MetricDao;
import com.example.ashore.db.MockExamDao;
import com.example.ashore.db.SessionDao;
import com.example.ashore.db.UserDao;
import com.example.ashore.model.Checkin;
import com.example.ashore.model.MockExam;
import com.example.ashore.model.Session;
import com.example.ashore.model.User;
import com.example.ashore.util.DateUtil;
import com.example.ashore.widget.BarChartView;
import com.example.ashore.widget.MoodStripView;
import com.example.ashore.widget.PieChartView;
import com.example.ashore.widget.ScoreTrendView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/**
 * 统计页：近 7 日柱状图 + 四科占比饼图 + 心情条 + 模考成绩趋势追踪 + 本月概览。
 * 所有图表均为 Canvas 自绘，不依赖第三方图表库。
 */
public class StatsFragment extends Fragment {

    private static final String[] WEEK = {"一", "二", "三", "四", "五", "六", "日"};

    private BarChartView barChart;
    private PieChartView pieChart;
    private MoodStripView moodStrip;
    private ScoreTrendView scoreTrend;
    private TextView tvMonthTotal;
    private TextView tvAvgDaily;
    private TextView tvBestDay;
    private TextView tvMonthReport;
    private TextView tvMockSummary;
    private LinearLayout llMockList;
    private MaterialButton btnAddMock;

    private SessionDao sessionDao;
    private CheckinDao checkinDao;
    private UserDao userDao;
    private MetricDao metricDao;
    private MockExamDao mockExamDao;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_stats, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        barChart = view.findViewById(R.id.bar_chart);
        pieChart = view.findViewById(R.id.pie_chart);
        moodStrip = view.findViewById(R.id.mood_strip);
        scoreTrend = view.findViewById(R.id.score_trend);
        tvMonthTotal = view.findViewById(R.id.tv_month_total);
        tvAvgDaily = view.findViewById(R.id.tv_avg_daily);
        tvBestDay = view.findViewById(R.id.tv_best_day);
        tvMonthReport = view.findViewById(R.id.tv_month_report);
        tvMockSummary = view.findViewById(R.id.tv_mock_summary);
        llMockList = view.findViewById(R.id.ll_mock_list);
        btnAddMock = view.findViewById(R.id.btn_add_mock);

        sessionDao = new SessionDao(requireContext());
        checkinDao = new CheckinDao(requireContext());
        userDao = new UserDao(requireContext());
        metricDao = new MetricDao(requireContext());
        mockExamDao = new MockExamDao(requireContext());

        btnAddMock.setOnClickListener(v -> showMockDialog(null));
        refresh();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && sessionDao != null) {
            refresh();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (sessionDao != null) {
            refresh();
        }
    }

    private void refresh() {
        // 近 7 日柱状图
        int[] week = sessionDao.lastDaysMinutes(7, Session.TYPE_FOCUS);
        String[] labels = new String[7];
        for (int i = 0; i < 7; i++) {
            labels[i] = weekdayOf(DateUtil.dateBefore(6 - i));
        }
        barChart.setData(labels, week);

        // 四科占比饼图
        LinkedHashMap<String, Integer> map = sessionDao.focusMinutesBySubject(30);
        String[] names = new String[map.size()];
        int[] values = new int[map.size()];
        int index = 0;
        for (String key : map.keySet()) {
            names[index] = key;
            values[index] = map.get(key);
            index++;
        }
        pieChart.setData(names, values);

        // 本月概览
        Calendar c = Calendar.getInstance();
        int[] days = sessionDao.minutesByDayOfMonth(
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1);
        int total = 0;
        int best = 0;
        for (int m : days) {
            total += m;
            if (m > best) {
                best = m;
            }
        }
        int elapsed = c.get(Calendar.DAY_OF_MONTH);
        tvMonthTotal.setText(String.valueOf(total));
        tvAvgDaily.setText(String.valueOf(elapsed > 0 ? total / elapsed : 0));
        tvBestDay.setText(String.valueOf(best));

        int[] moods = new int[7];
        String[] moodLabels = new String[7];
        for (int i = 0; i < 7; i++) {
            String d = DateUtil.dateBefore(6 - i);
            moods[i] = metricDao.get(d, MetricDao.TYPE_MOOD);
            moodLabels[i] = weekdayOf(d);
        }
        moodStrip.setMoods(moods, moodLabels);

        refreshMockExams();
        buildMonthReport(total, elapsed);
    }

    private void refreshMockExams() {
        User user = userDao.get();
        int targetScore = user == null ? 0 : user.targetScore;

        List<MockExam> asc = mockExamDao.listRecentAsc(8);
        String[] trendLabels = new String[asc.size()];
        int[] trendScores = new int[asc.size()];
        for (int i = 0; i < asc.size(); i++) {
            MockExam e = asc.get(i);
            trendLabels[i] = (e.date != null && e.date.length() >= 10)
                    ? e.date.substring(5, 10) : String.valueOf(i + 1);
            trendScores[i] = e.total;
        }
        scoreTrend.setData(trendLabels, trendScores, targetScore);

        List<MockExam> allDesc = mockExamDao.listAllDesc();
        llMockList.removeAllViews();
        if (allDesc.isEmpty()) {
            tvMockSummary.setText(targetScore > 0
                    ? "目标总分 " + targetScore + " 分 · 暂无模考记录"
                    : "记录历次真题/模考分数，直观对比目标线");
            return;
        }

        int latestTotal = allDesc.get(0).total;
        int bestTotal = 0;
        for (MockExam e : allDesc) {
            if (e.total > bestTotal) {
                bestTotal = e.total;
            }
        }
        StringBuilder sum = new StringBuilder();
        sum.append("共 ").append(allDesc.size()).append(" 次 · 最近 ").append(latestTotal)
                .append(" 分 · 最高 ").append(bestTotal).append(" 分");
        if (targetScore > 0) {
            int diff = latestTotal - targetScore;
            sum.append(diff >= 0
                    ? "（已超目标 +" + diff + "）"
                    : "（距目标差 " + (-diff) + " 分）");
        }
        tvMockSummary.setText(sum.toString());

        int textPrimary = requireContext().getColor(R.color.text_primary);
        int textSecondary = requireContext().getColor(R.color.text_secondary);
        int brandPrimary = requireContext().getColor(R.color.brand_primary);
        int accent = requireContext().getColor(R.color.brand_accent);
        int dividerColor = requireContext().getColor(R.color.divider);

        int showCount = Math.min(allDesc.size(), 6);
        for (int i = 0; i < showCount; i++) {
            final MockExam e = allDesc.get(i);
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(9), 0, dp(9));

            LinearLayout left = new LinearLayout(requireContext());
            left.setOrientation(LinearLayout.VERTICAL);

            TextView tvTitle = new TextView(requireContext());
            tvTitle.setText(e.examName + " · " + e.date);
            tvTitle.setTextColor(textPrimary);
            tvTitle.setTextSize(13.5f);

            TextView tvDetail = new TextView(requireContext());
            String detail = "政" + e.politics + " / 英" + e.english
                    + " / 数" + e.math + " / 专" + e.major;
            if (e.note != null && !e.note.isEmpty()) {
                detail = detail + " · " + e.note;
            }
            tvDetail.setText(detail);
            tvDetail.setTextColor(textSecondary);
            tvDetail.setTextSize(11.5f);
            left.addView(tvTitle);
            left.addView(tvDetail);

            TextView tvScore = new TextView(requireContext());
            tvScore.setText(e.total + " 分");
            tvScore.setTextColor((targetScore > 0 && e.total >= targetScore) ? brandPrimary : accent);
            tvScore.setTextSize(15f);
            tvScore.setTypeface(null, android.graphics.Typeface.BOLD);
            tvScore.setGravity(android.view.Gravity.CENTER_VERTICAL);

            row.addView(left, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tvScore);

            row.setOnClickListener(v -> showMockDialog(e));
            row.setOnLongClickListener(v -> {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("删除模考记录")
                        .setMessage("确定删除「" + e.examName + "」吗？")
                        .setPositiveButton("删除", (d, w) -> {
                            mockExamDao.delete(e.id);
                            refreshMockExams();
                            Toast.makeText(requireContext(), "已删除", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("取消", null)
                        .show();
                return true;
            });

            llMockList.addView(row);
            if (i < showCount - 1) {
                View div = new View(requireContext());
                div.setBackgroundColor(dividerColor);
                llMockList.addView(div, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1));
            }
        }
    }

    private void showMockDialog(@Nullable MockExam existing) {
        View content = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_mock_exam, null, false);
        TextInputEditText etName = content.findViewById(R.id.et_exam_name);
        TextInputEditText etDate = content.findViewById(R.id.et_mock_date);
        TextInputEditText etPol = content.findViewById(R.id.et_score_politics);
        TextInputEditText etEng = content.findViewById(R.id.et_score_english);
        TextInputEditText etMath = content.findViewById(R.id.et_score_math);
        TextInputEditText etMajor = content.findViewById(R.id.et_score_major);
        TextInputEditText etNote = content.findViewById(R.id.et_mock_note);

        if (existing != null) {
            etName.setText(existing.examName);
            etDate.setText(existing.date);
            etPol.setText(String.valueOf(existing.politics));
            etEng.setText(String.valueOf(existing.english));
            etMath.setText(String.valueOf(existing.math));
            etMajor.setText(String.valueOf(existing.major));
            etNote.setText(existing.note);
        } else {
            etDate.setText(DateUtil.today());
        }

        etDate.setOnClickListener(v -> DateUtil.pickDate(
                requireContext(), textOf(etDate), etDate::setText));

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(existing == null ? "记录一次模考成绩" : "编辑模考成绩")
                .setView(content)
                .setPositiveButton("保存", (d, w) -> {
                    String name = textOf(etName);
                    if (name.isEmpty()) {
                        name = "全真模考";
                    }
                    String date = textOf(etDate);
                    if (date.isEmpty()) {
                        date = DateUtil.today();
                    }
                    int pol = parseInt(textOf(etPol));
                    int eng = parseInt(textOf(etEng));
                    int math = parseInt(textOf(etMath));
                    int major = parseInt(textOf(etMajor));
                    int total = pol + eng + math + major;
                    if (total <= 0) {
                        Toast.makeText(requireContext(), "请至少填写一科分数", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    MockExam m = existing == null ? new MockExam() : existing;
                    m.examName = name;
                    m.date = date;
                    m.politics = pol;
                    m.english = eng;
                    m.math = math;
                    m.major = major;
                    m.total = total;
                    m.note = textOf(etNote);
                    if (existing == null) {
                        mockExamDao.insert(m);
                    } else {
                        mockExamDao.update(m);
                    }
                    refreshMockExams();
                    new com.example.ashore.logic.AuthClient(requireContext()).syncStudySnapshotAsync(null);
                    Toast.makeText(requireContext(), "已保存（总分 " + total + "）", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null);
        if (existing != null) {
            builder.setNeutralButton("删除", (d, w) -> {
                mockExamDao.delete(existing.id);
                refreshMockExams();
            });
        }
        builder.show();
    }

    /** 自动生成一段本月小结，比单纯堆数字更像一个「报告」 */
    private void buildMonthReport(int totalMinutes, int elapsedDays) {
        int monthCheckins = checkinDao.countInMonth(DateUtil.currentMonth());
        Checkin latest = checkinDao.latest();
        int streak = latest == null ? 0 : latest.streakDays;
        User user = userDao.get();
        int leftDays = user == null ? 0 : DateUtil.daysBetween(DateUtil.today(), user.examDate);

        StringBuilder sb = new StringBuilder();
        sb.append("本月你已经专注 ").append(totalMinutes).append(" 分钟，")
                .append("签到 ").append(monthCheckins).append(" 天");
        if (streak > 0) {
            sb.append("，连续打卡 ").append(streak).append(" 天");
        }
        sb.append("。");

        if (elapsedDays > 0) {
            int avg = totalMinutes / elapsedDays;
            sb.append("\n日均 ").append(avg).append(" 分钟");
            if (avg < 60) {
                sb.append("，离「像样的复习」还差一点，先把每天的第一小时坐稳。");
            } else if (avg < 180) {
                sb.append("，节奏已经起来了，别断。");
            } else {
                sb.append("，这个强度撑到考前，结果不会差。");
            }
        }

        if (leftDays > 0) {
            sb.append("\n距考试还有 ").append(leftDays).append(" 天。");
        } else if (user != null) {
            sb.append("\n考试日期已过，记得去「我的」更新。");
        }
        tvMonthReport.setText(sb.toString());
    }

    private String weekdayOf(String date) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
            Calendar c = Calendar.getInstance();
            c.setTime(f.parse(date));
            int dow = c.get(Calendar.DAY_OF_WEEK);
            // Calendar: 周日 = 1 -> WEEK[6]
            return WEEK[(dow + 5) % 7];
        } catch (Exception e) {
            return "";
        }
    }

    private String textOf(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private int parseInt(String s) {
        try {
            return Math.max(0, Integer.parseInt(s));
        } catch (Exception e) {
            return 0;
        }
    }

    private int dp(int v) {
        return Math.round(v * requireContext().getResources().getDisplayMetrics().density);
    }
}

package com.example.ashore.ui.home;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.ashore.R;
import com.example.ashore.db.CheckinDao;
import com.example.ashore.db.MetricDao;
import com.example.ashore.db.QuoteDao;
import com.example.ashore.db.SessionDao;
import com.example.ashore.db.TaskDao;
import com.example.ashore.db.UserDao;
import com.example.ashore.logic.MascotStateMachine;
import com.example.ashore.logic.QuotePicker;
import com.example.ashore.model.Checkin;
import com.example.ashore.model.Quote;
import com.example.ashore.model.Session;
import com.example.ashore.model.Task;
import com.example.ashore.model.User;
import com.example.ashore.util.DateUtil;
import com.example.ashore.widget.BarChartView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 首页：倒计时主视觉 + 小岸 + 打卡机 + 今日状态 + 今日任务 + 本周专注 + 每日一句。
 */
public class HomeFragment extends Fragment {

    private static final String[] WEEK = {"一", "二", "三", "四", "五", "六", "日"};

    private TextView tvDaysLeft;
    private TextView tvExamHint;
    private TextView tvMascotText;
    private TextView tvMascotMeta;
    private TextView tvMascotEquip;
    private TextView btnMascotRoom;
    private com.example.ashore.logic.MascotCompanion companion;
    private com.example.ashore.logic.DogCompanionManager dogManager;
    private com.example.ashore.logic.DogSpeakerBridge dogSpeaker;
    private TextView tvHomeDogStatus;
    private TextView tvHomeDogBrief;
    private TextView tvHomeDogFeedback;
    private EditText etHomeDogCmd;
    private int currentMascotState = MascotStateMachine.STATE_NORMAL;
    private int lastSyncedDogState = -1;
    private int currentStreakDays = 0;
    private TextView tvWorkState;
    private TextView tvWorkClock;
    private TextView tvMFocus;
    private TextView tvMStreak;
    private TextView tvMCoffee;
    private TextView tvMWater;
    private TextView tvMStand;
    private TextView tvMTodayWork;
    private TextView tvQuoteCn;
    private TextView tvQuoteEn;
    private TextView tvQuoteAuthor;
    private TextView tvGoalHint;
    private TextView tvTaskSummary;
    private TextView tvTaskEmpty;
    private TextView tvWeekTotal;
    private LinearLayout llTasks;
    private LinearLayout llBooks;
    private TextView tvBookEmpty;
    private com.example.ashore.db.StudyBookDao studyBookDao;
    private ImageView ivMascot;
    private MaterialButton btnWork;
    private MaterialButton btnCoffee;
    private MaterialButton btnWater;
    private MaterialButton btnStand;
    private LinearProgressIndicator progressGoal;
    private BarChartView weekChart;
    private TextView tvMoodState;
    private com.google.android.material.chip.Chip chipMoodGood;
    private com.google.android.material.chip.Chip chipMoodOk;
    private com.google.android.material.chip.Chip chipMoodBad;

    private UserDao userDao;
    private CheckinDao checkinDao;
    private SessionDao sessionDao;
    private MetricDao metricDao;
    private QuoteDao quoteDao;
    private TaskDao taskDao;

    private android.animation.ObjectAnimator breathing;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long activeSessionId = -1L;
    private String activeStartTime;

    private static final String[] MASCOT_LINES = {
            "别看我，看书去。",
            "今天不用很厉害，只要开始就行。",
            "你已经比昨天多走了一步。",
            "累了就趴一会儿，我不催。",
            "这一页看完，我们就歇。",
            "岸不会跑，慢慢来。",
            "不用跟别人比，跟他比你会累死，跟昨天的你比就行。",
            "我知道你昨天没睡好。今天少做一点也算数。",
            "手机扣在桌上吧，我帮你看着时间。",
            "你现在的每一页，都是以后复试时能说出来的话。",
            "错题不是敌人，是来告诉你哪里还没通。",
            "今天想逃就逃半小时，但半小时后回来。",
            "别把一周的量堆到一天，身体会记仇。",
            "你已经坐在书桌前了，这已经赢过很多人。"
    };

    private static final String PREF_GOAL = "daily_goal_min";
    private int goalMinutes = 480;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (activeSessionId > 0 && activeStartTime != null && tvWorkClock != null) {
                long elapsed = System.currentTimeMillis() - parseMillis(activeStartTime);
                tvWorkClock.setText(DateUtil.formatClock(elapsed));
                handler.postDelayed(this, 1000L);
            }
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvDaysLeft = view.findViewById(R.id.tv_days_left);
        tvExamHint = view.findViewById(R.id.tv_exam_hint);
        tvMascotText = view.findViewById(R.id.tv_mascot_text);
        tvMascotMeta = view.findViewById(R.id.tv_mascot_meta);
        tvMascotEquip = view.findViewById(R.id.tv_mascot_equip);
        btnMascotRoom = view.findViewById(R.id.btn_mascot_room);
        tvWorkState = view.findViewById(R.id.tv_work_state);
        tvWorkClock = view.findViewById(R.id.tv_work_clock);
        tvMFocus = view.findViewById(R.id.tv_m_focus);
        tvMStreak = view.findViewById(R.id.tv_m_streak);
        tvMCoffee = view.findViewById(R.id.tv_m_coffee);
        tvMWater = view.findViewById(R.id.tv_m_water);
        tvMStand = view.findViewById(R.id.tv_m_stand);
        tvMTodayWork = view.findViewById(R.id.tv_m_today_work);
        tvQuoteCn = view.findViewById(R.id.tv_quote_cn);
        tvQuoteEn = view.findViewById(R.id.tv_quote_en);
        tvQuoteAuthor = view.findViewById(R.id.tv_quote_author);
        tvGoalHint = view.findViewById(R.id.tv_goal_hint);
        tvTaskSummary = view.findViewById(R.id.tv_task_summary);
        tvTaskEmpty = view.findViewById(R.id.tv_task_empty);
        tvWeekTotal = view.findViewById(R.id.tv_week_total);
        llTasks = view.findViewById(R.id.ll_tasks);
        llBooks = view.findViewById(R.id.ll_books);
        tvBookEmpty = view.findViewById(R.id.tv_book_empty);
        ivMascot = view.findViewById(R.id.iv_mascot);
        btnWork = view.findViewById(R.id.btn_work);
        btnCoffee = view.findViewById(R.id.btn_coffee);
        btnWater = view.findViewById(R.id.btn_water);
        btnStand = view.findViewById(R.id.btn_stand);
        progressGoal = view.findViewById(R.id.progress_goal);
        weekChart = view.findViewById(R.id.week_chart);
        tvMoodState = view.findViewById(R.id.tv_mood_state);
        chipMoodGood = view.findViewById(R.id.chip_mood_good);
        chipMoodOk = view.findViewById(R.id.chip_mood_ok);
        chipMoodBad = view.findViewById(R.id.chip_mood_bad);
        MaterialButton btnAddTask = view.findViewById(R.id.btn_add_task);

        userDao = new UserDao(requireContext());
        checkinDao = new CheckinDao(requireContext());
        sessionDao = new SessionDao(requireContext());
        metricDao = new MetricDao(requireContext());
        quoteDao = new QuoteDao(requireContext());
        taskDao = new TaskDao(requireContext());
        studyBookDao = new com.example.ashore.db.StudyBookDao(requireContext());
        companion = new com.example.ashore.logic.MascotCompanion(requireContext());
        dogManager = new com.example.ashore.logic.DogCompanionManager(requireContext());
        dogSpeaker = new com.example.ashore.logic.DogSpeakerBridge(requireContext());

        tvHomeDogStatus = view.findViewById(R.id.tv_home_dog_status);
        tvHomeDogBrief = view.findViewById(R.id.tv_home_dog_brief);
        tvHomeDogFeedback = view.findViewById(R.id.tv_home_dog_feedback);
        etHomeDogCmd = view.findViewById(R.id.et_home_dog_cmd);

        setupDogQuickCommands(view.findViewById(R.id.ll_dog_quick_cmds));
        View btnExec = view.findViewById(R.id.btn_home_dog_exec);
        if (btnExec != null) {
            btnExec.setOnClickListener(v -> executeHomeDogCommand());
        }
        if (etHomeDogCmd != null) {
            etHomeDogCmd.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                    executeHomeDogCommand();
                    return true;
                }
                return false;
            });
        }
        View btnAskAi = view.findViewById(R.id.btn_home_ask_ai);
        if (btnAskAi != null) {
            btnAskAi.setOnClickListener(v -> openAiAssistant());
        }
        View btnDogHub = view.findViewById(R.id.btn_home_dog_hub);
        if (btnDogHub != null) {
            btnDogHub.setOnClickListener(v -> startActivity(new android.content.Intent(
                    requireContext(), com.example.ashore.ui.dog.DogLinkActivity.class)));
        }
        if (tvHomeDogStatus != null) {
            tvHomeDogStatus.setOnClickListener(v -> startActivity(new android.content.Intent(
                    requireContext(), com.example.ashore.ui.dog.DogLinkActivity.class)));
        }

        btnWork.setOnClickListener(v -> toggleWork());
        btnCoffee.setOnClickListener(v -> addMetric(MetricDao.TYPE_COFFEE, 1, "咖啡 +1"));
        btnWater.setOnClickListener(v -> addMetric(MetricDao.TYPE_WATER, 250, "饮水 +250ml"));
        btnStand.setOnClickListener(v -> addMetric(MetricDao.TYPE_STAND, 1, "起身 +1"));
        btnAddTask.setOnClickListener(v -> showAddTaskDialog());
        view.findViewById(R.id.btn_add_book).setOnClickListener(v -> showBookDialog(null));
        ivMascot.setOnClickListener(v -> triggerPatDog());
        view.findViewById(R.id.card_vocab_arena).setOnClickListener(v ->
                startActivity(new android.content.Intent(requireContext(),
                        com.example.ashore.ui.tools.VocabArenaActivity.class)));
        view.findViewById(R.id.card_kaoyan_toolbox).setOnClickListener(v ->
                startActivity(new android.content.Intent(requireContext(),
                        com.example.ashore.ui.tools.KaoyanToolboxActivity.class)));
        btnMascotRoom.setOnClickListener(v -> showMascotRoomDialog());
        tvMascotText.setOnClickListener(v -> openAiAssistant());
        // 整张打卡机卡片都可点，避免只能点中那行小字
        tvGoalHint.setOnClickListener(v -> showGoalDialog());
        view.findViewById(R.id.card_clock).setOnClickListener(v -> showGoalDialog());
        chipMoodGood.setOnClickListener(v -> setMood(1));
        chipMoodOk.setOnClickListener(v -> setMood(2));
        chipMoodBad.setOnClickListener(v -> setMood(3));

        goalMinutes = requireContext()
                .getSharedPreferences("ashore", android.content.Context.MODE_PRIVATE)
                .getInt(PREF_GOAL, 480);

        weekChart.setShowValues(false);
        startBreathing();
        refresh();
    }

    /** 心情打卡：1 还行/开心 / 2 一般 / 3 有点难 —— 点完小狗立刻摇尾巴或安慰反馈 */
    private void setMood(int level) {
        metricDao.set(DateUtil.today(), MetricDao.TYPE_MOOD, level);
        refresh();
        String[] names = {"", "开心/还行", "一般", "有点难"};
        if (dogManager != null) {
            String reply = dogManager.onMoodSelected(level, (ok, msg) -> {
                if (isAdded() && tvHomeDogFeedback != null) {
                    tvHomeDogFeedback.setText("🐾 " + msg);
                }
            });
            String animKey = level == 1 ? "wag_tail" : (level == 3 ? "wiggle" : "sit");
            animateDogAction(animKey);
            tvMascotText.setText(reply);
            if (dogSpeaker != null) {
                dogSpeaker.speak(reply, st -> {
                    if (isAdded() && tvHomeDogFeedback != null) {
                        tvHomeDogFeedback.setText("🐾 心情反馈：" + names[level] + " · " + st);
                    }
                });
            }
        }
        Toast.makeText(requireContext(), "已记录心情「" + names[level] + "」，小岸已同步反应！", Toast.LENGTH_SHORT).show();
    }

    /** 今日目标可调，存 SharedPreferences */
    private void showGoalDialog() {
        View content = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_goal, null, false);
        final com.google.android.material.textfield.TextInputLayout til =
                content.findViewById(R.id.til_goal);
        final com.google.android.material.textfield.TextInputEditText et =
                content.findViewById(R.id.et_goal);
        et.setText(String.valueOf(goalMinutes));
        et.setSelection(et.getText() == null ? 0 : et.getText().length());

        final AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("设置今日工作目标")
                .setView(content)
                .setPositiveButton("保存", null)
                .setNegativeButton("取消", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String raw = et.getText() == null ? "" : et.getText().toString().trim();
                    if (raw.isEmpty()) {
                        til.setError("填一个数字");
                        return;
                    }
                    int value;
                    try {
                        value = Integer.parseInt(raw);
                    } catch (Exception e) {
                        til.setError("只能是数字");
                        return;
                    }
                    if (value < 30 || value > 960) {
                        til.setError("请填 30 到 960 之间");
                        return;
                    }
                    goalMinutes = value;
                    requireContext().getSharedPreferences("ashore",
                                    android.content.Context.MODE_PRIVATE)
                            .edit().putInt(PREF_GOAL, value).apply();
                    dialog.dismiss();
                    refresh();
                }));
        dialog.show();
    }

    /** 供外部（如引导弹窗保存后）主动刷新首页 */
    public void reload() {
        if (userDao != null) {
            refresh();
        }
    }

    /** 切到其他 Tab 时暂停呼吸动画，切回时恢复并刷新最新数据 */
    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) {
            if (breathing != null) {
                breathing.pause();
            }
        } else {
            if (breathing != null && breathing.isPaused()) {
                breathing.resume();
            }
            if (userDao != null) {
                refresh();
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (userDao != null) {
            refresh();
        }
    }

    @Override
    public void onDestroyView() {
        handler.removeCallbacks(ticker);
        if (breathing != null) {
            breathing.cancel();
            breathing = null;
        }
        if (dogSpeaker != null) {
            dogSpeaker.release();
            dogSpeaker = null;
        }
        super.onDestroyView();
    }

    // ------------------------------------------------------------------ 刷新

    private void refresh() {
        String today = DateUtil.today();
        View rootView = getView();
        if (rootView != null) {
            TextView tvTbSub = rootView.findViewById(R.id.tv_toolbox_sub);
            if (tvTbSub != null) {
                tvTbSub.setText(com.example.ashore.ui.tools.KaoyanToolboxActivity.getSavedTrackLabel(requireContext()));
            }
            com.example.ashore.logic.VocabRepository vocabRepo =
                    new com.example.ashore.logic.VocabRepository(requireContext());
            int dueWords = vocabRepo.getDueCount();
            int wrongWords = vocabRepo.getWrongWords().size();
            int masteredWords = vocabRepo.getMasteredCount();
            int totalWords = vocabRepo.getTotalWordCount();
            int todayLearned = vocabRepo.getTodayLearnedCount();

            TextView tvVocabSub = rootView.findViewById(R.id.tv_vocab_arena_sub);
            if (tvVocabSub != null) {
                tvVocabSub.setText("已掌握 " + masteredWords + " / " + totalWords
                        + " 词 · 到期 " + dueWords + " · 错词 " + wrongWords + " 词");
            }

            View cardFirst = rootView.findViewById(R.id.card_first_action);
            TextView tvFirstTitle = rootView.findViewById(R.id.tv_first_action_title);
            TextView tvFirstSub = rootView.findViewById(R.id.tv_first_action_sub);
            TextView btnFirstGo = rootView.findViewById(R.id.btn_first_action_go);
            if (cardFirst != null && tvFirstTitle != null && tvFirstSub != null && btnFirstGo != null) {
                View.OnClickListener firstActionClick;
                if (dueWords > 0) {
                    tvFirstTitle.setText("今日第一件事：先复习 " + dueWords + " 个到期考研词");
                    tvFirstSub.setText("艾宾浩斯遗忘临界点优先清零，错词池现有 " + wrongWords + " 词");
                    btnFirstGo.setText("去复习 →");
                    firstActionClick = v -> {
                        android.content.Intent it = new android.content.Intent(requireContext(),
                                com.example.ashore.ui.tools.VocabArenaActivity.class);
                        it.putExtra(com.example.ashore.ui.tools.VocabArenaActivity.EXTRA_AUTO_START, "review");
                        startActivity(it);
                    };
                } else if (todayLearned < 20) {
                    tvFirstTitle.setText("今日第一件事：完成今日 20 个考研核心词");
                    tvFirstSub.setText("今日已背 " + todayLearned + " 词 · 5 大分册共 " + totalWords + " 真题词");
                    btnFirstGo.setText("学新词 →");
                    firstActionClick = v -> {
                        android.content.Intent it = new android.content.Intent(requireContext(),
                                com.example.ashore.ui.tools.VocabArenaActivity.class);
                        it.putExtra(com.example.ashore.ui.tools.VocabArenaActivity.EXTRA_AUTO_START, "learn");
                        startActivity(it);
                    };
                } else {
                    tvFirstTitle.setText("今日核心词已达标！开启 25 分钟沉浸专注");
                    tvFirstSub.setText("今日已背 " + todayLearned + " 词 · 保持节奏，冲刺专业课与数学");
                    btnFirstGo.setText("去专注 →");
                    firstActionClick = v -> {
                        com.google.android.material.bottomnavigation.BottomNavigationView nav =
                                requireActivity().findViewById(R.id.bottom_nav);
                        if (nav != null) nav.setSelectedItemId(R.id.tab_focus);
                    };
                }
                cardFirst.setOnClickListener(firstActionClick);
                btnFirstGo.setOnClickListener(firstActionClick);
            }
        }

        // 倒计时（与考试日期单源同步，自动推算 2028 考研初试等届数）
        User user = userDao.get();
        TextView tvExamLabel = rootView != null ? rootView.findViewById(R.id.tv_exam_label) : null;
        if (user != null) {
            if (tvExamLabel != null) {
                tvExamLabel.setText(DateUtil.examLabelForDate(user.examDate));
            }
            int left = DateUtil.daysBetween(today, user.examDate);
            tvDaysLeft.setText(String.valueOf(Math.max(left, 0)));
            String school = isEmpty(user.targetSchool) ? "目标院校待填写" : user.targetSchool;
            tvExamHint.setText(school + " · " + user.examDate);
        } else {
            if (tvExamLabel != null) {
                tvExamLabel.setText(DateUtil.examLabelForDate(DateUtil.DEFAULT_EXAM_DATE));
            }
            tvDaysLeft.setText("--");
            tvExamHint.setText("目标信息待完善");
        }

        // 今日数据
        int focusMin = sessionDao.sumMinutes(today, Session.TYPE_FOCUS);
        int workSec = sessionDao.sumSeconds(today, Session.TYPE_WORK);
        int workMin = Math.round(workSec / 60f);
        Checkin checkin = checkinDao.findByDate(today);
        int streak = checkin == null ? 0 : checkin.streakDays;
        int coffee = metricDao.get(today, MetricDao.TYPE_COFFEE);
        int water = metricDao.get(today, MetricDao.TYPE_WATER);
        int stand = metricDao.get(today, MetricDao.TYPE_STAND);

        tvMFocus.setText(String.valueOf(focusMin));
        tvMStreak.setText(String.valueOf(streak));
        tvMCoffee.setText(String.valueOf(coffee));
        tvMWater.setText(String.valueOf(water));
        tvMStand.setText(String.valueOf(stand));
        tvMTodayWork.setText(String.valueOf(workMin));

        int safeGoal = Math.max(30, goalMinutes);
        int goalPercent = Math.min(100, workMin * 100 / safeGoal);
        progressGoal.setProgressCompat(goalPercent, true);
        String goalText = safeGoal % 60 == 0
                ? (safeGoal / 60) + " 小时"
                : safeGoal + " 分钟";
        tvGoalHint.setText("今日目标 " + goalText + " · 已完成 " + goalPercent
                + "%（" + workMin + " 分钟）· 点此调整");

        // 心情
        int mood = metricDao.get(today, MetricDao.TYPE_MOOD);
        chipMoodGood.setChecked(mood == 1);
        chipMoodOk.setChecked(mood == 2);
        chipMoodBad.setChecked(mood == 3);
        tvMoodState.setText(mood == 0 ? "还没记录" : "已记录");

        // 小岸（状态机 + 场景化主动互动 + 贝壳等级与装扮）
        int idle = sessionDao.idleMinutes(today);
        int state = MascotStateMachine.state(focusMin, streak, coffee, idle);
        currentMascotState = state;
        currentStreakDays = streak;
        ivMascot.setImageResource(MascotStateMachine.drawableOf(state));

        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String contextual = com.example.ashore.logic.MascotCompanion.contextualLine(
                hour, mood, focusMin, checkin != null, streak);
        tvMascotText.setText(contextual != null
                ? contextual
                : MascotStateMachine.textOf(state, streak));
        updateMascotMeta();
        if (dogManager != null) {
            if (tvHomeDogStatus != null) {
                tvHomeDogStatus.setText(dogManager.getConnectionBadge());
            }
            if (tvHomeDogBrief != null) {
                com.example.ashore.logic.DogCompanionManager.StudyBriefing b = dogManager.buildStudyBriefing();
                tvHomeDogBrief.setText(b.compactBadge);
            }
            if (lastSyncedDogState != -1 && lastSyncedDogState != state) {
                dogManager.onMascotStateSync(state, null);
            }
            lastSyncedDogState = state;
        }

        // 每日一句
        String category = QuotePicker.categoryFor(focusMin, streak, coffee);
        Quote quote = QuotePicker.pick(quoteDao.all(), today, category);
        if (quote != null) {
            tvQuoteCn.setText(quote.cnText);
            tvQuoteEn.setText(quote.enText);
            if (isEmpty(quote.author)) {
                tvQuoteAuthor.setVisibility(View.GONE);
            } else {
                tvQuoteAuthor.setVisibility(View.VISIBLE);
                tvQuoteAuthor.setText("—— " + quote.author);
            }
        }

        // 任务、书单进度与周图
        renderTasks(today);
        renderBooks();
        renderWeekChart();

        // 打卡机
        Session open = sessionDao.findOpen(Session.TYPE_WORK, today);
        if (open != null) {
            activeSessionId = open.id;
            activeStartTime = open.startTime;
            btnWork.setText("结束上班");
            tvWorkState.setText("工作中");
            startTicker();
        } else {
            activeSessionId = -1L;
            activeStartTime = null;
            stopTicker();
            btnWork.setText("开始上班");
            if (workSec > 0) {
                tvWorkState.setText("今日已工作 " + workMin + " 分钟");
                tvWorkClock.setText(DateUtil.formatClock(workSec * 1000L));
            } else {
                tvWorkState.setText("空闲中");
                tvWorkClock.setText("00:00:00");
            }
        }
    }

    private void renderWeekChart() {
        int[] week = sessionDao.lastDaysMinutes(7, Session.TYPE_FOCUS);
        String[] labels = new String[7];
        for (int i = 0; i < 7; i++) {
            labels[i] = weekdayOf(DateUtil.dateBefore(6 - i));
        }
        weekChart.setData(labels, week);
        int sum = 0;
        for (int v : week) {
            sum += v;
        }
        tvWeekTotal.setText("合计 " + sum + " 分钟");
    }

    private void renderTasks(String today) {
        List<Task> tasks = taskDao.listByDate(today);
        llTasks.removeAllViews();
        int done = 0;
        for (final Task t : tasks) {
            View row = LayoutInflater.from(requireContext())
                    .inflate(R.layout.item_task, llTasks, false);
            CheckBox cb = row.findViewById(R.id.cb_task);
            TextView tv = row.findViewById(R.id.tv_task_content);
            tv.setText(t.content);
            applyDoneStyle(tv, t.done);
            cb.setOnCheckedChangeListener(null);
            cb.setChecked(t.done);
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                taskDao.setDone(t.id, isChecked);
                if (isChecked && dogManager != null) {
                    animateDogAction("jump_forward");
                    String cheer = "太棒啦！完成了「" + t.content + "」，小岸给你摇尾巴点赞！";
                    tvMascotText.setText(cheer);
                    dogManager.onTaskCompleted(t.content, (ok, msg) -> {
                        if (isAdded() && tvHomeDogFeedback != null) {
                            tvHomeDogFeedback.setText("🐾 " + msg);
                        }
                    });
                    if (dogSpeaker != null) {
                        dogSpeaker.speak(cheer, null);
                    }
                }
                refresh();
                new com.example.ashore.logic.AuthClient(requireContext()).syncStudySnapshotAsync(null);
            });
            row.setOnLongClickListener(v -> {
                confirmDeleteTask(t);
                return true;
            });
            llTasks.addView(row);
            if (t.done) {
                done++;
            }
        }
        tvTaskSummary.setText(done + " / " + tasks.size());
        tvTaskEmpty.setVisibility(tasks.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void applyDoneStyle(TextView tv, boolean done) {
        if (done) {
            tv.setPaintFlags(tv.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            tv.setTextColor(0xFF9B9A93);
        } else {
            tv.setPaintFlags(tv.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
            tv.setTextColor(0xFF1C1C1A);
        }
    }

    private void showAddTaskDialog() {
        View content = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_add_task, null, false);
        final com.google.android.material.textfield.TextInputLayout til =
                content.findViewById(R.id.til_task);
        final com.google.android.material.textfield.TextInputEditText et =
                content.findViewById(R.id.et_task);

        final AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("添加任务")
                .setView(content)
                .setPositiveButton("添加", null)
                .setNegativeButton("取消", null)
                .create();

        // 手动接管确定按钮：内容为空时不关闭弹窗，直接在输入框上提示
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String text = et.getText() == null ? "" : et.getText().toString().trim();
                    if (text.isEmpty()) {
                        til.setError("先写一条再添加");
                        return;
                    }
                    if (text.length() > 60) {
                        til.setError("太长了，精简到 60 字以内");
                        return;
                    }
                    taskDao.insert(DateUtil.today(), text);
                    dialog.dismiss();
                    refresh();
                    new com.example.ashore.logic.AuthClient(requireContext()).syncStudySnapshotAsync(null);
                }));
        dialog.show();
    }

    private void confirmDeleteTask(final Task task) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("删除任务")
                .setMessage(task.content)
                .setPositiveButton("删除", (dialog, which) -> {
                    taskDao.delete(task.id);
                    refresh();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ------------------------------------------------------------------ 交互

    private void startBreathing() {
        float dp = getResources().getDisplayMetrics().density;
        breathing = android.animation.ObjectAnimator.ofFloat(ivMascot, "translationY", 0f, -6f * dp);
        breathing.setDuration(1400L);
        breathing.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        breathing.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        breathing.start();
    }

    private void updateMascotMeta() {
        if (companion == null) return;
        com.example.ashore.logic.MascotCompanion.Accessory eq = companion.getEquippedAccessory();
        tvMascotEquip.setText(eq.icon);
        tvMascotMeta.setText("小岸 · " + companion.getLevelTitle()
                + " · 🐚 " + companion.getShells());
    }

    private void openAiAssistant() {
        int earned = companion.patToday();
        if (earned > 0) {
            updateMascotMeta();
            Toast.makeText(requireContext(), "小岸上线：每日互动贝壳 +" + earned, Toast.LENGTH_SHORT).show();
        }
        startActivity(new android.content.Intent(
                requireContext(), com.example.ashore.ui.ai.AiAssistantActivity.class));
    }

    private void triggerHomeBriefing() {
        if (dogManager == null) return;
        animateDogAction("greet");
        com.example.ashore.logic.DogCompanionManager.StudyBriefing b = dogManager.buildStudyBriefing();
        tvMascotText.setText(b.spokenScript);
        if (dogSpeaker != null) {
            dogSpeaker.speak(b.spokenScript, st -> {
                if (isAdded() && tvHomeDogFeedback != null) {
                    tvHomeDogFeedback.setText("🐾 倒计时与便签播报 · " + st);
                }
            });
        }
        dogManager.onStudyBriefingTrigger(b, (ok, msg) -> {
            if (!isAdded()) return;
            if (tvHomeDogFeedback != null) tvHomeDogFeedback.setText("🐾 " + msg);
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("🐾 小岸考研播报（还剩 " + b.daysLeft + " 天）")
                    .setMessage(b.spokenScript + "\n\n[" + msg + "]")
                    .setPositiveButton("收到，去学！", null)
                    .setNeutralButton("连接与定时提醒", (d, w) -> startActivity(new android.content.Intent(
                            requireContext(), com.example.ashore.ui.dog.DogLinkActivity.class)))
                    .show();
        });
    }

    private void triggerPatDog() {
        if (dogManager == null) return;
        int earned = companion.patToday();
        if (earned > 0) {
            updateMascotMeta();
        }
        animateDogAction("wag_tail");
        String reply = earned > 0
                ? "汪汪！摸摸头好舒服，送你 +" + earned + " 贝壳，今天一起加油上岸！"
                : "嘿嘿被摸摸头啦！小岸尾巴摇成小风扇～";
        tvMascotText.setText(reply);
        if (dogSpeaker != null) {
            dogSpeaker.speak(reply, st -> {
                if (isAdded() && tvHomeDogFeedback != null) {
                    tvHomeDogFeedback.setText("🐾 摸摸摇尾巴 · " + st);
                }
            });
        }
        dogManager.onPatDog((ok, msg) -> {
            if (!isAdded()) return;
            if (tvHomeDogFeedback != null) tvHomeDogFeedback.setText("🐾 " + msg);
            String tip = (earned > 0 ? "摸摸小岸贝壳 +" + earned + " · " : "") + msg;
            Toast.makeText(requireContext(), tip, Toast.LENGTH_SHORT).show();
        });
    }

    private void setupDogQuickCommands(@Nullable LinearLayout container) {
        if (container == null) return;
        container.removeAllViews();
        String[][] pills = {
                {"📢 报倒计时/便签", "报倒计时与未完成便签"},
                {"🐾 摇尾巴", "摇尾巴"},
                {"👋 打招呼", "打招呼"},
                {"📖 趴下陪学", "趴下陪学"},
                {"🧘 伸懒腰", "伸懒腰"},
                {"🎉 向前跳", "向前跳"},
                {"✨ 呼吸灯", "开启呼吸灯"},
                {"🔋 查电量", "查电量"}
        };
        float d = getResources().getDisplayMetrics().density;
        for (String[] p : pills) {
            TextView tv = new TextView(requireContext());
            tv.setText(p[0]);
            tv.setTextSize(12f);
            tv.setTextColor(requireContext().getColor(R.color.on_tile_green));
            tv.setBackgroundResource(R.drawable.bg_tile_green);
            tv.setPadding(Math.round(11 * d), Math.round(6 * d), Math.round(11 * d), Math.round(6 * d));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(Math.round(7 * d));
            tv.setLayoutParams(lp);
            tv.setOnClickListener(v -> runDirectDogCommand(p[1]));
            container.addView(tv);
        }
    }

    private void executeHomeDogCommand() {
        if (etHomeDogCmd == null) return;
        String input = etHomeDogCmd.getText() == null ? "" : etHomeDogCmd.getText().toString().trim();
        if (input.isEmpty()) {
            triggerHomeBriefing();
            return;
        }
        etHomeDogCmd.setText("");
        runDirectDogCommand(input);
    }

    private void runDirectDogCommand(String input) {
        com.example.ashore.logic.DogCompanionManager.DirectCommand cmd =
                com.example.ashore.logic.DogCompanionManager.parseDirectCommand(input);
        if (cmd == null) {
            // 非直接动作指令 → 跳进「小岸 AI 提问与分析页」并自动发送 + 喇叭回复！
            android.content.Intent it = new android.content.Intent(
                    requireContext(), com.example.ashore.ui.ai.AiAssistantActivity.class);
            it.putExtra(com.example.ashore.ui.ai.AiAssistantActivity.EXTRA_AUTO_PROMPT, input);
            startActivity(it);
            return;
        }
        if (cmd.isBriefing) {
            triggerHomeBriefing();
            return;
        }
        if (cmd.isBatteryToggle) {
            animateDogAction("greet");
            tvMascotText.setText(cmd.replySpeech);
            dogManager.toggleBatteryDisplay((ok, msg) -> {
                if (isAdded() && tvHomeDogFeedback != null) tvHomeDogFeedback.setText("🐾 " + msg);
            });
            if (dogSpeaker != null) dogSpeaker.speak(cmd.replySpeech, null);
            return;
        }
        animateDogAction(cmd.actionKey);
        tvMascotText.setText(cmd.replySpeech);
        dogManager.sendEvent("direct_cmd", cmd.actionKey, cmd.ledMode, cmd.replySpeech, (ok, msg) -> {
            if (isAdded() && tvHomeDogFeedback != null) {
                tvHomeDogFeedback.setText("🐾 " + cmd.uiFeedback + " · " + msg);
            }
        });
        if (dogSpeaker != null) {
            dogSpeaker.speak(cmd.replySpeech, st -> {
                if (isAdded() && tvHomeDogFeedback != null) {
                    tvHomeDogFeedback.setText("🐾 " + cmd.uiFeedback + " · " + st);
                }
            });
        }
    }

    /** 首页机械小狗动作视觉动画，让每个按钮/指令都有直观反馈 */
    private void animateDogAction(String actionKey) {
        if (ivMascot == null) return;
        if ("wag_tail".equals(actionKey) || "wiggle".equals(actionKey)) {
            android.animation.ObjectAnimator.ofFloat(ivMascot, "rotation", 0f, -10f, 10f, -8f, 8f, 0f)
                    .setDuration(550L).start();
        } else if ("jump_forward".equals(actionKey) || "jump_backward".equals(actionKey)) {
            float d = getResources().getDisplayMetrics().density;
            android.animation.ObjectAnimator.ofFloat(ivMascot, "translationY", 0f, -22f * d, 0f, -12f * d, 0f)
                    .setDuration(520L).start();
        } else if ("stretch".equals(actionKey) || "leg_stretch".equals(actionKey)) {
            android.animation.ObjectAnimator.ofFloat(ivMascot, "scaleX", 1f, 1.14f, 0.96f, 1f)
                    .setDuration(520L).start();
        } else {
            ivMascot.animate().scaleX(1.08f).scaleY(1.08f).setDuration(130L).withEndAction(() ->
                    ivMascot.animate().scaleX(1f).scaleY(1f).setDuration(150L).start()).start();
        }
    }

    private void renderBooks() {
        llBooks.removeAllViews();
        List<com.example.ashore.model.StudyBook> books = studyBookDao.listAll();
        if (books.isEmpty()) {
            tvBookEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvBookEmpty.setVisibility(View.GONE);
        float d = getResources().getDisplayMetrics().density;
        int textPrimary = requireContext().getColor(R.color.text_primary);
        int textSecondary = requireContext().getColor(R.color.text_secondary);
        int brandPrimary = requireContext().getColor(R.color.brand_primary);
        int dividerColor = requireContext().getColor(R.color.divider);

        for (int i = 0; i < books.size(); i++) {
            final com.example.ashore.model.StudyBook b = books.get(i);
            LinearLayout item = new LinearLayout(requireContext());
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, Math.round(10 * d), 0, Math.round(10 * d));

            LinearLayout header = new LinearLayout(requireContext());
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(android.view.Gravity.CENTER_VERTICAL);

            TextView tvTitle = new TextView(requireContext());
            tvTitle.setText("[" + b.subject + "] " + b.name);
            tvTitle.setTextColor(textPrimary);
            tvTitle.setTextSize(13.5f);
            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);

            TextView tvPct = new TextView(requireContext());
            tvPct.setText(b.currentVal + " / " + b.totalVal + " " + b.unit + "（" + b.percent() + "%）");
            tvPct.setTextColor(brandPrimary);
            tvPct.setTextSize(11.5f);

            header.addView(tvTitle, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            header.addView(tvPct);

            LinearProgressIndicator bar = new LinearProgressIndicator(requireContext());
            bar.setTrackThickness(Math.round(6 * d));
            bar.setTrackCornerRadius(Math.round(3 * d));
            bar.setIndicatorColor(brandPrimary);
            bar.setTrackColor(dividerColor);
            bar.setMax(100);
            bar.setProgressCompat(b.percent(), false);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            barLp.topMargin = Math.round(6 * d);

            LinearLayout btns = new LinearLayout(requireContext());
            btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.setPadding(0, Math.round(6 * d), 0, 0);

            TextView btnPlus1 = makeQuickStepBtn("+1 " + b.unit, d);
            btnPlus1.setOnClickListener(v -> {
                studyBookDao.updateProgress(b.id, b.currentVal + 1, b.totalVal);
                renderBooks();
                new com.example.ashore.logic.AuthClient(requireContext()).syncStudySnapshotAsync(null);
            });

            TextView btnPlus10 = makeQuickStepBtn("+10 " + b.unit, d);
            LinearLayout.LayoutParams lp10 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp10.leftMargin = Math.round(8 * d);
            btnPlus10.setOnClickListener(v -> {
                studyBookDao.updateProgress(b.id, b.currentVal + 10, b.totalVal);
                renderBooks();
                new com.example.ashore.logic.AuthClient(requireContext()).syncStudySnapshotAsync(null);
            });

            TextView btnEdit = makeQuickStepBtn("改进度", d);
            LinearLayout.LayoutParams lpEdit = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lpEdit.leftMargin = Math.round(8 * d);
            btnEdit.setOnClickListener(v -> showBookDialog(b));

            btns.addView(btnPlus1);
            btns.addView(btnPlus10, lp10);
            btns.addView(btnEdit, lpEdit);

            item.addView(header);
            item.addView(bar, barLp);
            item.addView(btns);
            item.setOnLongClickListener(v -> {
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle("删除书单")
                        .setMessage("确定删除《" + b.name + "》的进度记录吗？")
                        .setPositiveButton("删除", (dialog, which) -> {
                            studyBookDao.delete(b.id);
                            renderBooks();
                        })
                        .setNegativeButton("取消", null)
                        .show();
                return true;
            });

            llBooks.addView(item);
            if (i < books.size() - 1) {
                View div = new View(requireContext());
                div.setBackgroundColor(dividerColor);
                llBooks.addView(div, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1));
            }
        }
    }

    private TextView makeQuickStepBtn(String text, float d) {
        TextView tv = new TextView(requireContext());
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setTextColor(requireContext().getColor(R.color.on_tile_green));
        tv.setBackgroundResource(R.drawable.bg_tile_green);
        tv.setPadding(Math.round(10 * d), Math.round(4 * d), Math.round(10 * d), Math.round(4 * d));
        return tv;
    }

    private void showBookDialog(@Nullable com.example.ashore.model.StudyBook existing) {
        View view = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_study_book, null, false);
        com.google.android.material.textfield.TextInputEditText etSubject = view.findViewById(R.id.et_book_subject);
        com.google.android.material.textfield.TextInputEditText etName = view.findViewById(R.id.et_book_name);
        com.google.android.material.textfield.TextInputEditText etCur = view.findViewById(R.id.et_book_current);
        com.google.android.material.textfield.TextInputEditText etTotal = view.findViewById(R.id.et_book_total);
        com.google.android.material.textfield.TextInputEditText etUnit = view.findViewById(R.id.et_book_unit);

        if (existing != null) {
            etSubject.setText(existing.subject);
            etName.setText(existing.name);
            etCur.setText(String.valueOf(existing.currentVal));
            etTotal.setText(String.valueOf(existing.totalVal));
            etUnit.setText(existing.unit);
        } else {
            etSubject.setText("数学");
            etCur.setText("0");
            etTotal.setText("100");
            etUnit.setText("页");
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(existing == null ? "添加教材 / 套卷进度" : "更新刷题进度")
                .setView(view)
                .setPositiveButton("保存", (d, w) -> {
                    String subj = etSubject.getText() == null ? "专业课" : etSubject.getText().toString().trim();
                    String name = etName.getText() == null ? "" : etName.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(requireContext(), "请填写书名或套卷名", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int cur = 0, total = 100;
                    try {
                        cur = Integer.parseInt(etCur.getText().toString().trim());
                    } catch (Exception ignored) {}
                    try {
                        total = Integer.parseInt(etTotal.getText().toString().trim());
                    } catch (Exception ignored) {}
                    String unit = etUnit.getText() == null ? "页" : etUnit.getText().toString().trim();
                    if (existing == null) {
                        studyBookDao.insert(subj.isEmpty() ? "专业课" : subj, name, unit, cur, total);
                    } else {
                        studyBookDao.updateProgress(existing.id, cur, total);
                    }
                    renderBooks();
                    new com.example.ashore.logic.AuthClient(requireContext()).syncStudySnapshotAsync(null);
                })
                .setNegativeButton("取消", null);
        if (existing != null) {
            builder.setNeutralButton("删除", (d, w) -> {
                studyBookDao.delete(existing.id);
                renderBooks();
            });
        }
        builder.show();
    }

    private void onMascotClick() {
        int earned = companion.patToday();
        if (earned > 0) {
            updateMascotMeta();
            tvMascotText.setText("被摸头啦！送你 +" + earned + " 贝壳，今天也一起稳稳上岸～");
            Toast.makeText(requireContext(), "摸摸小岸：贝壳 +" + earned, Toast.LENGTH_SHORT).show();
        } else {
            int index = (int) ((System.currentTimeMillis() / 1000L) % MASCOT_LINES.length);
            tvMascotText.setText(MASCOT_LINES[index]);
        }
        ivMascot.setScaleX(0.88f);
        ivMascot.setScaleY(0.88f);
        ivMascot.setRotation(-6f);
        ivMascot.animate()
                .scaleX(1f)
                .scaleY(1f)
                .rotation(0f)
                .setDuration(260L)
                .start();
    }

    private void showMascotRoomDialog() {
        View content = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_mascot_room, null, false);
        ImageView ivRoom = content.findViewById(R.id.iv_room_mascot);
        TextView tvBadgeIcon = content.findViewById(R.id.tv_room_badge_icon);
        TextView tvLevel = content.findViewById(R.id.tv_room_level);
        TextView tvShells = content.findViewById(R.id.tv_room_shells);
        LinearProgressIndicator progressLevel = content.findViewById(R.id.progress_room_level);
        TextView tvTip = content.findViewById(R.id.tv_room_tip);
        LinearLayout llAccessories = content.findViewById(R.id.ll_room_accessories);

        ivRoom.setImageResource(MascotStateMachine.drawableOf(currentMascotState));
        tvTip.setText(MascotStateMachine.textOf(currentMascotState, currentStreakDays));

        final Runnable[] renderRoom = new Runnable[1];
        renderRoom[0] = () -> {
            com.example.ashore.logic.MascotCompanion.Accessory eq = companion.getEquippedAccessory();
            tvBadgeIcon.setText(eq.icon);
            tvLevel.setText(companion.getLevelTitle());
            int toNext = companion.getExpToNextLevel();
            tvShells.setText(toNext > 0
                    ? "🐚 " + companion.getShells() + " 贝壳 · 距下一级还差 " + toNext + " 成长值"
                    : "🐚 " + companion.getShells() + " 贝壳 · 已达最高等级");
            progressLevel.setProgressCompat(companion.getLevelProgressPercent(), true);

            llAccessories.removeAllViews();
            int textPrimary = requireContext().getColor(R.color.text_primary);
            int textSecondary = requireContext().getColor(R.color.text_secondary);
            int dividerColor = requireContext().getColor(R.color.divider);
            float d = getResources().getDisplayMetrics().density;

            for (int i = 0; i < com.example.ashore.logic.MascotCompanion.ACCESSORIES.length; i++) {
                final com.example.ashore.logic.MascotCompanion.Accessory item =
                        com.example.ashore.logic.MascotCompanion.ACCESSORIES[i];
                LinearLayout row = new LinearLayout(requireContext());
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setPadding(0, Math.round(9 * d), 0, Math.round(9 * d));

                TextView tvIcon = new TextView(requireContext());
                tvIcon.setText(item.icon);
                tvIcon.setTextSize(22f);
                tvIcon.setPadding(0, 0, Math.round(10 * d), 0);

                LinearLayout info = new LinearLayout(requireContext());
                info.setOrientation(LinearLayout.VERTICAL);
                TextView tvName = new TextView(requireContext());
                tvName.setText(item.name);
                tvName.setTextColor(textPrimary);
                tvName.setTextSize(13.5f);
                tvName.setTypeface(null, android.graphics.Typeface.BOLD);
                TextView tvDesc = new TextView(requireContext());
                tvDesc.setText(item.desc);
                tvDesc.setTextColor(textSecondary);
                tvDesc.setTextSize(11.5f);
                info.addView(tvName);
                info.addView(tvDesc);

                boolean owned = companion.isOwned(item.id);
                boolean equipped = item.id.equals(companion.getEquippedId());
                MaterialButton btn = new MaterialButton(requireContext(), null,
                        com.google.android.material.R.attr.materialButtonOutlinedStyle);
                btn.setMinimumWidth(0);
                btn.setMinWidth(0);
                btn.setPadding(Math.round(12 * d), 0, Math.round(12 * d), 0);
                btn.setTextSize(11.5f);
                if (equipped) {
                    btn.setText("佩戴中");
                    btn.setEnabled(false);
                } else if (owned) {
                    btn.setText("佩戴");
                } else {
                    btn.setText("🐚 " + item.cost);
                }
                btn.setOnClickListener(v -> {
                    if (companion.unlockOrEquip(item)) {
                        updateMascotMeta();
                        renderRoom[0].run();
                        Toast.makeText(requireContext(),
                                owned ? "已佩戴「" + item.name + "」" : "已兑换并佩戴「" + item.name + "」",
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(requireContext(),
                                "贝壳还不够（需要 " + item.cost + " 贝壳），去签到或专注赚贝壳吧",
                                Toast.LENGTH_SHORT).show();
                    }
                });

                row.addView(tvIcon);
                row.addView(info, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(btn, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(36 * d)));
                llAccessories.addView(row);

                if (i < com.example.ashore.logic.MascotCompanion.ACCESSORIES.length - 1) {
                    View div = new View(requireContext());
                    div.setBackgroundColor(dividerColor);
                    llAccessories.addView(div, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, 1));
                }
            }
        };
        renderRoom[0].run();

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("小岸陪伴屋")
                .setView(content)
                .setPositiveButton("收下鼓励", null)
                .show();
    }

    private void addMetric(String type, int delta, String hint) {
        String today = DateUtil.today();
        metricDao.add(today, type, delta);
        int newTotal = metricDao.get(today, type);
        refresh();
        if (dogManager != null) {
            String reply = dogManager.onMetricAction(type, newTotal, (ok, msg) -> {
                if (isAdded() && tvHomeDogFeedback != null) {
                    tvHomeDogFeedback.setText("🐾 " + msg);
                }
            });
            if (!reply.isEmpty()) {
                animateDogAction("stand".equals(type) ? "stretch" : "wag_tail");
                tvMascotText.setText(reply);
                if (dogSpeaker != null) dogSpeaker.speak(reply, null);
            }
        }
        Toast.makeText(requireContext(), hint, Toast.LENGTH_SHORT).show();
    }

    private void toggleWork() {
        String today = DateUtil.today();
        if (activeSessionId > 0) {
            long elapsed = System.currentTimeMillis() - parseMillis(activeStartTime);
            int seconds = (int) Math.max(1, elapsed / 1000L);
            sessionDao.close(activeSessionId, DateUtil.nowDateTime(), seconds);
            activeSessionId = -1L;
            activeStartTime = null;
            stopTicker();
            if (dogManager != null) {
                String reply = dogManager.onWorkToggle(false, Math.max(1, seconds / 60), (ok, msg) -> {
                    if (isAdded() && tvHomeDogFeedback != null) tvHomeDogFeedback.setText("🐾 " + msg);
                });
                animateDogAction("stretch");
                tvMascotText.setText(reply);
                if (dogSpeaker != null) dogSpeaker.speak(reply, null);
            }
            Toast.makeText(requireContext(),
                    "本次工作 " + DateUtil.formatClock(seconds * 1000L), Toast.LENGTH_SHORT).show();
            refresh();
        } else {
            String now = DateUtil.nowDateTime();
            long id = sessionDao.open(Session.TYPE_WORK, null, now, today);
            if (id > 0) {
                activeSessionId = id;
                activeStartTime = now;
                startTicker();
                if (dogManager != null) {
                    String reply = dogManager.onWorkToggle(true, 0, (ok, msg) -> {
                        if (isAdded() && tvHomeDogFeedback != null) tvHomeDogFeedback.setText("🐾 " + msg);
                    });
                    animateDogAction("lie_down");
                    tvMascotText.setText(reply);
                    if (dogSpeaker != null) dogSpeaker.speak(reply, null);
                }
                refresh();
            }
        }
    }

    private void startTicker() {
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    private void stopTicker() {
        handler.removeCallbacks(ticker);
    }

    private long parseMillis(String datetime) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).parse(datetime);
            return d == null ? System.currentTimeMillis() : d.getTime();
        } catch (Exception e) {
            return System.currentTimeMillis();
        }
    }

    private String weekdayOf(String date) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
            Calendar c = Calendar.getInstance();
            c.setTime(f.parse(date));
            return WEEK[(c.get(Calendar.DAY_OF_WEEK) + 5) % 7];
        } catch (Exception e) {
            return "";
        }
    }

    private boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }
}

package com.example.ashore.ui.tools;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.BackgroundColorSpan;
import android.text.style.ClickableSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.ashore.R;
import com.example.ashore.logic.AiCoachClient;
import com.example.ashore.logic.VocabRepository;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 研岸 Android 原生 · 500 词考研高频背单词闯关 + 艾宾浩斯遗忘曲线 + 小岸错词串文精读室。
 * 支持：
 * 1. 5 大真题分册（核心高频 / 阅读态度 / 经济法律 / 科普生态 / 写作高阶各 100 词）+ 自定义导入词表；
 * 2. 20 / 40 / 60 快捷分批 + Learn 学新词 / Review 到期复习；
 * 3. 高对比浅色四选一答题卡 + 朗读发音 + 统一三档自评（认识 / 模糊 / 不认识）；
 * 4. 小岸错词串珠成文（在线 AI 优先、离线智能回退），文中错词高亮，点击即弹出音标/释义/例句卡片；
 * 5. 清空错词二次点击确认 + 5 秒 Snackbar 撤销。
 */
public class VocabArenaActivity extends AppCompatActivity {

    public static final String EXTRA_AUTO_START = "auto_start_mode"; // "review" or "learn"

    private VocabRepository repo;
    private AiCoachClient aiClient;
    private TextToSpeech tts;
    private boolean ttsReady = false;

    private ScrollView paneLobby;
    private ScrollView paneQuiz;

    // Lobby views
    private TextView tvStatDue, tvStatWrong, tvStatMastered, tvEbSummary;
    private TextView btnBatch20, btnBatch40, btnBatch60;
    private MaterialButton btnStartLearn, btnStartReview, btnGenStory;
    private LinearLayout llBookChips, llWrongChips, llVocabList;
    private TextView btnClearWrong, tvWrongPoolHint, tvVocabListMeta;
    private EditText etSearch;

    // Story reader views
    private View cardStoryResult, cardWordTooltip;
    private TextView tvStoryTitle, tvStoryEn, tvStoryCn, btnToggleStoryCn;
    private TextView tvTipWord, tvTipMeaning, tvTipExample, btnTipSpeak;
    private VocabRepository.VocabWord activeTooltipWord;

    // Quiz views
    private TextView tvQuizProgress, btnQuizStar, tvQuizUnit, tvQuizWord, tvQuizPhonetic, tvQuizPrompt;
    private LinearLayout llQuizOptions;
    private MaterialButton btnQuizReveal;
    private View cardQuizDetail;
    private TextView tvDetailVerdict, tvDetailMeaning, tvDetailTip, tvDetailExample;

    private List<VocabRepository.VocabWord> quizQueue = new ArrayList<>();
    private int quizIndex = 0;
    private boolean quizAnswered = false;
    private boolean clearWrongArmed = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vocab_arena);

        repo = new VocabRepository(this);
        aiClient = new AiCoachClient(this);

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int r = tts.setLanguage(Locale.US);
                ttsReady = (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED);
            }
        });

        bindViews();
        bindListeners();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (paneQuiz.getVisibility() == View.VISIBLE) {
                    exitQuizToLobby();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
        refreshLobby();

        String auto = getIntent().getStringExtra(EXTRA_AUTO_START);
        if ("review".equals(auto)) {
            startSession(true);
        } else if ("learn".equals(auto)) {
            startSession(false);
        }
    }

    private void bindViews() {
        paneLobby = findViewById(R.id.pane_vocab_lobby);
        paneQuiz = findViewById(R.id.pane_vocab_quiz);

        tvStatDue = findViewById(R.id.tv_stat_due);
        tvStatWrong = findViewById(R.id.tv_stat_wrong);
        tvStatMastered = findViewById(R.id.tv_stat_mastered);
        tvEbSummary = findViewById(R.id.tv_eb_summary);

        btnBatch20 = findViewById(R.id.btn_batch_20);
        btnBatch40 = findViewById(R.id.btn_batch_40);
        btnBatch60 = findViewById(R.id.btn_batch_60);

        btnStartLearn = findViewById(R.id.btn_start_learn);
        btnStartReview = findViewById(R.id.btn_start_review);
        btnGenStory = findViewById(R.id.btn_gen_story);

        llBookChips = findViewById(R.id.ll_book_chips);
        llWrongChips = findViewById(R.id.ll_wrong_chips);
        llVocabList = findViewById(R.id.ll_vocab_list);
        btnClearWrong = findViewById(R.id.btn_clear_wrong);
        tvWrongPoolHint = findViewById(R.id.tv_wrong_pool_hint);
        tvVocabListMeta = findViewById(R.id.tv_vocab_list_meta);
        etSearch = findViewById(R.id.et_vocab_search);

        cardStoryResult = findViewById(R.id.card_story_result);
        cardWordTooltip = findViewById(R.id.card_word_tooltip);
        tvStoryTitle = findViewById(R.id.tv_story_title);
        tvStoryEn = findViewById(R.id.tv_story_en);
        tvStoryCn = findViewById(R.id.tv_story_cn);
        btnToggleStoryCn = findViewById(R.id.btn_toggle_story_cn);
        tvTipWord = findViewById(R.id.tv_tip_word);
        tvTipMeaning = findViewById(R.id.tv_tip_meaning);
        tvTipExample = findViewById(R.id.tv_tip_example);
        btnTipSpeak = findViewById(R.id.btn_tip_speak);

        tvQuizProgress = findViewById(R.id.tv_quiz_progress);
        btnQuizStar = findViewById(R.id.btn_quiz_star);
        tvQuizUnit = findViewById(R.id.tv_quiz_unit);
        tvQuizWord = findViewById(R.id.tv_quiz_word);
        tvQuizPhonetic = findViewById(R.id.tv_quiz_phonetic);
        tvQuizPrompt = findViewById(R.id.tv_quiz_prompt);
        llQuizOptions = findViewById(R.id.ll_quiz_options);
        btnQuizReveal = findViewById(R.id.btn_quiz_reveal);
        cardQuizDetail = findViewById(R.id.card_quiz_detail);
        tvDetailVerdict = findViewById(R.id.tv_detail_verdict);
        tvDetailMeaning = findViewById(R.id.tv_detail_meaning);
        tvDetailTip = findViewById(R.id.tv_detail_tip);
        tvDetailExample = findViewById(R.id.tv_detail_example);
    }

    private void bindListeners() {
        findViewById(R.id.btn_vocab_back).setOnClickListener(v -> {
            if (paneQuiz.getVisibility() == View.VISIBLE) {
                exitQuizToLobby();
            } else {
                finish();
            }
        });
        findViewById(R.id.btn_vocab_import).setOnClickListener(v -> showImportDialog());

        btnBatch20.setOnClickListener(v -> selectBatch(20));
        btnBatch40.setOnClickListener(v -> selectBatch(40));
        btnBatch60.setOnClickListener(v -> selectBatch(60));

        btnStartLearn.setOnClickListener(v -> startSession(false));
        btnStartReview.setOnClickListener(v -> startSession(true));

        btnClearWrong.setOnClickListener(v -> handleClearWrongClick());
        btnGenStory.setOnClickListener(v -> generateWrongWordStory());
        btnTipSpeak.setOnClickListener(v -> {
            if (activeTooltipWord != null) speakWord(activeTooltipWord.word);
        });
        btnToggleStoryCn.setOnClickListener(v -> {
            boolean show = tvStoryCn.getVisibility() != View.VISIBLE;
            tvStoryCn.setVisibility(show ? View.VISIBLE : View.GONE);
            btnToggleStoryCn.setText(show ? "收起参考中文译文 ▴" : "查看参考中文译文 ▾");
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                renderWordList(s == null ? "" : s.toString());
            }
        });

        findViewById(R.id.btn_quiz_exit).setOnClickListener(v -> exitQuizToLobby());
        findViewById(R.id.btn_quiz_speak).setOnClickListener(v -> {
            VocabRepository.VocabWord cur = currentQuizWord();
            if (cur != null) speakWord(cur.word);
        });
        btnQuizStar.setOnClickListener(v -> {
            VocabRepository.VocabWord cur = currentQuizWord();
            if (cur == null) return;
            boolean stared = repo.toggleStar(cur);
            btnQuizStar.setText(stared ? "★ 已收藏" : "☆ 收藏");
            Toast.makeText(this, stared ? "已收藏生词" : "已取消收藏", Toast.LENGTH_SHORT).show();
        });
        btnQuizReveal.setOnClickListener(v -> revealAnswer(false, null));

        findViewById(R.id.btn_eval_know).setOnClickListener(v -> submitEval(VocabRepository.EVAL_KNOW));
        findViewById(R.id.btn_eval_fuzzy).setOnClickListener(v -> submitEval(VocabRepository.EVAL_FUZZY));
        findViewById(R.id.btn_eval_forgot).setOnClickListener(v -> submitEval(VocabRepository.EVAL_FORGOT));
    }

    private void selectBatch(int size) {
        repo.setSelectedBatch(size);
        updateBatchButtons();
    }

    private void updateBatchButtons() {
        int b = repo.getSelectedBatch();
        styleBatchPill(btnBatch20, b == 20);
        styleBatchPill(btnBatch40, b == 40);
        styleBatchPill(btnBatch60, b == 60);
        btnStartLearn.setText("Learn 新词 (" + b + ")");
    }

    private void styleBatchPill(TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_tile_amber : R.drawable.bg_pill_light);
        tv.setTextColor(getColor(active ? R.color.on_tile_amber : R.color.on_ink));
    }

    private void refreshLobby() {
        clearWrongArmed = false;
        btnClearWrong.setText("清空错词");

        int due = repo.getDueCount();
        List<VocabRepository.VocabWord> wrongs = repo.getWrongWords();
        int mastered = repo.getMasteredCount();
        int total = repo.getTotalWordCount();

        tvStatDue.setText(String.valueOf(due));
        tvStatWrong.setText(String.valueOf(wrongs.size()));
        tvStatMastered.setText(mastered + " / " + total);

        int[] stages = repo.getEbbinghausStageCounts();
        tvEbSummary.setText(String.format(Locale.CHINA,
                "今日已背 %d 词 · 艾宾浩斯分布：1天(%d) · 2天(%d) · 4天(%d) · 7天+(%d)",
                repo.getTodayLearnedCount(), stages[1], stages[2], stages[3],
                stages[4] + stages[5] + stages[6]));

        btnStartReview.setText(due > 0 ? ("Review 复习 (" + due + ")") : "Review 复习");
        updateBatchButtons();
        renderBookChips();
        renderWrongChips(wrongs);
        renderWordList(etSearch.getText() == null ? "" : etSearch.getText().toString());
    }

    private void renderBookChips() {
        llBookChips.removeAllViews();
        String activeBook = repo.getSelectedBook();
        for (String book : VocabRepository.BOOK_FILTERS) {
            int count = repo.filterByBook(book).size();
            boolean selected = book.equals(activeBook);
            TextView chip = new TextView(this);
            chip.setText(book + " (" + count + ")");
            chip.setTextSize(13.5f);
            chip.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            chip.setPadding(dp(14), dp(10), dp(14), dp(10));
            chip.setMinimumHeight(dp(44));
            chip.setGravity(Gravity.CENTER);
            chip.setBackgroundResource(selected ? R.drawable.bg_hero : R.drawable.bg_card);
            chip.setTextColor(getColor(selected ? R.color.on_ink : R.color.text_primary));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(8));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                repo.setSelectedBook(book);
                refreshLobby();
            });
            llBookChips.addView(chip);
        }
    }

    private void renderWrongChips(List<VocabRepository.VocabWord> wrongs) {
        llWrongChips.removeAllViews();
        if (wrongs.isEmpty()) {
            tvWrongPoolHint.setText("当前还没有错词，答题时点「不认识 / 模糊」会自动收入错词池；也可以直接点击下方按钮用高频词体验串文精读。");
            return;
        }
        tvWrongPoolHint.setText("当前错词池共 " + wrongs.size() + " 词（点词查看释义，点下方按钮一键串联成考研短文）：");
        for (int i = 0; i < Math.min(wrongs.size(), 18); i++) {
            VocabRepository.VocabWord w = wrongs.get(i);
            VocabRepository.WordProgress p = repo.getProgress(w);
            TextView tv = new TextView(this);
            tv.setText(w.word + " · 错" + p.wrongCount + "次");
            tv.setTextSize(13f);
            tv.setTypeface(null, Typeface.BOLD);
            tv.setPadding(dp(12), dp(8), dp(12), dp(8));
            tv.setMinimumHeight(dp(40));
            tv.setGravity(Gravity.CENTER);
            tv.setBackgroundResource(R.drawable.bg_tile_coral);
            tv.setTextColor(getColor(R.color.on_tile_coral));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(8));
            tv.setLayoutParams(lp);
            tv.setOnClickListener(v -> showWordDialog(w));
            llWrongChips.addView(tv);
        }
    }

    private void handleClearWrongClick() {
        List<VocabRepository.VocabWord> wrongs = repo.getWrongWords();
        if (wrongs.isEmpty()) {
            Toast.makeText(this, "错词池已经是空的啦", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!clearWrongArmed) {
            clearWrongArmed = true;
            btnClearWrong.setText("再点一次确认清空");
            btnClearWrong.postDelayed(() -> {
                if (clearWrongArmed) {
                    clearWrongArmed = false;
                    btnClearWrong.setText("清空错词");
                }
            }, 4000);
            return;
        }
        clearWrongArmed = false;
        String backup = repo.snapshotProgressJson();
        int cleared = repo.clearWrongPool();
        refreshLobby();
        Snackbar.make(paneLobby, "已清空 " + cleared + " 个错词记录", Snackbar.LENGTH_LONG)
                .setDuration(5000)
                .setAction("撤销", v -> {
                    repo.restoreProgressJson(backup);
                    refreshLobby();
                    Toast.makeText(this, "已恢复错词池", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void generateWrongWordStory() {
        List<VocabRepository.VocabWord> wrongs = repo.getWrongWords();
        final List<VocabRepository.VocabWord> targets = new ArrayList<>();
        if (!wrongs.isEmpty()) {
            for (int i = 0; i < Math.min(8, wrongs.size()); i++) targets.add(wrongs.get(i));
        } else {
            List<VocabRepository.VocabWord> bookPool = repo.filterByBook(repo.getSelectedBook());
            for (int i = 0; i < Math.min(6, bookPool.size()); i++) targets.add(bookPool.get(i));
        }

        // 先展示本地精读短文，若在线大模型已配置则尝试后台升级为 AI 定制短文
        VocabRepository.StoryResult local = repo.generateLocalStory(targets);
        renderStoryCard(local);

        if (aiClient.isOnlineConfigured() || aiClient.isUseSpringBackend()) {
            btnGenStory.setEnabled(false);
            btnGenStory.setText("小岸正在串词成文…");
            StringBuilder wordList = new StringBuilder();
            for (VocabRepository.VocabWord w : targets) {
                if (wordList.length() > 0) wordList.append(", ");
                wordList.append(w.word).append("(").append(w.meaning).append(")");
            }
            String prompt = "请用以下考研英语错词写一篇 90~130 词的考研阅读风格英文短文，必须原词完整包含每个单词（保持原型以便高亮），"
                    + "紧接着空一行给出【参考译文】：\n" + wordList;
            aiClient.ask(prompt, new ArrayList<>(), (reply, fromOnline) -> runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                btnGenStory.setEnabled(true);
                btnGenStory.setText("让小岸用错词生成考研精读短文");
                if (fromOnline && reply != null && reply.length() > 60) {
                    String enPart = reply;
                    String cnPart = local.chinese;
                    int splitIdx = reply.indexOf("【参考译文】");
                    if (splitIdx < 0) splitIdx = reply.indexOf("参考译文");
                    if (splitIdx > 20) {
                        enPart = reply.substring(0, splitIdx).trim();
                        cnPart = reply.substring(splitIdx).replace("【参考译文】", "").trim();
                    }
                    // 仅当在线回复确实包含至少一半目标词时才替换，确保高亮精准
                    int hit = 0;
                    String lower = enPart.toLowerCase(Locale.US);
                    for (VocabRepository.VocabWord w : targets) {
                        if (lower.contains(w.key())) hit++;
                    }
                    if (hit >= Math.max(1, targets.size() / 2)) {
                        renderStoryCard(new VocabRepository.StoryResult(
                                "小岸 AI 定制错词短文（点文中高亮词查释义）",
                                enPart, cnPart, targets, true));
                    }
                }
            }));
        }
    }

    private void renderStoryCard(VocabRepository.StoryResult story) {
        cardStoryResult.setVisibility(View.VISIBLE);
        cardWordTooltip.setVisibility(View.GONE);
        tvStoryTitle.setText(story.title);
        tvStoryCn.setText(story.chinese);
        tvStoryCn.setVisibility(View.GONE);
        btnToggleStoryCn.setText("查看参考中文译文 ▾");

        // 单遍正则高亮所有目标错词，点击任意错词弹出音标/释义/例句卡片
        List<VocabRepository.VocabWord> sorted = new ArrayList<>(story.usedWords);
        sorted.sort(Comparator.comparingInt((VocabRepository.VocabWord w) -> w.word.length()).reversed());

        SpannableStringBuilder ssb = new SpannableStringBuilder(story.english);
        if (!sorted.isEmpty()) {
            StringBuilder regex = new StringBuilder("(?i)\\b(");
            for (int i = 0; i < sorted.size(); i++) {
                if (i > 0) regex.append("|");
                regex.append(Pattern.quote(sorted.get(i).word));
            }
            regex.append(")\\b");
            Matcher m = Pattern.compile(regex.toString()).matcher(story.english);
            int bgColor = Color.parseColor("#FBEED2");
            int textColor = Color.parseColor("#8A5A12");
            while (m.find()) {
                int start = m.start();
                int end = m.end();
                String matched = m.group(1);
                VocabRepository.VocabWord target = repo.findWord(matched);
                if (target == null) continue;
                ssb.setSpan(new BackgroundColorSpan(bgColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new ClickableSpan() {
                    @Override
                    public void onClick(@NonNull View widget) {
                        showInlineWordTooltip(target);
                    }

                    @Override
                    public void updateDrawState(@NonNull TextPaint ds) {
                        ds.setColor(textColor);
                        ds.setUnderlineText(true);
                    }
                }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        tvStoryEn.setText(ssb);
        tvStoryEn.setMovementMethod(LinkMovementMethod.getInstance());
        tvStoryEn.setHighlightColor(Color.TRANSPARENT);
    }

    private void showInlineWordTooltip(VocabRepository.VocabWord w) {
        activeTooltipWord = w;
        cardWordTooltip.setVisibility(View.VISIBLE);
        tvTipWord.setText(w.word + "  " + w.phonetic);
        tvTipMeaning.setText(w.pos + " " + w.meaning + (w.tip.isEmpty() ? "" : " · " + w.tip));
        tvTipExample.setText(w.exEn + "\n" + w.exCn);
        speakWord(w.word);
    }

    private void renderWordList(String query) {
        llVocabList.removeAllViews();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
        List<VocabRepository.VocabWord> pool = repo.filterByBook(repo.getSelectedBook());
        List<VocabRepository.VocabWord> matched = new ArrayList<>();
        for (VocabRepository.VocabWord w : pool) {
            if (q.isEmpty() || w.key().contains(q) || w.meaning.toLowerCase(Locale.US).contains(q)) {
                matched.add(w);
            }
        }
        int showMax = Math.min(40, matched.size());
        tvVocabListMeta.setText(String.format(Locale.CHINA,
                "当前分册匹配 %d 词（展示前 %d 词，点任意行听发音并查看详细考法）", matched.size(), showMax));

        for (int i = 0; i < showMax; i++) {
            VocabRepository.VocabWord w = matched.get(i);
            VocabRepository.WordProgress p = repo.getProgress(w);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackgroundResource(R.drawable.bg_tile_green);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            row.setLayoutParams(lp);

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvW = new TextView(this);
            tvW.setText(w.word + "  " + w.phonetic);
            tvW.setTextColor(getColor(R.color.ink));
            tvW.setTextSize(15f);
            tvW.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tvW.setLayoutParams(wLp);

            TextView tvTag = new TextView(this);
            String badge = p.wrongCount > 0 ? ("错" + p.wrongCount + "次") : (p.stage > 0 ? ("阶" + p.stage) : w.unit);
            tvTag.setText(badge);
            tvTag.setTextSize(12.5f);
            tvTag.setTypeface(null, Typeface.BOLD);
            tvTag.setTextColor(getColor(p.wrongCount > 0 ? R.color.on_tile_coral : R.color.brand_primary));

            top.addView(tvW);
            top.addView(tvTag);

            TextView tvM = new TextView(this);
            tvM.setText(w.pos + " " + w.meaning);
            tvM.setTextColor(getColor(R.color.text_secondary));
            tvM.setTextSize(13.5f);
            tvM.setPadding(0, dp(3), 0, 0);

            row.addView(top);
            row.addView(tvM);
            row.setOnClickListener(v -> showWordDialog(w));
            llVocabList.addView(row);
        }
    }

    private void showWordDialog(VocabRepository.VocabWord w) {
        speakWord(w.word);
        String msg = w.phonetic + "\n"
                + w.pos + " " + w.meaning + "\n\n"
                + (w.tip.isEmpty() ? "" : ("高频考法：" + w.tip + "\n\n"))
                + "真题语境例句：\n" + w.exEn + "\n" + w.exCn;
        new MaterialAlertDialogBuilder(this)
                .setTitle(w.word + " · " + w.unit)
                .setMessage(msg)
                .setPositiveButton("再听发音", (d, which) -> speakWord(w.word))
                .setNeutralButton("标为不认识", (d, which) -> {
                    repo.recordEval(w, VocabRepository.EVAL_FORGOT);
                    refreshLobby();
                    Toast.makeText(this, "已加入错词池与立即复习队列", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void showImportDialog() {
        EditText et = new EditText(this);
        et.setHint("每行一词，支持：\nresilient | 有韧性的 | Resilient students recover fast.\nubiquitous 无处不在的");
        et.setMinLines(5);
        et.setTextSize(14f);
        et.setPadding(dp(16), dp(12), dp(16), dp(12));

        new MaterialAlertDialogBuilder(this)
                .setTitle("导入自定义考研词表")
                .setMessage("导入后的词条将自动加入「自定义词表」并纳入艾宾浩斯记忆调度。")
                .setView(et)
                .setPositiveButton("确认导入", (d, which) -> {
                    int n = repo.importCustomWords(et.getText().toString());
                    if (n > 0) {
                        repo.setSelectedBook("自定义词表");
                        refreshLobby();
                        Toast.makeText(this, "成功导入 " + n + " 个考研词条", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "未识别到新单词（可能已存在或格式有误）", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /* ==================== 答题与三档自评逻辑 ==================== */

    private void startSession(boolean reviewMode) {
        String book = repo.getSelectedBook();
        int batch = repo.getSelectedBatch();
        quizQueue = reviewMode ? repo.getReviewBatch(book, batch) : repo.getLearnBatch(book, batch);
        if (quizQueue.isEmpty()) {
            if (reviewMode) {
                Toast.makeText(this, "当前分册暂无到期复习词，为你开启新词学习！", Toast.LENGTH_SHORT).show();
                quizQueue = repo.getLearnBatch(book, batch);
            }
            if (quizQueue.isEmpty()) {
                Toast.makeText(this, "该分册暂无单词，请先切换词书或导入词表", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        quizIndex = 0;
        paneLobby.setVisibility(View.GONE);
        paneQuiz.setVisibility(View.VISIBLE);
        renderCurrentQuizCard();
    }

    private void exitQuizToLobby() {
        paneQuiz.setVisibility(View.GONE);
        paneLobby.setVisibility(View.VISIBLE);
        refreshLobby();
    }

    private VocabRepository.VocabWord currentQuizWord() {
        if (quizIndex < 0 || quizIndex >= quizQueue.size()) return null;
        return quizQueue.get(quizIndex);
    }

    private void renderCurrentQuizCard() {
        VocabRepository.VocabWord cur = currentQuizWord();
        if (cur == null) {
            Toast.makeText(this, "本轮 " + quizQueue.size() + " 词闯关完成！", Toast.LENGTH_LONG).show();
            exitQuizToLobby();
            return;
        }
        quizAnswered = false;
        VocabRepository.WordProgress p = repo.getProgress(cur);

        tvQuizProgress.setText((quizIndex + 1) + " / " + quizQueue.size());
        btnQuizStar.setText(p.starred ? "★ 已收藏" : "☆ 收藏");
        tvQuizUnit.setText(cur.unit + (p.wrongCount > 0 ? " · 曾错" + p.wrongCount + "次" : ""));
        tvQuizWord.setText(cur.word);
        tvQuizPhonetic.setText(cur.phonetic.isEmpty() ? "（自定义词条）" : cur.phonetic);
        tvQuizPrompt.setText("先回想中文词义再选释义，想不起来可直接点下方「看答案」");

        btnQuizReveal.setVisibility(View.VISIBLE);
        cardQuizDetail.setVisibility(View.GONE);

        llQuizOptions.removeAllViews();
        List<VocabRepository.VocabWord> options = repo.buildQuizOptions(cur);
        for (VocabRepository.VocabWord opt : options) {
            MaterialButton btn = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText(opt.pos + " " + opt.meaning);
            btn.setAllCaps(false);
            btn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            btn.setTextSize(15f);
            btn.setTextColor(getColor(R.color.text_primary));
            btn.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.bg_card)));
            btn.setStrokeColor(ColorStateList.valueOf(getColor(R.color.divider)));
            btn.setStrokeWidth(dp(1));
            btn.setCornerRadius(dp(16));
            btn.setMinimumHeight(dp(56));
            btn.setPadding(dp(16), dp(12), dp(16), dp(12));
            btn.setTag(opt.key());

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            btn.setLayoutParams(lp);

            btn.setOnClickListener(v -> {
                if (quizAnswered) return;
                boolean ok = opt.key().equals(cur.key());
                revealAnswer(ok, btn);
            });
            llQuizOptions.addView(btn);
        }
        paneQuiz.smoothScrollTo(0, 0);
    }

    private void revealAnswer(boolean isCorrect, MaterialButton clickedBtn) {
        VocabRepository.VocabWord cur = currentQuizWord();
        if (cur == null) return;
        quizAnswered = true;
        btnQuizReveal.setVisibility(View.GONE);
        cardQuizDetail.setVisibility(View.VISIBLE);

        // 选项视觉 + ✓/✗ 双编码反馈
        for (int i = 0; i < llQuizOptions.getChildCount(); i++) {
            View child = llQuizOptions.getChildAt(i);
            if (!(child instanceof MaterialButton)) continue;
            MaterialButton b = (MaterialButton) child;
            String key = String.valueOf(b.getTag());
            if (key.equals(cur.key())) {
                b.setText("✓ " + b.getText());
                b.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.tile_green)));
                b.setStrokeColor(ColorStateList.valueOf(getColor(R.color.brand_primary)));
                b.setTextColor(getColor(R.color.ink));
            } else if (b == clickedBtn && !isCorrect) {
                b.setText("✗ " + b.getText());
                b.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.tile_coral)));
                b.setStrokeColor(ColorStateList.valueOf(getColor(R.color.on_tile_coral)));
                b.setTextColor(getColor(R.color.on_tile_coral));
            }
        }

        if (clickedBtn == null) {
            tvDetailVerdict.setText("已展示完整释义 · 请按记忆程度自评");
            tvDetailVerdict.setTextColor(getColor(R.color.on_tile_amber));
        } else if (isCorrect) {
            tvDetailVerdict.setText("✓ 回答正确 · 确认掌握度以推进艾宾浩斯周期");
            tvDetailVerdict.setTextColor(getColor(R.color.brand_primary));
        } else {
            tvDetailVerdict.setText("✗ 选错啦 · 建议点「不认识」加入错词池生成串文巩固");
            tvDetailVerdict.setTextColor(getColor(R.color.on_tile_coral));
        }

        tvDetailMeaning.setText(cur.pos + " " + cur.meaning);
        tvDetailTip.setText(cur.tip.isEmpty() ? "高频考点：结合真题语境记忆" : ("考研高频搭配 / 提示：" + cur.tip));
        tvDetailExample.setText(cur.exEn + "\n" + cur.exCn);
        speakWord(cur.word);
    }

    private void submitEval(int evalLevel) {
        VocabRepository.VocabWord cur = currentQuizWord();
        if (cur == null) return;
        VocabRepository.WordProgress p = repo.recordEval(cur, evalLevel);
        if (evalLevel == VocabRepository.EVAL_FORGOT) {
            Toast.makeText(this, "已加入错词池（下次可生成串文精读）", Toast.LENGTH_SHORT).show();
        } else if (evalLevel == VocabRepository.EVAL_KNOW) {
            int days = VocabRepository.EBBINGHAUS_DAYS[Math.min(p.stage, VocabRepository.EBBINGHAUS_DAYS.length - 1)];
            Toast.makeText(this, "艾宾浩斯已排期：" + Math.max(1, days) + " 天后复习", Toast.LENGTH_SHORT).show();
        }
        quizIndex++;
        renderCurrentQuizCard();
    }

    private void speakWord(String word) {
        if (ttsReady && tts != null && word != null && !word.trim().isEmpty()) {
            tts.speak(word, TextToSpeech.QUEUE_FLUSH, null, "vocab_" + word);
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}

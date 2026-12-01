package com.example.ashore.ui.tools;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.ashore.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 研岸 · 考研全科宝典与资源站：
 * 1. 全学科专业课核心知识库（计算机408 / 工学通信自控机械 / 生物生命科学 / 文科新传文学历史 / 法学法硕 / 教育学333 / 医学药学护理 / 经管金融 / 艺术设计）；
 * 2. 考研英语高频基础词 -> 高分替换词对照 + 遮盖自测；
 * 3. 考研数一 / 数二 / 数三核心公式速查 + 考研政治马原政经公式 & 选择题帽子词；
 * 4. 分方向视频课、上岸经验贴与官方链接（支持自定义收藏 + 浏览器直达）；
 * 5. 四科算分器 & A/B区国家线参考 + 词卡 + 全年 5 阶段路线图。
 */
public class KaoyanToolboxActivity extends AppCompatActivity {

    public static final String PREF_NAME = "ashore_toolbox";
    public static final String KEY_PREF_TRACK = "pref_track";
    private static final String KEY_CUSTOM_LINKS = "custom_links_json";
    private static final String KEY_MASK_REPLACE = "mask_replacements";

    private static final String[] MAJOR_TRACKS = {
            "全部方向", "计算机 408", "工学其他", "生物/生命科学",
            "文科综合", "法学/法硕", "教育学", "医学/药学/护理", "经管/金融", "艺术/设计"
    };
    private static final String[] RES_TRACKS = {
            "全部方向", "公共课通用", "计算机 408", "工学其他", "生物/生命科学",
            "文科综合", "法学/法硕", "教育学", "医学/药学/护理", "经管/金融", "艺术/设计"
    };
    private static final String[] KINDS = {
            "全部", "视频课", "上岸经验", "官方与工具", "我的收藏"
    };
    private static final String[] KB_SUBTABS = {
            "🎓 专业课知识", "✍️ 英语替换词", "📐 数一/数二公式", "🏛️ 政治公式/帽子"
    };
    private static final String[] MATH_FILTERS = {
            "全部", "数一专属", "数二高频", "通用高数", "线性代数", "概率统计"
    };
    private static final String[] POL_FILTERS = {
            "全部", "马原政经公式", "选择题帽子词", "马原哲学", "史纲时间轴", "思修与当代"
    };

    private static class ResourceItem {
        final long id;
        final String track, kind, title, desc, url;
        final boolean custom;

        ResourceItem(long id, String track, String kind, String title, String desc, String url, boolean custom) {
            this.id = id;
            this.track = track;
            this.kind = kind;
            this.title = title;
            this.desc = desc;
            this.url = url;
            this.custom = custom;
        }
    }

    private static class KnowledgeCard {
        final String track, tag, title, body;

        KnowledgeCard(String track, String tag, String title, String body) {
            this.track = track;
            this.tag = tag;
            this.title = title;
            this.body = body;
        }
    }

    private static class WordReplaceItem {
        final String basic, pro, cn, example;

        WordReplaceItem(String basic, String pro, String cn, String example) {
            this.basic = basic;
            this.pro = pro;
            this.cn = cn;
            this.example = example;
        }
    }

    private static class NationalLine {
        final String name;
        final int totalA, s100A, s150A, totalB, s100B, s150B;
        final boolean single300;

        NationalLine(String name, int totalA, int s100A, int s150A,
                     int totalB, int s100B, int s150B, boolean single300) {
            this.name = name;
            this.totalA = totalA;
            this.s100A = s100A;
            this.s150A = s150A;
            this.totalB = totalB;
            this.s100B = s100B;
            this.s150B = s150B;
            this.single300 = single300;
        }
    }

    private static final NationalLine[] LINES = {
            new NationalLine("工学", 273, 37, 56, 263, 34, 51, false),
            new NationalLine("理学", 288, 41, 62, 278, 38, 57, false),
            new NationalLine("经济学", 338, 47, 71, 328, 44, 66, false),
            new NationalLine("管理学", 347, 49, 74, 337, 46, 69, false),
            new NationalLine("法学", 331, 46, 69, 321, 43, 65, false),
            new NationalLine("文学", 365, 55, 83, 355, 52, 78, false),
            new NationalLine("教育学", 350, 51, 153, 340, 48, 144, true),
            new NationalLine("医学", 304, 43, 129, 294, 40, 120, true),
            new NationalLine("艺术学", 362, 40, 60, 352, 37, 56, false)
    };

    private static final String[][] VOCAB_LIST = {
            {"pivotal", "/ˈpɪvətl/", "adj. 关键的，中枢的\n💡 作文替换 important / key"},
            {"maintain", "/meɪnˈteɪn/", "v. 坚称，主张；维持（熟词僻义高频）\n💡 替换 think / hold that"},
            {"undermine", "/ˌʌndəˈmaɪn/", "v. 逐渐削弱，破坏\n💡 阅读负向高频，替换 weaken"},
            {"bolster", "/ˈbəʊlstə/", "v. 支持，巩固，增强\n💡 正向词替换 support / strengthen"},
            {"address", "/əˈdres/", "v. 设法解决，处理；发表演说\n💡 熟词僻义：address the issue"},
            {"ubiquitous", "/juːˈbɪkwɪtəs/", "adj. 无处不在的，普遍存在的\n💡 科技话题大作文神器"},
            {"exacerbate", "/ɪɡˈzæsəbeɪt/", "v. 使恶化，加剧\n💡 问题分析段替换 make worse"},
            {"mitigate", "/ˈmɪtɪɡeɪt/", "v. 缓和，减轻\n💡 对策段：mitigate negative impact"},
            {"foster", "/ˈfɒstə/", "v. 培养，促进，助长\n💡 foster innovation / cooperation"},
            {"scrutiny", "/ˈskruːtəni/", "n. 详细检查，严格审视\n💡 under close scrutiny"},
            {"plausible", "/ˈplɔːzəbl/", "adj. 貌似合理的，有道理的\n💡 阅读态度题高频干扰辨析"},
            {"discrepancy", "/dɪˈskrepənsi/", "n. 差异，不一致，矛盾\n💡 图表作文替换 difference"},
            {"indispensable", "/ˌɪndɪˈspensəbl/", "adj. 不可或缺的\n💡 作文高分替换 very necessary"},
            {"pragmatic", "/præɡˈmætɪk/", "adj. 务实的，实用主义的\n💡 阅读观点评价词"},
            {"yield", "/jiːld/", "v. 产生（效益/结果）；屈服\n💡 熟词僻义：yield tangible fruit"},
            {"warrant", "/ˈwɒrənt/", "v. 使有必要，值得；n. 授权令\n💡 熟词僻义：warrant close attention"}
    };

    private static final String[][] ROADMAP = {
            {"3-6月 基础打底", "【基础打底期（3月-6月）】\n• 英语：每日背词 80~100 个 + 攻克长难句语法\n• 数学/业务课一：系统过完教材基础概念与课后例题\n• 专业课：通读指定参考书，搭建章节框架导图\n• 择校：上研招网核对考试科目、近年复试线与保护一志愿情况"},
            {"7-8月 暑假强化", "【暑假强化期（7月-8月）】\n• 数学/核心专业课：集中刷完强化网课 + 一本主流习题集\n• 英语：开始精读近 15 年真题阅读，逐句弄懂错因与干扰项\n• 政治：启动马原/史纲强化课，同步刷 1000 题选择题\n• 专业课：开始按章节整理自己的高频背诵笔记"},
            {"9-10月 真题攻坚", "【真题攻坚期（9月-10月）】\n• 全科：按考试时段限时刷近 10~15 年真题并建错题本\n• 英语：攻克小三门（新题型/翻译/完形），准备个人大小作文框架\n• 政治：二刷错题 + 跟进当年时政与重要会议考点\n• 网报提醒：9 月下旬预报名，10 月正式网报务必核对考点代码"},
            {"11月 模拟冲刺", "【模拟冲刺期（11月）】\n• 数学/专业课：每周至少 2 套全真限时模拟，打磨时间分配\n• 英语：每周亲手默写 2 篇大小作文，清零拼写与三单语法错\n• 政治：刷模拟卷选择题，吃透每个错题选项\n• 网上确认：按报考点要求准时完成材料与照片审核"},
            {"12月 考前押题", "【押题上考场（12月）】\n• 政治：背诵冲刺押题大题框架（关键词+结合材料作答）\n• 全科：回归错题本与核心词/公式，稳心态不抠偏题怪题\n• 生物钟：严格按上午 8:30 / 下午 14:00 做题保持手感\n• 考前准备：打印准考证、提前踩点考场、检查身份证与文具"}
    };

    private SharedPreferences sp;
    private String selectedMajorTrack = "计算机 408";
    private String selectedResTrack = "全部方向";
    private String selectedKind = "全部";
    private int mainTabIdx = 0; // 0=宝典公式, 1=视频经验, 2=算分路线
    private int kbSubTabIdx = 0; // 0=专业课, 1=英语替换, 2=数一数二, 3=政治公式
    private String selectedMathFilter = "全部";
    private String selectedPolFilter = "全部";
    private boolean maskReplacements = false;

    private int selectedLineIdx = 0;
    private boolean zoneA = true;
    private int vocabIdx = 0;
    private boolean vocabRevealed = false;
    private int roadmapIdx = 0;

    private TextView tvSubtitle, tvGlobalTrackLabel;
    private MaterialButton btnTabKnowledge, btnTabResources, btnTabTools;
    private ScrollView paneKnowledge, paneResources, paneTools;

    private LinearLayout llKbSubtabs, llKbSubfilters, llKbCards;
    private TextView tvKbHint;

    private LinearLayout llTrackChips, llKindChips, llResourceList;
    private TextView tvResCount;

    private TextView btnPickCategory, btnToggleZone, tvCalcTotal, tvCalcStatus, tvCalcLineRef;
    private TextView tvSbPol, tvSbEng, tvSbMath, tvSbMajor;
    private SeekBar sbPol, sbEng, sbMath, sbMajor;
    private EditText etSbPol, etSbEng, etSbMath, etSbMajor;
    private boolean syncingScoreInputs = false;
    private TextView tvVocabIndex, tvVocabWord, tvVocabPh, tvVocabMeaning;
    private LinearLayout llRoadmapChips;
    private TextView tvRoadmapBody;

    public static String getSavedTrackLabel(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        String t = p.getString(KEY_PREF_TRACK, "计算机 408");
        return "全部方向".equals(t)
                ? "408 / 生物 / 文科 / 医学 / 经管全学科公式与视频"
                : "当前方向：" + t + " · 含专业课知识、数一/数二与视频";
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_kaoyan_toolbox);
        sp = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        selectedMajorTrack = sp.getString(KEY_PREF_TRACK, "计算机 408");
        selectedResTrack = selectedMajorTrack;
        maskReplacements = sp.getBoolean(KEY_MASK_REPLACE, false);

        tvSubtitle = findViewById(R.id.tv_tb_subtitle);
        tvGlobalTrackLabel = findViewById(R.id.tv_global_track_label);
        btnTabKnowledge = findViewById(R.id.btn_tab_knowledge);
        btnTabResources = findViewById(R.id.btn_tab_resources);
        btnTabTools = findViewById(R.id.btn_tab_tools);
        paneKnowledge = findViewById(R.id.pane_knowledge);
        paneResources = findViewById(R.id.pane_resources);
        paneTools = findViewById(R.id.pane_tools);

        llKbSubtabs = findViewById(R.id.ll_kb_subtabs);
        llKbSubfilters = findViewById(R.id.ll_kb_subfilters);
        llKbCards = findViewById(R.id.ll_kb_cards);
        tvKbHint = findViewById(R.id.tv_kb_hint);

        llTrackChips = findViewById(R.id.ll_track_chips);
        llKindChips = findViewById(R.id.ll_kind_chips);
        llResourceList = findViewById(R.id.ll_resource_list);
        tvResCount = findViewById(R.id.tv_res_count);

        btnPickCategory = findViewById(R.id.btn_pick_category);
        btnToggleZone = findViewById(R.id.btn_toggle_zone);
        tvCalcTotal = findViewById(R.id.tv_calc_total);
        tvCalcStatus = findViewById(R.id.tv_calc_status);
        tvCalcLineRef = findViewById(R.id.tv_calc_line_ref);
        tvSbPol = findViewById(R.id.tv_sb_pol);
        tvSbEng = findViewById(R.id.tv_sb_eng);
        tvSbMath = findViewById(R.id.tv_sb_math);
        tvSbMajor = findViewById(R.id.tv_sb_major);
        sbPol = findViewById(R.id.sb_pol);
        sbEng = findViewById(R.id.sb_eng);
        sbMath = findViewById(R.id.sb_math);
        sbMajor = findViewById(R.id.sb_major);
        etSbPol = findViewById(R.id.et_sb_pol);
        etSbEng = findViewById(R.id.et_sb_eng);
        etSbMath = findViewById(R.id.et_sb_math);
        etSbMajor = findViewById(R.id.et_sb_major);

        tvVocabIndex = findViewById(R.id.tv_vocab_index);
        tvVocabWord = findViewById(R.id.tv_vocab_word);
        tvVocabPh = findViewById(R.id.tv_vocab_ph);
        tvVocabMeaning = findViewById(R.id.tv_vocab_meaning);
        llRoadmapChips = findViewById(R.id.ll_roadmap_chips);
        tvRoadmapBody = findViewById(R.id.tv_roadmap_body);

        findViewById(R.id.btn_tb_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_tb_add_link).setOnClickListener(v -> showAddCustomLinkDialog());
        findViewById(R.id.btn_global_track_picker).setOnClickListener(v -> showGlobalTrackPicker());

        btnTabKnowledge.setOnClickListener(v -> switchMainTab(0));
        btnTabResources.setOnClickListener(v -> switchMainTab(1));
        btnTabTools.setOnClickListener(v -> switchMainTab(2));

        initToolsListeners();
        updateGlobalTrackUi();
        switchMainTab(0);
        renderKbSubtabs();
        renderKbContent();
        renderTrackChips();
        renderKindChips();
        renderResourceList();
        renderVocabCard();
        renderRoadmap();
        recalcScore();
    }

    private void showGlobalTrackPicker() {
        int curIdx = 0;
        for (int i = 0; i < MAJOR_TRACKS.length; i++) {
            if (MAJOR_TRACKS[i].equals(selectedMajorTrack)) {
                curIdx = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("选择你的考研专业方向")
                .setSingleChoiceItems(MAJOR_TRACKS, curIdx, (dialog, which) -> {
                    selectedMajorTrack = MAJOR_TRACKS[which];
                    selectedResTrack = selectedMajorTrack;
                    sp.edit().putString(KEY_PREF_TRACK, selectedMajorTrack).apply();
                    updateGlobalTrackUi();
                    renderKbContent();
                    renderTrackChips();
                    renderResourceList();
                    dialog.dismiss();
                    Toast.makeText(this, "已切换方向：" + selectedMajorTrack, Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void updateGlobalTrackUi() {
        tvGlobalTrackLabel.setText("🎯 当前方向：" + selectedMajorTrack + "（已同步专业课知识与视频）");
        tvSubtitle.setText("全学科专业课 · 英语替换 · 数一数二 · 政治公式");
    }

    private void switchMainTab(int idx) {
        mainTabIdx = idx;
        paneKnowledge.setVisibility(idx == 0 ? View.VISIBLE : View.GONE);
        paneResources.setVisibility(idx == 1 ? View.VISIBLE : View.GONE);
        paneTools.setVisibility(idx == 2 ? View.VISIBLE : View.GONE);

        int activeBg = getColor(R.color.brand_accent);
        int activeText = getColor(R.color.ink);
        int idleBg = getColor(R.color.ink_soft);
        int idleText = getColor(R.color.on_ink);

        MaterialButton[] btns = {btnTabKnowledge, btnTabResources, btnTabTools};
        for (int i = 0; i < btns.length; i++) {
            boolean active = (i == idx);
            btns[i].setBackgroundTintList(ColorStateList.valueOf(active ? activeBg : idleBg));
            btns[i].setTextColor(active ? activeText : idleText);
        }
    }

    /* ==================== 页面 1：专业课知识 + 英语替换 + 数一数二公式 + 政治公式 ==================== */

    private void renderKbSubtabs() {
        llKbSubtabs.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < KB_SUBTABS.length; i++) {
            final int idx = i;
            boolean active = (idx == kbSubTabIdx);
            TextView chip = new TextView(this);
            chip.setText(KB_SUBTABS[i]);
            chip.setTextSize(12.5f);
            chip.setPadding(Math.round(13 * d), Math.round(7 * d), Math.round(13 * d), Math.round(7 * d));
            chip.setBackgroundResource(active ? R.drawable.bg_hero : R.drawable.bg_card);
            chip.setTextColor(getColor(active ? R.color.on_ink : R.color.text_primary));
            if (active) chip.setTypeface(null, Typeface.BOLD);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Math.round(8 * d);
            chip.setOnClickListener(v -> {
                kbSubTabIdx = idx;
                renderKbSubtabs();
                renderKbContent();
            });
            llKbSubtabs.addView(chip, lp);
        }
    }

    private void renderKbContent() {
        llKbSubfilters.removeAllViews();
        llKbCards.removeAllViews();
        float d = getResources().getDisplayMetrics().density;

        if (kbSubTabIdx == 0) {
            // 专业课核心知识（按 9 大考研方向筛选）
            for (final String track : MAJOR_TRACKS) {
                boolean active = track.equals(selectedMajorTrack);
                TextView c = makeSubChip(track, active, d);
                c.setOnClickListener(v -> {
                    selectedMajorTrack = track;
                    selectedResTrack = track;
                    sp.edit().putString(KEY_PREF_TRACK, track).apply();
                    updateGlobalTrackUi();
                    renderTrackChips();
                    renderResourceList();
                    renderKbContent();
                });
                llKbSubfilters.addView(c, chipMargin(d));
            }
            List<KnowledgeCard> list = new ArrayList<>();
            boolean showAllTracks = "全部方向".equals(selectedMajorTrack) || "公共课通用".equals(selectedMajorTrack);
            for (KnowledgeCard k : presetMajorKnowledge()) {
                if (showAllTracks || k.track.equals(selectedMajorTrack)) {
                    list.add(k);
                }
            }
            if (list.isEmpty()) {
                list.addAll(presetMajorKnowledge());
            }
            tvKbHint.setText("当前方向「" + (showAllTracks ? "全部专业方向" : selectedMajorTrack) + "」共 " + list.size() + " 条核心考点 · 点击任意卡片可一键复制");
            for (KnowledgeCard k : list) {
                llKbCards.addView(buildKnowledgeCardView(k.track, k.tag, k.title, k.body, d), cardMargin(d));
            }
        } else if (kbSubTabIdx == 1) {
            // 英语高频基础词 -> 高分替换词对照
            TextView toggleBtn = makeSubChip(maskReplacements ? "显示全部高分替换词" : "开启遮盖自测（记忆状态）", maskReplacements, d);
            toggleBtn.setOnClickListener(v -> {
                maskReplacements = !maskReplacements;
                sp.edit().putBoolean(KEY_MASK_REPLACE, maskReplacements).apply();
                renderKbContent();
            });
            llKbSubfilters.addView(toggleBtn, chipMargin(d));

            List<WordReplaceItem> reps = presetWordReplacements();
            tvKbHint.setText("共 " + reps.size() + " 组考研英语大/小作文提分替换词 · 点击卡片可复制替换词与例句");
            for (WordReplaceItem r : reps) {
                llKbCards.addView(buildReplacementCardView(r, d), cardMargin(d));
            }
        } else if (kbSubTabIdx == 2) {
            // 数一 / 数二 / 数三核心公式
            for (final String f : MATH_FILTERS) {
                boolean active = f.equals(selectedMathFilter);
                TextView c = makeSubChip(f, active, d);
                c.setOnClickListener(v -> {
                    selectedMathFilter = f;
                    renderKbContent();
                });
                llKbSubfilters.addView(c, chipMargin(d));
            }
            List<KnowledgeCard> list = new ArrayList<>();
            for (KnowledgeCard m : presetMathFormulas()) {
                if ("全部".equals(selectedMathFilter) || m.track.equals(selectedMathFilter)) {
                    list.add(m);
                }
            }
            tvKbHint.setText("数一/数二/数三核心公式（已筛选 " + list.size() + " 条）· 点击卡片可复制公式");
            for (KnowledgeCard m : list) {
                llKbCards.addView(buildKnowledgeCardView(m.track, m.tag, m.title, m.body, d), cardMargin(d));
            }
        } else {
            // 政治马原政经公式 & 选择题帽子词 & 模板
            for (final String p : POL_FILTERS) {
                boolean active = p.equals(selectedPolFilter);
                TextView c = makeSubChip(p, active, d);
                c.setOnClickListener(v -> {
                    selectedPolFilter = p;
                    renderKbContent();
                });
                llKbSubfilters.addView(c, chipMargin(d));
            }
            List<KnowledgeCard> list = new ArrayList<>();
            for (KnowledgeCard p : presetPoliticsKnowledge()) {
                if ("全部".equals(selectedPolFilter) || p.track.equals(selectedPolFilter)) {
                    list.add(p);
                }
            }
            tvKbHint.setText("考研政治核心公式、帽子词与大题模板（共 " + list.size() + " 条）· 点击卡片可复制");
            for (KnowledgeCard p : list) {
                llKbCards.addView(buildKnowledgeCardView(p.track, p.tag, p.title, p.body, d), cardMargin(d));
            }
        }
    }

    private TextView makeSubChip(String text, boolean active, float d) {
        TextView chip = new TextView(this);
        chip.setText(text);
        chip.setTextSize(11.5f);
        chip.setPadding(Math.round(11 * d), Math.round(5 * d), Math.round(11 * d), Math.round(5 * d));
        chip.setBackgroundResource(active ? R.drawable.bg_tile_amber : R.drawable.bg_tile_green);
        chip.setTextColor(getColor(active ? R.color.on_tile_amber : R.color.on_tile_green));
        if (active) chip.setTypeface(null, Typeface.BOLD);
        return chip;
    }

    private LinearLayout.LayoutParams chipMargin(float d) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Math.round(7 * d);
        return lp;
    }

    private LinearLayout.LayoutParams cardMargin(float d) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(10 * d);
        return lp;
    }

    private View buildKnowledgeCardView(String badge1, String badge2, String title, String body, float d) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setElevation(2 * d);
        int pad = Math.round(14 * d);
        card.setPadding(pad, pad, pad, pad);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);

        TextView t1 = new TextView(this);
        t1.setText(badge1);
        t1.setTextSize(10.5f);
        t1.setTextColor(getColor(R.color.on_tile_green));
        t1.setBackgroundResource(R.drawable.bg_tile_green);
        t1.setPadding(Math.round(8 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));

        TextView t2 = new TextView(this);
        t2.setText(badge2);
        t2.setTextSize(10.5f);
        t2.setTextColor(getColor(R.color.on_tile_amber));
        t2.setBackgroundResource(R.drawable.bg_tile_amber);
        t2.setPadding(Math.round(8 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));
        LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b2Lp.leftMargin = Math.round(6 * d);

        top.addView(t1);
        top.addView(t2, b2Lp);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextSize(14.5f);
        tvTitle.setTextColor(getColor(R.color.ink));
        tvTitle.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = Math.round(8 * d);

        TextView tvBody = new TextView(this);
        tvBody.setText(body);
        tvBody.setTextSize(12.5f);
        tvBody.setTextColor(getColor(R.color.text_primary));
        tvBody.setLineSpacing(Math.round(3 * d), 1f);
        tvBody.setBackgroundColor(0xFFF8F9F6);
        tvBody.setPadding(Math.round(10 * d), Math.round(9 * d), Math.round(10 * d), Math.round(9 * d));
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = Math.round(7 * d);

        card.addView(top);
        card.addView(tvTitle, titleLp);
        card.addView(tvBody, bodyLp);
        card.setOnClickListener(v -> copyToClipboard(title + "\n" + body));
        return card;
    }

    private View buildReplacementCardView(WordReplaceItem r, float d) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setElevation(2 * d);
        int pad = Math.round(14 * d);
        card.setPadding(pad, pad, pad, pad);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView tvBasic = new TextView(this);
        tvBasic.setText(r.basic);
        tvBasic.setTextSize(12.5f);
        tvBasic.setTextColor(getColor(R.color.on_tile_coral));
        tvBasic.setBackgroundColor(getColor(R.color.tile_coral));
        tvBasic.setPaintFlags(tvBasic.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        tvBasic.setPadding(Math.round(8 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));

        TextView tvArrow = new TextView(this);
        tvArrow.setText("  ➔  " + r.cn);
        tvArrow.setTextSize(12f);
        tvArrow.setTextColor(getColor(R.color.text_secondary));
        tvArrow.setTypeface(null, Typeface.BOLD);

        row.addView(tvBasic);
        row.addView(tvArrow);

        final boolean[] peeked = {false};
        TextView tvPro = new TextView(this);
        tvPro.setText(maskReplacements ? "【已遮盖：轻触本卡临时偷看 / 长按复制】" : r.pro);
        tvPro.setTextSize(14f);
        tvPro.setTextColor(getColor(R.color.ink));
        tvPro.setTypeface(null, Typeface.BOLD);
        tvPro.setBackgroundResource(R.drawable.bg_tile_green);
        tvPro.setPadding(Math.round(10 * d), Math.round(7 * d), Math.round(10 * d), Math.round(7 * d));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = Math.round(8 * d);

        TextView tvEx = new TextView(this);
        tvEx.setText("例句：" + r.example);
        tvEx.setTextSize(13f);
        tvEx.setTextColor(getColor(R.color.text_secondary));
        tvEx.setLineSpacing(Math.round(2 * d), 1f);
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eLp.topMargin = Math.round(6 * d);

        card.addView(row);
        card.addView(tvPro, pLp);
        card.addView(tvEx, eLp);
        card.setOnClickListener(v -> {
            if (maskReplacements) {
                peeked[0] = !peeked[0];
                tvPro.setText(peeked[0] ? r.pro : "【已遮盖：轻触本卡临时偷看 / 长按复制】");
            } else {
                copyToClipboard(r.basic + " -> " + r.pro + "\n" + r.example);
            }
        });
        card.setOnLongClickListener(v -> {
            copyToClipboard(r.basic + " -> " + r.pro + "\n" + r.example);
            return true;
        });
        return card;
    }

    private void copyToClipboard(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("ashore_note", text));
            Toast.makeText(this, "已复制到剪贴板", Toast.LENGTH_SHORT).show();
        }
    }

    private List<KnowledgeCard> presetMajorKnowledge() {
        List<KnowledgeCard> list = new ArrayList<>();
        // 计算机 408
        list.add(new KnowledgeCard("计算机 408", "数据结构", "经典排序时间/空间/稳定性速记",
                "• 稳定排序：插冒归基（直插 / 冒泡 / 归并 / 基数）\n• 不稳定：选希快堆（选择 / 希尔 / 快排 / 堆排）\n• 均 O(n log n)：快排(空间 O(log n))、归并(O(n))、堆排(O(1))\n• 快排最坏 O(n²)；堆排建堆 O(n)，Top-K 必用"));
        list.add(new KnowledgeCard("计算机 408", "数据结构", "二叉树、哈夫曼与图高频结论",
                "• 任意二叉树：n₀ = n₂ + 1；哈夫曼树无度为 1 结点，WPL 最小\n• 最短路径：Dijkstra（非负权）/ Floyd（O(V³) 可负权无负环）\n• 最小生成树：Prim（稠密图 O(V²)）/ Kruskal（稀疏图 O(E log E)）"));
        list.add(new KnowledgeCard("计算机 408", "计组原理", "Cache 组相联、IEEE 754 与流水线",
                "• 组相联主存地址：[Tag 标记 | 组号 Index | 块内偏移 Offset]\n• IEEE 754 单精度(32位)：1符号 + 8阶码(偏置127) + 23尾数(隐含1)\n• 流水线吞吐率 TP = n/(k+n-1)Δt；加速比 S = kn/(k+n-1)"));
        list.add(new KnowledgeCard("计算机 408", "操作系统", "死锁四条件、PV 同步与页面置换",
                "• 死锁 4 条件：互斥、占有并等待、不可剥夺、循环等待\n• 生产者-消费者：先 P(empty/full) 同步信号量，再 P(mutex) 防死锁\n• Belady 异常仅出现在 FIFO；LRU/OPT 属堆栈算法无异常"));
        list.add(new KnowledgeCard("计算机 408", "计算机网络", "TCP 握手挥手、拥塞控制与 CIDR",
                "• 三次握手防失效连接请求滞留；四次挥手 TIME_WAIT 等 2MSL\n• 拥塞控制：慢开始→ssthresh 转拥塞避免(+1)→超时 cwnd=1；3-ACK 快重传+快恢复\n• CIDR 可分配主机数 = 2^(32-前缀) - 2"));

        // 工学其他
        list.add(new KnowledgeCard("工学其他", "信号与系统", "三大变换性质与奈奎斯特采样定理",
                "• 时域卷积 ⇔ 频域相乘；奈奎斯特采样：f_s ≥ 2 f_max\n• 拉普拉斯初值 f(0+) = lim(s→∞) sF(s)；终值 f(∞) = lim(s→0) sF(s)\n• 因果稳定：s 平面极点在左半平面，z 平面极点在单位圆内"));
        list.add(new KnowledgeCard("工学其他", "自动控制原理", "劳斯判据、梅森公式与 PID 作用",
                "• 劳斯判据：特征方程同号且劳斯表首列全 > 0\n• PID：P 提速减静差；I 消除稳态误差但降稳定裕度；D 增阻尼减超调"));
        list.add(new KnowledgeCard("工学其他", "电路/机械/材力", "戴维南等效、自由度与弯曲应力",
                "• 戴维南等效：开路电压 U_oc 串联除源等效电阻 R_eq\n• 平面机构自由度 F = 3n - 2P_L - P_H（留意复合铰链/虚约束）\n• 梁弯曲正应力：σ = M·y / I_z"));

        // 生物 / 生命科学
        list.add(new KnowledgeCard("生物/生命科学", "生物化学", "糖酵解 & TCA 限速酶与 ATP 核算",
                "• 糖酵解 3 限速酶：己糖激酶(HK)、PFK-1(最关键)、丙酮酸激酶(PK)\n• TCA 循环 3 限速酶：柠檬酸合酶、异柠檬酸脱氢酶、α-酮戊二酸脱氢酶系\n• 1 分子葡萄糖彻底有氧氧化：产 30 或 32 ATP（NADH≈2.5, FADH₂≈1.5）"));
        list.add(new KnowledgeCard("生物/生命科学", "生物化学", "米氏方程与酶可逆抑制类型",
                "• 米氏方程：v = V_max[S]/(K_m+[S])，K_m 越小亲和力越高\n• 竞争性抑制：K_m↑，V_max 不变；非竞争性：K_m 不变，V_max↓\n• 反竞争性抑制：K_m 与 V_max 同比例下降"));
        list.add(new KnowledgeCard("生物/生命科学", "细胞与分子", "细胞周期调控、乳糖操纵子与遗传平衡",
                "• 细胞周期：CDK-Cyclin 调控（MPF = CDK1+Cyclin B 驱动 G2→M）\n• 乳糖操纵子：无乳糖阻遏蛋白关停；低糖时 cAMP-CAP 正调控激活\n• 哈迪-温伯格平衡：p+q=1，p²+2pq+q²=1"));

        // 文科综合
        list.add(new KnowledgeCard("文科综合", "新闻传播学", "传播学五大经典效果理论速背",
                "• 议程设置（麦库姆斯/肖）：决定受众“想什么”而非“怎么想”\n• 沉默的螺旋（诺依曼）：怕孤立导致优势意见更响、少数沉默\n• 使用与满足（卡茨）、培养理论（格伯纳）、知沟假说（蒂奇纳）"));
        list.add(new KnowledgeCard("文科综合", "文学与历史", "文学四要素 & 古代官制赋税脉络",
                "• 艾布拉姆斯文学四要素：世界(模仿)、作者(表现)、作品(本体)、读者(接受)\n• 中枢官制：三公九卿→三省六部→二府三司→内阁→军机处\n• 赋税演变：租庸调→两税法→一条鞭法→摊丁入亩"));

        // 法学 / 法硕
        list.add(new KnowledgeCard("法学/法硕", "刑法 & 民法", "正当防卫、停止形态与善意取得要件",
                "• 未遂（意志以外原因/欲达而不能）vs 中止（自动放弃/能达而不欲）\n• 法律行为四类效力：有效、无效、可撤销、效力待定\n• 善意取得 4 要件：无权处分 + 受让人善意 + 合理价格 + 已登记/交付"));

        // 教育学
        list.add(new KnowledgeCard("教育学", "333 / 311 教综", "教学原则口诀 & 中外名家核心思想",
                "• 教学原则口诀「冯巩找阴凉寻思理直发」：巩固/因材施教/量力/循序渐进/启发/理论联系实际/直观/科学性与思想性统一\n• 赫尔巴特传统三中心（教师/教材/课堂）vs 杜威现代三中心（儿童/活动/经验）\n• 皮亚杰认知四阶段；维果茨基“最近发展区”"));

        // 医学 / 药学 / 护理
        list.add(new KnowledgeCard("医学/药学/护理", "306 西综/药护", "电位机制、呼衰分型与半衰期公式",
                "• 静息电位：K⁺ 外流；动作电位去极化：Na⁺ 快速内流\n• I 型呼衰 PaO₂<60；II 型呼衰 PaO₂<60 且 PaCO₂>50（低流量吸氧）\n• 药代半衰期 t₁/₂ = 0.693/k，5 个半衰期达稳态；护理程序五步：评诊计施评"));

        // 经管 / 金融
        list.add(new KnowledgeCard("经管/金融", "宏微观/431/管综", "消费者均衡、CAPM 与假言逻辑等价",
                "• 消费者均衡 MRS₁₂=P₁/P₂；完全竞争长期 P=MR=LMC=LAC最低\n• CAPM：E(R_i)=R_f+β_i[E(R_m)-R_f]；央行三大工具：公开市场/再贴现/准备金率\n• 管综假言等价：A→B ≡ ¬A∨B ≡ ¬B→¬A；矛盾：A∧¬B"));

        // 艺术 / 设计
        list.add(new KnowledgeCard("艺术/设计", "艺概 & 设计史", "艺术本质诸说与包豪斯三大原则",
                "• 艺术本质：模仿说、表现说、形式说（有意味的形式）、符号说、艺术生产论\n• 现代设计史：工艺美术→新艺术→包豪斯→国际主义→后现代\n• 包豪斯主张：艺术与技术新统一；设计为人而非产品；形式追随功能"));
        return list;
    }

    private List<WordReplaceItem> presetWordReplacements() {
        List<WordReplaceItem> list = new ArrayList<>();
        list.add(new WordReplaceItem("think / believe", "maintain / contend / subscribe to the view that", "认为，主张",
                "Many scholars maintain that self-discipline is indispensable."));
        list.add(new WordReplaceItem("important", "pivotal / paramount / indispensable / vital", "至关重要的",
                "Critical thinking plays a pivotal role in academic research."));
        list.add(new WordReplaceItem("very / very much", "profoundly / exceedingly / overwhelmingly", "非常，极其",
                "AI has profoundly reshaped modern learning habits."));
        list.add(new WordReplaceItem("many / a lot of", "a myriad of / an array of / a substantial number of", "大量的",
                "Graduates face an array of career opportunities today."));
        list.add(new WordReplaceItem("good / beneficial", "conducive / rewarding / advantageous", "有益的",
                "Regular reflection is highly conducive to long-term memory."));
        list.add(new WordReplaceItem("bad / harmful", "detrimental / adverse / deleterious", "有害的",
                "Short-video addiction exerts a detrimental effect on focus."));
        list.add(new WordReplaceItem("make worse", "exacerbate / aggravate / intensify", "加剧，恶化",
                "Blind anxiety will only exacerbate exam stress."));
        list.add(new WordReplaceItem("solve / deal with", "address / tackle / grapple with / alleviate", "解决，缓解",
                "Concerted efforts are needed to address this pressing issue."));
        list.add(new WordReplaceItem("use / take advantage", "harness / leverage / capitalize on", "充分利用",
                "We should capitalize on technology rather than rely blindly on it."));
        list.add(new WordReplaceItem("cause / lead to", "give rise to / trigger / engender", "引发，导致",
                "Rapid urbanization has given rise to ecological challenges."));
        list.add(new WordReplaceItem("increase / grow", "surge / escalate / witness a marked rise", "激增，显著上升",
                "Online learning has witnessed a marked rise in recent years."));
        list.add(new WordReplaceItem("decrease / drop", "plummet / dwindle / diminish / curb", "骤降，抑制",
                "Effective policies have curbed unnecessary energy waste."));
        list.add(new WordReplaceItem("promote / encourage", "foster / propel / bolster / cultivate", "促进，培养",
                "Cross-cultural dialogue fosters mutual understanding."));
        list.add(new WordReplaceItem("common / everywhere", "ubiquitous / prevalent / pervasive", "普遍的，无处不在",
                "Smart devices have become ubiquitous in daily study."));
        list.add(new WordReplaceItem("nowadays", "in this contemporary era", "当今时代",
                "In this contemporary era, lifelong learning is essential."));
        list.add(new WordReplaceItem("because of", "owing to / attributable to / stem from", "归因于",
                "Such remarkable progress is largely attributable to perseverance."));
        return list;
    }

    private List<KnowledgeCard> presetMathFormulas() {
        List<KnowledgeCard> list = new ArrayList<>();
        list.add(new KnowledgeCard("通用高数", "数一/二/三通用", "常用等价无穷小（含三阶）",
                "x→0：sin x ~ tan x ~ ln(1+x) ~ e^x-1 ~ x；1-cos x ~ 1/2 x²\n(1+x)^α - 1 ~ αx；a^x - 1 ~ x ln a\nx - sin x ~ 1/6 x³；tan x - x ~ 1/3 x³；x - ln(1+x) ~ 1/2 x²"));
        list.add(new KnowledgeCard("通用高数", "数一/二/三通用", "必背泰勒展开（x → 0）",
                "e^x = 1 + x + x²/2! + x³/3! + o(x³)\nsin x = x - x³/6 + o(x³)；cos x = 1 - x²/2 + x⁴/24 + o(x⁴)\nln(1+x) = x - x²/2 + x³/3 + o(x³)；1/(1-x) = 1+x+x²+x³+o(x³)"));
        list.add(new KnowledgeCard("通用高数", "数一/二/三通用", "中值定理辅助函数构造",
                "f'(x)+k·f(x)=0 ⇒ F(x)=e^(kx)f(x)\nf'(x)+g'(x)f(x)=0 ⇒ F(x)=e^(g(x))f(x)\nx·f'(x)+n·f(x)=0 ⇒ F(x)=x^n·f(x)\nf'/f = g'/g ⇒ F(x)=f(x)/g(x)"));
        list.add(new KnowledgeCard("数二高频", "数二必考 / 数一通用", "华里士点火公式 & 区间再现",
                "∫[0,π/2] sin^n(x)dx = ∫[0,π/2] cos^n(x)dx\nn偶：(n-1)/n···1/2·π/2；n奇：(n-1)/n···2/3·1\n区间再现：∫[a,b] f(x)dx = ∫[a,b] f(a+b-x)dx"));
        list.add(new KnowledgeCard("数二高频", "数二高频 / 数一通用", "一阶线性 & 二阶常系数微分方程",
                "y'+P(x)y=Q(x) ⇒ y = e^(-∫Pdx)[∫Q·e^(∫Pdx)dx + C]\ny''+py'+qy=0：实不等 C₁e^(r₁x)+C₂e^(r₂x)；重根 (C₁+C₂x)e^(rx)\n共轭复根 α±iβ：e^(αx)(C₁cosβx + C₂sinβx)"));
        list.add(new KnowledgeCard("数二高频", "数二高频重点", "旋转体体积 / 弧长 / 曲率 / 形心",
                "绕 x 轴：V_x = π∫y²dx；绕 y 轴柱壳法：V_y = 2π∫x|y|dx\n弧长 s = ∫√(1+y'²)dx；曲率 K = |y''|/(1+y'²)^(3/2)\n形心 x̄ = (∬x dxdy)/∬dxdy（数二高数占比 80%！）"));
        list.add(new KnowledgeCard("数二高频", "数一/二/三高频", "反常积分敛散 & 二元函数极值",
                "∫[a,+∞] 1/x^p dx：p>1 收敛；∫[0,a] 1/x^p dx：p<1 收敛\n二元极值 A=f_xx, B=f_xy, C=f_yy：\nAC-B²>0 有极值（A<0 极大，A>0 极小）；AC-B²<0 非极值"));
        list.add(new KnowledgeCard("数一专属", "数一专属核心", "格林公式（曲线 ⇔ 二重积分）",
                "∮_L Pdx+Qdy = ∬_D (∂Q/∂x - ∂P/∂y)dxdy（L 正向：D 在左手边）\n路径无关充要条件（单连通）：∂Q/∂x = ∂P/∂y\n域内有奇点时作顺时针小圆挖洞后套公式"));
        list.add(new KnowledgeCard("数一专属", "数一专属核心", "高斯公式 & 斯托克斯公式",
                "高斯（闭曲面外侧）：∯ Pdydz+Qdzdx+Rdxdy = ∭(P_x+Q_y+R_z)dv\n斯托克斯（空间闭曲线）：∮ Pdx+Qdy+Rdz = ∬(rot F)·n dS\n三重积分球坐标：dv = r² sinφ dr dφ dθ"));
        list.add(new KnowledgeCard("数一专属", "数一/数三专属", "无穷级数审敛法 & 傅里叶系数",
                "正项级数：比值 lim(u_{n+1}/u_n)<1 或根值 lim ⁿ√u_n<1 收敛\n交错级数莱布尼茨：u_n 单调减且趋于 0 收敛\n数一傅里叶系数：a_n = (1/l)∫[-l,l] f(x)cos(nπx/l)dx"));
        list.add(new KnowledgeCard("线性代数", "数一/二/三通用", "矩阵秩与伴随矩阵结论",
                "r(AB) ≤ min(r(A),r(B))；A·A* = |A|E；|A*| = |A|^(n-1)\nr(A*)=n (r=n) | 1 (r=n-1) | 0 (r<n-1)"));
        list.add(new KnowledgeCard("线性代数", "数一/二/三通用", "特征值、实对称与二次型正定",
                "∑λ_i = tr(A)；∏λ_i = |A|\n实对称矩阵特征值全实，不同特征值特征向量正交\n正定 ⇔ 全特征值>0 ⇔ 各阶顺序主子式>0 ⇔ 正惯性指数 p=n"));
        list.add(new KnowledgeCard("概率统计", "数一/数三专属", "常见分布期望方差 & 三大抽样分布",
                "B(n,p): E=np, D=npq；P(λ): E=D=λ；E(λ): E=1/λ, D=1/λ²\nN(μ,σ²): E=μ, D=σ²；D(X)=E(X²)-[E(X)]²\nχ²(n)=ΣZ_i²；t(n)=Z/√(χ²/n)；F=(χ²₁/n₁)/(χ²₂/n₂)"));
        return list;
    }

    private List<KnowledgeCard> presetPoliticsKnowledge() {
        List<KnowledgeCard> list = new ArrayList<>();
        list.add(new KnowledgeCard("马原政经公式", "政经必考计算", "剩余价值率、有机构成与利润率公式",
                "• 商品价值：W = c（不变）+ v（可变）+ m（剩余价值）\n• 剩余价值率（剥削程度）：m' = m / v = 剩余劳动时间 / 必要劳动时间\n• 资本有机构成：c : v；利润率 p' = m / (c+v)（恒小于 m'）\n• 年剩余价值率：M' = m' × n（n 为年周转次数）"));
        list.add(new KnowledgeCard("马原政经公式", "劳动与再生产", "劳动二重性 & 两大部类再生产条件",
                "• 具体劳动转移旧价值 c；抽象劳动形成新价值 v+m（唯一源泉）\n• 绝对剩余价值（延长工时）vs 相对剩余价值（全社会提效缩短必要劳动时间）\n• 简单再生产核心条件：I(v+m) = II c"));
        list.add(new KnowledgeCard("选择题帽子词", "单选多选必杀", "高频“第一 / 根本 / 核心 / 本质”帽子词",
                "• 党的领导：中特社会主义【最本质特征】和【最大制度优势】\n• 创新：第一动力；科技：第一生产力；人才：第一资源\n• 高质量发展：首要任务；共同富裕：中国式现代化本质要求\n• 改革开放：关键一招；依法治国：治理国家基本方式"));
        list.add(new KnowledgeCard("选择题帽子词", "易错坑速辨", "干扰项识别口诀（防掉坑）",
                "• 见到“完全消除矛盾 / 同步富裕 / 决定一切”直接警惕\n• 感性认识和理性认识都源于实践（不能说理性源于感性）\n• 土地政策区分：土地革命(没收地主) / 抗战(减租减息) / 解放战争(耕者有其田)"));
        list.add(new KnowledgeCard("马原哲学", "分析题万能模板", "唯物辩证法 & 实践认识论采分点",
                "• 辩证法：联系普遍性、发展新事物战胜旧事物、矛盾同一/斗争与普遍/特殊（具体问题具体分析）、主次矛盾\n• 认识论：实践决定认识、认识反作用、反复性与无限性、尊重客观规律与发挥主观能动性统一"));
        list.add(new KnowledgeCard("史纲时间轴", "关键年份速记", "1840 - 新时代高频史纲时间轴",
                "1840鸦片战争→1911辛亥革命→1919五四→1921中共一大→1927南昌/秋收→1935遵义会议→1945七大→1949新中国→1956三大改造/八大→1978十一届三中全会→1992南方谈话→2012十八大→2022二十大"));
        list.add(new KnowledgeCard("思修与当代", "大题高频话术", "青年担当、法治 & 人类命运共同体",
                "• 思修：理想信念是精神之“钙”，小我融入大我；践行社会主义核心价值观；德治法治相结合\n• 当代：和平与发展时代主题；反对单边/保护主义；推动构建人类命运共同体"));
        return list;
    }

    /* ==================== 页面 2：分方向视频 / 经验 / 官方资源 ==================== */

    private List<ResourceItem> presetResources() {
        List<ResourceItem> list = new ArrayList<>();
        list.add(new ResourceItem(1, "公共课通用", "官方与工具",
                "中国研究生招生信息网（研招网官网）",
                "权威查询招生简章、国家线、报名入口与调剂系统的官方平台。",
                "https://yz.chsi.com.cn/", false));
        list.add(new ResourceItem(2, "公共课通用", "官方与工具",
                "研招网 · 硕士专业目录查询",
                "一键查清目标院校是否考数学、考英一/英二以及专业课代码。",
                "https://yz.chsi.com.cn/zsml/", false));
        list.add(new ResourceItem(3, "公共课通用", "视频课",
                "考研政治强化精讲（徐涛 / 腿姐 / 肖秀荣）",
                "B 站直达马原哲学逻辑、选择题技巧与冲刺带背课程。",
                "https://search.bilibili.com/all?keyword=%E8%80%83%E7%A0%94%E6%94%BF%E6%B2%BB%E5%BE%90%E6%B6%9B%E5%BC%BA%E5%8C%96", false));
        list.add(new ResourceItem(4, "公共课通用", "视频课",
                "考研英语阅读逻辑 & 长难句精讲（唐迟 / 田静）",
                "覆盖真题阅读解题方法论、长难句拆分与大小作文提分课。",
                "https://search.bilibili.com/all?keyword=%E8%80%83%E7%A0%94%E8%8B%B1%E8%AF%AD%E9%98%85%E8%AF%BB%E9%95%BF%E9%9A%BE%E5%8F%A5", false));
        list.add(new ResourceItem(5, "公共课通用", "视频课",
                "考研数学高数 / 线代 / 概率强化课",
                "武忠祥高数、李永乐线代、概率核心高频考点与真题串讲。",
                "https://search.bilibili.com/all?keyword=%E8%80%83%E7%A0%94%E6%95%B0%E5%AD%A6%E9%AB%98%E6%95%B0%E7%BA%BF%E4%BB%A3%E5%BC%BA%E5%8C%96", false));
        list.add(new ResourceItem(6, "公共课通用", "上岸经验",
                "高分上岸学长学姐全年时间规划与避坑经验",
                "涵盖各阶段时间分配、早中晚作息安排与心态复盘分享。",
                "https://search.bilibili.com/all?keyword=%E8%80%83%E7%A0%94%E4%B8%8A%E5%B2%B8%E7%BB%8F%E9%AA%8C%E6%97%B6%E9%97%B4%E8%A7%84%E5%88%92", false));
        list.add(new ResourceItem(7, "公共课通用", "官方与工具",
                "中国大学 MOOC（国家精品公开课）",
                "免费旁听 985 高校专业课原版网课，跨考打基础必备。",
                "https://www.icourse163.org/", false));

        list.add(new ResourceItem(101, "计算机 408", "视频课",
                "王道 408 计算机考研四科核心精讲",
                "数据结构、计组、操作系统、计网系统课程与高频真题解析。",
                "https://search.bilibili.com/all?keyword=%E7%8E%8B%E9%81%93408%E8%80%83%E7%A0%94", false));
        list.add(new ResourceItem(102, "计算机 408", "上岸经验",
                "计算机 408 高分上岸经验与书单排期攻略",
                "四门课学习顺序、大题踩分点与 408 vs 自命题择校经验。",
                "https://search.bilibili.com/all?keyword=408%E8%80%83%E7%A0%94%E4%B8%8A%E5%B2%B8%E7%BB%8F%E9%AA%8C", false));
        list.add(new ResourceItem(103, "计算机 408", "官方与工具",
                "LeetCode 力扣（计算机复试机试刷题）",
                "提前练熟链表、二叉树、动态规划与图论常考机试题。",
                "https://leetcode.cn/", false));

        list.add(new ResourceItem(151, "工学其他", "视频课",
                "信号与系统 / 自动控制原理 / 电路考研精讲",
                "适合电子信息、通信工程、电气与自动化方向工学考生。",
                "https://search.bilibili.com/all?keyword=%E4%BF%A1%E5%8F%B7%E4%B8%8E%E7%B3%BB%E7%BB%9F%E8%87%AA%E5%8A%A8%E6%8E%A7%E5%88%B6%E5%8E%9F%E7%90%86%E8%80%83%E7%A0%94", false));
        list.add(new ResourceItem(152, "工学其他", "上岸经验",
                "机械 / 通信 / 电气 / 材料工学考研上岸经验",
                "自命题真题收集、复试实验面试与高分时间规划经验。",
                "https://search.bilibili.com/all?keyword=%E5%B7%A5%E5%AD%A6%E8%80%83%E7%A0%94%E4%B8%8A%E5%B2%B8%E7%BB%8F%E9%AA%8C", false));

        list.add(new ResourceItem(201, "生物/生命科学", "视频课",
                "考研生物化学精讲（王镜岩 / 杨广笑）",
                "糖脂氨基酸代谢途径、酶动力学与核酸复制转录翻译精讲。",
                "https://search.bilibili.com/all?keyword=%E8%80%83%E7%A0%94%E7%94%9F%E7%89%A9%E5%8C%96%E5%AD%A6%E7%B2%BE%E8%AE%B2", false));
        list.add(new ResourceItem(202, "生物/生命科学", "视频课",
                "细胞生物学 & 分子生物学考研高频串讲",
                "翟中和细胞生物学、朱玉贤分子生物学高频简答与论述题梳理。",
                "https://search.bilibili.com/all?keyword=%E7%BB%86%E8%83%9E%E7%94%9F%E7%89%A9%E5%AD%A6%E5%88%86%E5%AD%90%E7%94%9F%E7%89%A9%E5%AD%A6%E8%80%83%E7%A0%94", false));
        list.add(new ResourceItem(203, "生物/生命科学", "上岸经验",
                "生物学 / 生物与医药考研择校与高分背诵经验",
                "不考数学如何选校、生化+细胞多轮滚动背诵与实验复试分享。",
                "https://search.bilibili.com/all?keyword=%E7%94%9F%E7%89%A9%E8%80%83%E7%A0%94%E4%B8%8A%E5%B2%B8%E7%BB%8F%E9%AA%8C%E6%8B%A9%E6%A0%A1", false));
        list.add(new ResourceItem(204, "生物/生命科学", "官方与工具",
                "PubMed 生命科学文献库（复试科研准备）",
                "提前查阅目标导师研究方向与英文文献摘要，复试专业面加分。",
                "https://pubmed.ncbi.nlm.nih.gov/", false));

        list.add(new ResourceItem(301, "文科综合", "上岸经验",
                "新传 / 汉语言 / 历史文科背诵专业高分攻略",
                "专题笔记整理、艾宾浩斯防遗忘背书与论述题高分排版技巧。",
                "https://search.bilibili.com/all?keyword=%E6%96%87%E7%A7%91%E8%80%83%E7%A0%94%E4%B8%93%E4%B8%9A%E8%AF%BE%E8%83%8C%E8%AF%B5%E7%BB%8F%E9%AA%8C", false));
        list.add(new ResourceItem(302, "文科综合", "视频课",
                "新闻传播学考研热点专题与实务写作经验",
                "传播学理论结合年度热点，高效写出高分新闻评论与策划。",
                "https://search.bilibili.com/all?keyword=%E6%96%B0%E4%BC%A0%E8%80%83%E7%A0%94%E7%83%AD%E7%82%B9%E7%BB%8F%E9%AA%8C", false));

        list.add(new ResourceItem(321, "法学/法硕", "视频课",
                "法硕（非法学/法学）民法刑法精讲与法条背诵",
                "刑法总分则、民法典请求权基础与主观案例题踩分训练。",
                "https://search.bilibili.com/all?keyword=%E6%B3%95%E7%A1%95%E8%80%83%E7%A0%94%E6%B0%91%E6%B3%95%E5%88%91%E6%B3%95", false));

        list.add(new ResourceItem(341, "教育学", "视频课",
                "333 / 311 教育综合考研框架带背课",
                "教育学原理、中教史、外教史、教心思维导图与高效口诀带背。",
                "https://search.bilibili.com/all?keyword=333%E6%95%99%E8%82%B2%E7%BB%BC%E5%90%88%E8%80%83%E7%A0%94%E8%83%8C%E8%AF%B5", false));

        list.add(new ResourceItem(401, "医学/药学/护理", "视频课",
                "306 西医综合（生理/生化/病理/内外科）精讲",
                "机制串讲、临床病例题题眼归纳与高频考点速记口诀。",
                "https://search.bilibili.com/all?keyword=306%E8%A5%BF%E7%BB%BC%E8%80%83%E7%A0%94", false));
        list.add(new ResourceItem(402, "医学/药学/护理", "上岸经验",
                "医学 / 349 药学 / 308 护理考研择校与上岸经验",
                "专硕规培 vs 学硕科研区别、临床实习期备考时间平衡经验。",
                "https://search.bilibili.com/all?keyword=%E5%8C%BB%E5%AD%A6%E8%80%83%E7%A0%94%E6%8B%A9%E6%A0%A1%E4%B8%8A%E5%B2%B8%E7%BB%8F%E9%AA%8C", false));

        list.add(new ResourceItem(501, "经管/金融", "视频课",
                "396 经济类联考 & 431 金融学综合精讲",
                "396 数学逻辑提速训练，431 货币金融学与公司理财重难点串讲。",
                "https://search.bilibili.com/all?keyword=396%E7%BB%8F%E6%B5%8E%E7%B1%BB%E8%81%94%E8%80%83431%E9%87%91%E8%9E%8D%E8%80%83%E7%A0%94", false));
        list.add(new ResourceItem(502, "经管/金融", "视频课",
                "199 管综 / 宏微观经济学考研核心精讲",
                "高鸿业/范里安宏微观推导、MPAcc/MBA 逻辑与论证有效性分析。",
                "https://search.bilibili.com/all?keyword=%E8%80%83%E7%A0%94%E5%AE%8F%E5%BE%AE%E8%A7%82%E7%BB%8F%E6%B5%8E%E5%AD%A6", false));

        list.add(new ResourceItem(601, "艺术/设计", "视频课",
                "艺术概论 & 世界现代设计史考研带背精讲",
                "彭吉象艺术学概论、王受之世界现代设计史框架串讲与快题攻略。",
                "https://search.bilibili.com/all?keyword=%E4%B8%96%E7%95%8C%E7%8E%B0%E4%BB%A3%E8%AE%BE%E8%AE%A1%E5%8F%B2%E8%89%BA%E6%9C%AF%E6%A6%82%E8%AE%BA%E8%80%83%E7%A0%94", false));
        return list;
    }

    private List<ResourceItem> loadCustomResources() {
        List<ResourceItem> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_CUSTOM_LINKS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new ResourceItem(
                        o.optLong("id", i + 1000L),
                        o.optString("track", "公共课通用"),
                        o.optString("kind", "我的收藏"),
                        o.optString("title", "未命名链接"),
                        o.optString("desc", "自定义收藏的考研资源链接"),
                        o.optString("url", ""),
                        true
                ));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private void saveCustomResources(List<ResourceItem> customList) {
        JSONArray arr = new JSONArray();
        for (ResourceItem r : customList) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", r.id);
                o.put("track", r.track);
                o.put("kind", r.kind);
                o.put("title", r.title);
                o.put("desc", r.desc);
                o.put("url", r.url);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        sp.edit().putString(KEY_CUSTOM_LINKS, arr.toString()).apply();
    }

    private void renderTrackChips() {
        llTrackChips.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        for (final String track : RES_TRACKS) {
            boolean active = track.equals(selectedResTrack);
            TextView chip = new TextView(this);
            chip.setText(track);
            chip.setTextSize(12.5f);
            chip.setPadding(Math.round(13 * d), Math.round(7 * d), Math.round(13 * d), Math.round(7 * d));
            chip.setBackgroundResource(active ? R.drawable.bg_hero : R.drawable.bg_card);
            chip.setTextColor(getColor(active ? R.color.on_ink : R.color.text_primary));
            if (active) chip.setTypeface(null, Typeface.BOLD);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Math.round(8 * d);
            chip.setOnClickListener(v -> {
                selectedResTrack = track;
                renderTrackChips();
                renderResourceList();
            });
            llTrackChips.addView(chip, lp);
        }
    }

    private void renderKindChips() {
        llKindChips.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        for (final String kind : KINDS) {
            boolean active = kind.equals(selectedKind);
            TextView chip = makeSubChip(kind, active, d);
            chip.setOnClickListener(v -> {
                selectedKind = kind;
                renderKindChips();
                renderResourceList();
            });
            llKindChips.addView(chip, chipMargin(d));
        }
    }

    private void renderResourceList() {
        llResourceList.removeAllViews();
        float d = getResources().getDisplayMetrics().density;

        List<ResourceItem> all = new ArrayList<>();
        all.addAll(loadCustomResources());
        all.addAll(presetResources());

        List<ResourceItem> matched = new ArrayList<>();
        for (ResourceItem r : all) {
            boolean trackOk = "全部方向".equals(selectedResTrack) || r.track.equals(selectedResTrack);
            boolean kindOk = "全部".equals(selectedKind)
                    || ("我的收藏".equals(selectedKind) ? r.custom : r.kind.equals(selectedKind));
            if (trackOk && kindOk) matched.add(r);
        }

        tvResCount.setText("当前共 " + matched.size() + " 条资源 · 点击卡片自动用浏览器打开观看视频或经验贴");
        if (matched.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("当前筛选条件下暂无链接，点右上角「+ 收藏链接」即可添加你常用的 B 站课程或经验贴～");
            empty.setTextColor(getColor(R.color.text_hint));
            empty.setTextSize(13f);
            empty.setPadding(Math.round(8 * d), Math.round(24 * d), Math.round(8 * d), Math.round(24 * d));
            llResourceList.addView(empty);
            return;
        }

        for (final ResourceItem item : matched) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            card.setElevation(2 * d);
            int pad = Math.round(14 * d);
            card.setPadding(pad, pad, pad, pad);

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);

            TextView tvTrack = new TextView(this);
            tvTrack.setText(item.track);
            tvTrack.setTextSize(12f);
            tvTrack.setTextColor(getColor(R.color.on_tile_green));
            tvTrack.setBackgroundResource(R.drawable.bg_tile_green);
            tvTrack.setPadding(Math.round(8 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));

            TextView tvKind = new TextView(this);
            tvKind.setText(item.custom ? "我的收藏" : item.kind);
            tvKind.setTextSize(12f);
            tvKind.setTextColor(getColor(R.color.on_tile_amber));
            tvKind.setBackgroundResource(R.drawable.bg_tile_amber);
            tvKind.setPadding(Math.round(8 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));
            LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            kLp.leftMargin = Math.round(6 * d);

            TextView tvSite = new TextView(this);
            tvSite.setText(detectSiteLabel(item.url));
            tvSite.setTextSize(12f);
            tvSite.setTextColor(getColor(R.color.on_tile_blue));
            tvSite.setBackgroundResource(R.drawable.bg_tile_blue);
            tvSite.setPadding(Math.round(8 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.leftMargin = Math.round(6 * d);

            top.addView(tvTrack);
            top.addView(tvKind, kLp);
            top.addView(tvSite, sLp);

            TextView tvTitle = new TextView(this);
            tvTitle.setText(item.title);
            tvTitle.setTextSize(14.5f);
            tvTitle.setTextColor(getColor(R.color.text_primary));
            tvTitle.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tLp.topMargin = Math.round(8 * d);

            TextView tvDesc = new TextView(this);
            tvDesc.setText(item.desc);
            tvDesc.setTextSize(12.5f);
            tvDesc.setTextColor(getColor(R.color.text_secondary));
            tvDesc.setLineSpacing(Math.round(2 * d), 1f);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.topMargin = Math.round(4 * d);

            TextView tvAction = new TextView(this);
            tvAction.setText("点击打开网页 / 观看视频 ↗");
            tvAction.setTextSize(12f);
            tvAction.setTextColor(getColor(R.color.brand_primary));
            tvAction.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            aLp.topMargin = Math.round(8 * d);

            card.addView(top);
            card.addView(tvTitle, tLp);
            card.addView(tvDesc, dLp);
            card.addView(tvAction, aLp);

            card.setOnClickListener(v -> openUrlInBrowser(item.url));
            if (item.custom) {
                card.setOnLongClickListener(v -> {
                    new MaterialAlertDialogBuilder(this)
                            .setTitle("删除自定义收藏")
                            .setMessage("确定删除「" + item.title + "」吗？")
                            .setPositiveButton("删除", (dialog, which) -> {
                                List<ResourceItem> cur = loadCustomResources();
                                List<ResourceItem> kept = new ArrayList<>();
                                for (ResourceItem c : cur) {
                                    if (c.id != item.id) kept.add(c);
                                }
                                saveCustomResources(kept);
                                renderResourceList();
                                Snackbar.make(paneResources, "已删除「" + item.title + "」", Snackbar.LENGTH_LONG)
                                        .setDuration(5000)
                                        .setAction("撤销", undoV -> {
                                            saveCustomResources(cur);
                                            renderResourceList();
                                        })
                                        .show();
                            })
                            .setNegativeButton("取消", null)
                            .show();
                    return true;
                });
            }
            llResourceList.addView(card, cardMargin(d));
        }
    }

    private String detectSiteLabel(String url) {
        if (url == null) return "外部网页";
        String u = url.toLowerCase(java.util.Locale.US);
        if (u.contains("bilibili.com") || u.contains("b23.tv")) return "B 站";
        if (u.contains("chsi.com.cn")) return "研招网";
        if (u.contains("pubmed.ncbi")) return "PubMed";
        if (u.contains("zhihu.com")) return "知乎";
        if (u.contains("github.com")) return "GitHub";
        if (u.contains("icourse163.org")) return "MOOC";
        return "外部网页";
    }

    private boolean isValidHttpUrl(String url) {
        try {
            Uri uri = Uri.parse(url);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && host != null && host.contains(".");
        } catch (Exception e) {
            return false;
        }
    }

    private void openUrlInBrowser(String url) {
        if (url == null || url.trim().isEmpty()) {
            Toast.makeText(this, "链接地址为空", Toast.LENGTH_SHORT).show();
            return;
        }
        String clean = url.trim();
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) clean = "https://" + clean;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(clean)));
        } catch (Exception e) {
            Toast.makeText(this, "无法打开浏览器：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void showAddCustomLinkDialog() {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(Math.round(20 * d), Math.round(10 * d), Math.round(20 * d), 0);

        String[] trackChoices = {
                "公共课通用", "计算机 408", "工学其他", "生物/生命科学",
                "文科综合", "法学/法硕", "教育学", "医学/药学/护理", "经管/金融", "艺术/设计"
        };
        Spinner spTrack = new Spinner(this);
        spTrack.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, trackChoices));
        for (int i = 0; i < trackChoices.length; i++) {
            if (trackChoices[i].equals(selectedMajorTrack)) spTrack.setSelection(i);
        }

        EditText etTitle = new EditText(this);
        etTitle.setHint("标题（如：生化代谢背诵神课 / 某某大学研招网）");
        EditText etUrl = new EditText(this);
        etUrl.setHint("网址（如：https://www.bilibili.com/...）");
        EditText etDesc = new EditText(this);
        etDesc.setHint("备注说明（可选）");

        wrap.addView(spTrack);
        wrap.addView(etTitle);
        wrap.addView(etUrl);
        wrap.addView(etDesc);

        new MaterialAlertDialogBuilder(this)
                .setTitle("收藏考研视频 / 经验贴链接")
                .setView(wrap)
                .setPositiveButton("保存收藏", (dialog, which) -> {
                    String title = etTitle.getText().toString().trim();
                    String url = etUrl.getText().toString().trim();
                    if (title.isEmpty() || url.isEmpty()) {
                        Toast.makeText(this, "标题和网址不能为空", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url;
                    if (!isValidHttpUrl(url)) {
                        Toast.makeText(this, "网址格式不正确，请输入完整域名（如 https://www.bilibili.com/...）", Toast.LENGTH_LONG).show();
                        return;
                    }
                    String desc = etDesc.getText().toString().trim();
                    if (desc.isEmpty()) desc = "自定义收藏的考研学习链接";
                    String track = trackChoices[spTrack.getSelectedItemPosition()];

                    List<ResourceItem> custom = loadCustomResources();
                    custom.add(0, new ResourceItem(System.currentTimeMillis(), track, "我的收藏", title, desc, url, true));
                    saveCustomResources(custom);
                    selectedResTrack = track;
                    selectedKind = "全部";
                    renderTrackChips();
                    renderKindChips();
                    renderResourceList();
                    switchMainTab(1);
                    Toast.makeText(this, "已收藏，点击即可用浏览器打开", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /* ==================== 页面 3：国家线算分器 + 词卡 + 路线图 ==================== */

    private void initToolsListeners() {
        btnPickCategory.setOnClickListener(v -> {
            String[] names = new String[LINES.length];
            for (int i = 0; i < LINES.length; i++) names[i] = LINES[i].name;
            new MaterialAlertDialogBuilder(this)
                    .setTitle("选择报考学科门类")
                    .setSingleChoiceItems(names, selectedLineIdx, (dialog, which) -> {
                        selectedLineIdx = which;
                        btnPickCategory.setText("学科：" + LINES[which].name + " ▾");
                        recalcScore();
                        dialog.dismiss();
                    })
                    .show();
        });

        btnToggleZone.setOnClickListener(v -> {
            zoneA = !zoneA;
            btnToggleZone.setText(zoneA ? "A 区（点击切换）" : "B 区（点击切换）");
            recalcScore();
        });

        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) recalcScore();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        };
        sbPol.setOnSeekBarChangeListener(listener);
        sbEng.setOnSeekBarChangeListener(listener);
        sbMath.setOnSeekBarChangeListener(listener);
        sbMajor.setOnSeekBarChangeListener(listener);

        bindScoreInput(etSbPol, sbPol, 30, 100);
        bindScoreInput(etSbEng, sbEng, 30, 100);
        bindScoreInput(etSbMath, sbMath, 40, 150);
        bindScoreInput(etSbMajor, sbMajor, 40, 150);

        View.OnClickListener flipAction = v -> {
            vocabRevealed = !vocabRevealed;
            renderVocabCard();
        };
        findViewById(R.id.card_vocab_flip).setOnClickListener(flipAction);
        findViewById(R.id.btn_vocab_reveal).setOnClickListener(flipAction);
        findViewById(R.id.btn_vocab_next).setOnClickListener(v -> {
            vocabIdx = (vocabIdx + 1) % VOCAB_LIST.length;
            vocabRevealed = false;
            renderVocabCard();
        });
        View btnArena = findViewById(R.id.btn_open_vocab_arena);
        if (btnArena != null) {
            btnArena.setOnClickListener(v -> startActivity(new Intent(this, VocabArenaActivity.class)));
        }
    }

    private void bindScoreInput(EditText et, SeekBar sb, int min, int max) {
        if (et == null || sb == null) return;
        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (syncingScoreInputs) return;
                String raw = s == null ? "" : s.toString().trim();
                if (raw.isEmpty()) return;
                try {
                    int val = Integer.parseInt(raw);
                    if (val < min) return; // 等待用户输入完整多位数，不提前跳回下限
                    int clamped = Math.min(max, val);
                    syncingScoreInputs = true;
                    sb.setProgress(clamped - min);
                    if (val > max) {
                        et.setText(String.valueOf(clamped));
                        et.setSelection(et.getText().length());
                    }
                    recalcScoreWithoutResetting(et);
                    syncingScoreInputs = false;
                } catch (Exception ignored) {
                }
            }
        });
        et.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus || syncingScoreInputs) return;
            String raw = et.getText() == null ? "" : et.getText().toString().trim();
            int cur = min + sb.getProgress();
            int target = cur;
            try {
                if (!raw.isEmpty()) {
                    target = Math.max(min, Math.min(max, Integer.parseInt(raw)));
                }
            } catch (Exception ignored) {
            }
            syncingScoreInputs = true;
            sb.setProgress(target - min);
            et.setText(String.valueOf(target));
            recalcScoreWithoutResetting(et);
            syncingScoreInputs = false;
        });
    }

    private void recalcScore() {
        recalcScoreWithoutResetting(null);
    }

    private void recalcScoreWithoutResetting(EditText activeInput) {
        int pol = 30 + sbPol.getProgress();
        int eng = 30 + sbEng.getProgress();
        int math = 40 + sbMath.getProgress();
        int major = 40 + sbMajor.getProgress();
        int total = pol + eng + math + major;

        boolean prevSync = syncingScoreInputs;
        syncingScoreInputs = true;
        if (etSbPol != null && activeInput != etSbPol) etSbPol.setText(String.valueOf(pol));
        if (etSbEng != null && activeInput != etSbEng) etSbEng.setText(String.valueOf(eng));
        if (etSbMath != null && activeInput != etSbMath) etSbMath.setText(String.valueOf(math));
        if (etSbMajor != null && activeInput != etSbMajor) etSbMajor.setText(String.valueOf(major));
        syncingScoreInputs = prevSync;

        tvSbPol.setText("政治（满分 100）：" + pol + " 分");
        tvSbEng.setText("英语（满分 100）：" + eng + " 分");
        tvSbMath.setText("数学 / 业务课一（满分 150）：" + math + " 分");
        tvSbMajor.setText("专业课二（满分 150）：" + major + " 分");
        tvCalcTotal.setText(String.valueOf(total));

        NationalLine nl = LINES[selectedLineIdx];
        int reqTotal = zoneA ? nl.totalA : nl.totalB;
        int req100 = zoneA ? nl.s100A : nl.s100B;
        int reqBig = zoneA ? nl.s150A : nl.s150B;
        String zoneStr = zoneA ? "A区" : "B区";

        tvCalcLineRef.setText(nl.name + " " + zoneStr + "参考国家线：总分 " + reqTotal
                + " · 单科(100) " + req100 + " · 单科(" + (nl.single300 ? "300" : "150") + ") " + reqBig);

        boolean passTotal = total >= reqTotal;
        boolean passSingle = nl.single300
                ? (pol >= req100 && eng >= req100 && (math + major) >= reqBig)
                : (pol >= req100 && eng >= req100 && math >= reqBig && major >= reqBig);

        if (passTotal && passSingle) {
            tvCalcStatus.setText("✓ 已过参考线 +" + (total - reqTotal));
        } else if (passTotal) {
            tvCalcStatus.setText("⚠ 总分过线但单科未过");
        } else {
            tvCalcStatus.setText("✗ 距国家线差 " + (reqTotal - total) + " 分");
        }
    }

    private void renderVocabCard() {
        String[] item = VOCAB_LIST[vocabIdx];
        tvVocabIndex.setText((vocabIdx + 1) + " / " + VOCAB_LIST.length);
        tvVocabWord.setText(item[0]);
        tvVocabPh.setText(item[1]);
        tvVocabMeaning.setText(vocabRevealed ? item[2] : "点击卡片显示中文释义与作文替换提示…");
    }

    private void renderRoadmap() {
        llRoadmapChips.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < ROADMAP.length; i++) {
            final int idx = i;
            boolean active = (idx == roadmapIdx);
            TextView chip = new TextView(this);
            chip.setText(ROADMAP[i][0]);
            chip.setTextSize(12f);
            chip.setPadding(Math.round(11 * d), Math.round(6 * d), Math.round(11 * d), Math.round(6 * d));
            chip.setBackgroundResource(active ? R.drawable.bg_hero : R.drawable.bg_tile_green);
            chip.setTextColor(getColor(active ? R.color.on_ink : R.color.on_tile_green));
            if (active) chip.setTypeface(null, Typeface.BOLD);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Math.round(7 * d);
            chip.setOnClickListener(v -> {
                roadmapIdx = idx;
                renderRoadmap();
            });
            llRoadmapChips.addView(chip, lp);
        }
        tvRoadmapBody.setText(ROADMAP[roadmapIdx][1]);
    }
}

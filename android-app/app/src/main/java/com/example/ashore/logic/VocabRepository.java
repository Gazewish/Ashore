package com.example.ashore.logic;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 研岸 500 词考研高频词库 + 艾宾浩斯遗忘曲线调度 + 错词串文精读数据层。
 * 词库来源：assets/kaoyan_500_words.json（5 大考向各 100 词）+ 用户自定义导入词表。
 */
public class VocabRepository {

    public static final String PREF_NAME = "ashore_vocab_500";
    private static final String KEY_PROGRESS = "srs_progress_json";
    private static final String KEY_CUSTOM = "custom_words_json";
    private static final String KEY_BOOK = "selected_book";
    private static final String KEY_BATCH = "selected_batch";
    private static final String KEY_TODAY_DATE = "today_date";
    private static final String KEY_TODAY_LEARNED = "today_learned";

    public static final int EVAL_KNOW = 2;
    public static final int EVAL_FUZZY = 1;
    public static final int EVAL_FORGOT = 0;

    /** 艾宾浩斯 7 阶间隔（天）：0, 1, 2, 4, 7, 15, 30 */
    public static final int[] EBBINGHAUS_DAYS = {0, 1, 2, 4, 7, 15, 30};

    public static final String[] BOOK_FILTERS = {
            "全部词库", "核心高频", "阅读态度", "经济法律", "科普生态", "写作高阶", "自定义词表"
    };

    public static class VocabWord {
        public final String word;
        public final String phonetic;
        public final String pos;
        public final String meaning;
        public final String unit;
        public final String tip;
        public final String exEn;
        public final String exCn;
        public final boolean custom;

        public VocabWord(String word, String phonetic, String pos, String meaning,
                         String unit, String tip, String exEn, String exCn, boolean custom) {
            this.word = word;
            this.phonetic = phonetic;
            this.pos = pos;
            this.meaning = meaning;
            this.unit = unit;
            this.tip = tip;
            this.exEn = exEn;
            this.exCn = exCn;
            this.custom = custom;
        }

        public String key() {
            return word.toLowerCase(Locale.US);
        }
    }

    public static class WordProgress {
        public int stage = 0;         // 0..6
        public long nextReviewMs = 0; // 0 = never studied
        public int wrongCount = 0;
        public boolean starred = false;
        public long lastSeenMs = 0;
    }

    public static class StoryResult {
        public final String title;
        public final String english;
        public final String chinese;
        public final List<VocabWord> usedWords;
        public final boolean fromAi;

        public StoryResult(String title, String english, String chinese,
                           List<VocabWord> usedWords, boolean fromAi) {
            this.title = title;
            this.english = english;
            this.chinese = chinese;
            this.usedWords = usedWords;
            this.fromAi = fromAi;
        }
    }

    private static List<VocabWord> cachedBuiltin;
    private final Context appContext;
    private final SharedPreferences sp;
    private final Map<String, WordProgress> progressMap = new HashMap<>();
    private final List<VocabWord> customWords = new ArrayList<>();
    private final List<VocabWord> allWords = new ArrayList<>();
    private final Map<String, VocabWord> wordByKey = new HashMap<>();

    public VocabRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.sp = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        ensureLoaded();
    }

    private void ensureLoaded() {
        if (cachedBuiltin == null) {
            cachedBuiltin = loadBuiltinFromAssets();
        }
        loadCustomWords();
        loadProgress();
        rebuildIndex();
    }

    private List<VocabWord> loadBuiltinFromAssets() {
        List<VocabWord> list = new ArrayList<>(512);
        try (InputStream is = appContext.getAssets().open("kaoyan_500_words.json");
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            JSONArray arr = new JSONArray(sb.toString());
            for (int i = 0; i < arr.length(); i++) {
                JSONArray row = arr.optJSONArray(i);
                if (row == null || row.length() < 8) {
                    continue;
                }
                list.add(new VocabWord(
                        row.optString(0, "").trim(),
                        row.optString(1, ""),
                        row.optString(2, ""),
                        row.optString(3, ""),
                        row.optString(4, "核心高频"),
                        row.optString(5, ""),
                        row.optString(6, ""),
                        row.optString(7, ""),
                        false
                ));
            }
        } catch (Exception ignored) {
            // Fallback minimal words if assets missing
            list.add(new VocabWord("pivotal", "/ˈpɪvətl/", "adj.", "关键的，中枢的", "核心高频",
                    "play a pivotal role", "Persistence plays a pivotal role in graduate exam preparation.",
                    "坚持在考研备考中起着至关重要的作用。", false));
        }
        return list;
    }

    private void loadCustomWords() {
        customWords.clear();
        String raw = sp.getString(KEY_CUSTOM, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String w = o.optString("w", "").trim();
                if (w.isEmpty()) continue;
                customWords.add(new VocabWord(
                        w,
                        o.optString("ph", ""),
                        o.optString("pos", "词条"),
                        o.optString("m", "待补充释义"),
                        "自定义词表",
                        "用户自主导入",
                        o.optString("ex", "Review " + w + " in real exam passages."),
                        o.optString("cn", "在真题语境中反复巩固该词。"),
                        true
                ));
            }
        } catch (Exception ignored) {
        }
    }

    private void saveCustomWords() {
        JSONArray arr = new JSONArray();
        for (VocabWord w : customWords) {
            try {
                JSONObject o = new JSONObject();
                o.put("w", w.word);
                o.put("ph", w.phonetic);
                o.put("pos", w.pos);
                o.put("m", w.meaning);
                o.put("ex", w.exEn);
                o.put("cn", w.exCn);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        sp.edit().putString(KEY_CUSTOM, arr.toString()).apply();
    }

    private void loadProgress() {
        progressMap.clear();
        String raw = sp.getString(KEY_PROGRESS, "{}");
        try {
            JSONObject obj = new JSONObject(raw);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                JSONObject item = obj.optJSONObject(k);
                if (item == null) continue;
                WordProgress p = new WordProgress();
                p.stage = item.optInt("s", 0);
                p.nextReviewMs = item.optLong("n", 0L);
                p.wrongCount = item.optInt("w", 0);
                p.starred = item.optBoolean("st", false);
                p.lastSeenMs = item.optLong("l", 0L);
                progressMap.put(k, p);
            }
        } catch (Exception ignored) {
        }
    }

    private void saveProgress() {
        JSONObject obj = new JSONObject();
        for (Map.Entry<String, WordProgress> e : progressMap.entrySet()) {
            try {
                WordProgress p = e.getValue();
                JSONObject item = new JSONObject();
                item.put("s", p.stage);
                item.put("n", p.nextReviewMs);
                item.put("w", p.wrongCount);
                item.put("st", p.starred);
                item.put("l", p.lastSeenMs);
                obj.put(e.getKey(), item);
            } catch (Exception ignored) {
            }
        }
        sp.edit().putString(KEY_PROGRESS, obj.toString()).apply();
    }

    private void rebuildIndex() {
        allWords.clear();
        wordByKey.clear();
        if (cachedBuiltin != null) {
            for (VocabWord w : cachedBuiltin) {
                allWords.add(w);
                wordByKey.put(w.key(), w);
            }
        }
        for (VocabWord w : customWords) {
            if (!wordByKey.containsKey(w.key())) {
                allWords.add(w);
                wordByKey.put(w.key(), w);
            }
        }
    }

    public List<VocabWord> getAllWords() {
        return new ArrayList<>(allWords);
    }

    public int getTotalWordCount() {
        return allWords.size();
    }

    public VocabWord findWord(String word) {
        if (word == null) return null;
        return wordByKey.get(word.trim().toLowerCase(Locale.US));
    }

    public WordProgress getProgress(VocabWord w) {
        WordProgress p = progressMap.get(w.key());
        return p == null ? new WordProgress() : p;
    }

    public String getSelectedBook() {
        return sp.getString(KEY_BOOK, "全部词库");
    }

    public void setSelectedBook(String book) {
        sp.edit().putString(KEY_BOOK, book).apply();
    }

    public int getSelectedBatch() {
        int b = sp.getInt(KEY_BATCH, 20);
        return (b == 20 || b == 40 || b == 60) ? b : 20;
    }

    public void setSelectedBatch(int batch) {
        sp.edit().putInt(KEY_BATCH, batch).apply();
    }

    public int getTodayLearnedCount() {
        String today = com.example.ashore.util.DateUtil.today();
        if (!today.equals(sp.getString(KEY_TODAY_DATE, ""))) {
            return 0;
        }
        return sp.getInt(KEY_TODAY_LEARNED, 0);
    }

    private void bumpTodayLearned() {
        String today = com.example.ashore.util.DateUtil.today();
        int cur = today.equals(sp.getString(KEY_TODAY_DATE, "")) ? sp.getInt(KEY_TODAY_LEARNED, 0) : 0;
        sp.edit().putString(KEY_TODAY_DATE, today).putInt(KEY_TODAY_LEARNED, cur + 1).apply();
    }

    public List<VocabWord> filterByBook(String book) {
        if (book == null || "全部词库".equals(book)) {
            return new ArrayList<>(allWords);
        }
        List<VocabWord> out = new ArrayList<>();
        for (VocabWord w : allWords) {
            if (book.equals(w.unit)) {
                out.add(w);
            }
        }
        return out;
    }

    /** 记录三档自评：认识 / 模糊 / 不认识，按艾宾浩斯 1/2/4/7/15/30 天动态排期 */
    public WordProgress recordEval(VocabWord word, int evalLevel) {
        long now = System.currentTimeMillis();
        WordProgress p = progressMap.get(word.key());
        if (p == null) {
            p = new WordProgress();
            progressMap.put(word.key(), p);
        }
        p.lastSeenMs = now;
        if (evalLevel == EVAL_KNOW) {
            p.stage = Math.min(EBBINGHAUS_DAYS.length - 1, p.stage + 1);
            long addMs = EBBINGHAUS_DAYS[p.stage] * 86400000L;
            p.nextReviewMs = now + Math.max(86400000L, addMs);
            if (p.wrongCount > 0 && p.stage >= 2) {
                p.wrongCount = Math.max(0, p.wrongCount - 1);
            }
        } else if (evalLevel == EVAL_FUZZY) {
            p.stage = Math.max(1, Math.min(p.stage, 1));
            p.nextReviewMs = now + 12L * 3600000L; // 12 小时后回炉
            if (p.wrongCount == 0) {
                p.wrongCount = 1;
            }
        } else {
            p.stage = 0;
            p.wrongCount += 1;
            p.nextReviewMs = now; // 立即可复习
        }
        saveProgress();
        bumpTodayLearned();
        return p;
    }

    public boolean toggleStar(VocabWord word) {
        WordProgress p = progressMap.get(word.key());
        if (p == null) {
            p = new WordProgress();
            progressMap.put(word.key(), p);
        }
        p.starred = !p.starred;
        saveProgress();
        return p.starred;
    }

    public int getDueCount() {
        long now = System.currentTimeMillis();
        int count = 0;
        for (VocabWord w : allWords) {
            WordProgress p = progressMap.get(w.key());
            if (p != null && (p.wrongCount > 0 || (p.nextReviewMs > 0 && p.nextReviewMs <= now))) {
                count++;
            }
        }
        return count;
    }

    public int getMasteredCount() {
        int count = 0;
        for (VocabWord w : allWords) {
            WordProgress p = progressMap.get(w.key());
            if (p != null && p.stage >= 2 && p.wrongCount == 0) {
                count++;
            }
        }
        return count;
    }

    public List<VocabWord> getWrongWords() {
        List<VocabWord> out = new ArrayList<>();
        for (VocabWord w : allWords) {
            WordProgress p = progressMap.get(w.key());
            if (p != null && p.wrongCount > 0) {
                out.add(w);
            }
        }
        out.sort((a, b) -> {
            int wb = getProgress(b).wrongCount;
            int wa = getProgress(a).wrongCount;
            if (wb != wa) return Integer.compare(wb, wa);
            return Long.compare(getProgress(b).lastSeenMs, getProgress(a).lastSeenMs);
        });
        return out;
    }

    public List<VocabWord> getLearnBatch(String book, int limit) {
        List<VocabWord> pool = filterByBook(book);
        List<VocabWord> unseen = new ArrayList<>();
        List<VocabWord> lowStage = new ArrayList<>();
        for (VocabWord w : pool) {
            WordProgress p = progressMap.get(w.key());
            if (p == null || p.lastSeenMs == 0) {
                unseen.add(w);
            } else if (p.stage < 3) {
                lowStage.add(w);
            }
        }
        List<VocabWord> result = new ArrayList<>();
        result.addAll(unseen);
        if (result.size() < limit) {
            result.addAll(lowStage);
        }
        if (result.isEmpty()) {
            result.addAll(pool);
        }
        if (result.size() > limit) {
            return new ArrayList<>(result.subList(0, limit));
        }
        return result;
    }

    public List<VocabWord> getReviewBatch(String book, int limit) {
        long now = System.currentTimeMillis();
        List<VocabWord> pool = filterByBook(book);
        List<VocabWord> due = new ArrayList<>();
        for (VocabWord w : pool) {
            WordProgress p = progressMap.get(w.key());
            if (p != null && (p.wrongCount > 0 || (p.nextReviewMs > 0 && p.nextReviewMs <= now))) {
                due.add(w);
            }
        }
        due.sort((a, b) -> {
            WordProgress pa = getProgress(a);
            WordProgress pb = getProgress(b);
            if (pb.wrongCount != pa.wrongCount) {
                return Integer.compare(pb.wrongCount, pa.wrongCount);
            }
            return Long.compare(pa.nextReviewMs, pb.nextReviewMs);
        });
        if (due.size() > limit) {
            return new ArrayList<>(due.subList(0, limit));
        }
        return due;
    }

    /** 导出进度快照（用于 5 秒撤销清空错词） */
    public String snapshotProgressJson() {
        return sp.getString(KEY_PROGRESS, "{}");
    }

    public void restoreProgressJson(String json) {
        if (json == null) return;
        sp.edit().putString(KEY_PROGRESS, json).apply();
        loadProgress();
    }

    public int clearWrongPool() {
        int cleared = 0;
        for (WordProgress p : progressMap.values()) {
            if (p.wrongCount > 0) {
                p.wrongCount = 0;
                cleared++;
            }
        }
        saveProgress();
        return cleared;
    }

    /** 导入自定义词表，支持「单词 | 释义 | 例句」或「单词 释义」逐行粘贴 */
    public int importCustomWords(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) return 0;
        int added = 0;
        String[] lines = rawText.split("\\r?\\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String word;
            String meaning = "考研自定义词条";
            String ex = "";
            if (line.contains("|")) {
                String[] parts = line.split("\\|");
                word = parts[0].trim();
                if (parts.length >= 2 && !parts[1].trim().isEmpty()) meaning = parts[1].trim();
                if (parts.length >= 3 && !parts[2].trim().isEmpty()) ex = parts[2].trim();
            } else if (line.contains("\t")) {
                String[] parts = line.split("\\t+");
                word = parts[0].trim();
                if (parts.length >= 2 && !parts[1].trim().isEmpty()) meaning = parts[1].trim();
            } else if (line.matches("^[A-Za-z][A-Za-z\\-']{1,30}\\s*[:：\\-]\\s*.+$")) {
                String[] parts = line.split("\\s*[:：\\-]\\s*", 2);
                word = parts[0].trim();
                if (parts.length >= 2 && !parts[1].trim().isEmpty()) meaning = parts[1].trim();
            } else {
                String[] parts = line.split("\\s+", 2);
                word = parts[0].trim();
                if (parts.length >= 2 && !parts[1].trim().isEmpty()) meaning = parts[1].trim();
            }
            if (!word.matches("[A-Za-z][A-Za-z\\-']{1,30}")) {
                continue;
            }
            if (wordByKey.containsKey(word.toLowerCase(Locale.US))) {
                continue;
            }
            VocabWord nw = new VocabWord(
                    word, "", "自定义", meaning, "自定义词表", "自主导入高频词",
                    ex.isEmpty() ? ("In graduate exam reading, mastering \"" + word + "\" clarifies the author's tone.") : ex,
                    "在考研阅读中掌握该词有助于迅速把握作者观点。", true
            );
            customWords.add(nw);
            allWords.add(nw);
            wordByKey.put(nw.key(), nw);
            added++;
        }
        if (added > 0) {
            saveCustomWords();
        }
        return added;
    }

    /** 为四选一答题挑选 3 个不同义的干扰项 */
    public List<VocabWord> buildQuizOptions(VocabWord target) {
        List<VocabWord> opts = new ArrayList<>(4);
        opts.add(target);
        Set<String> used = new HashSet<>();
        used.add(target.key());
        Random rng = new Random();
        int tries = 0;
        while (opts.size() < 4 && tries < 200 && allWords.size() >= 4) {
            tries++;
            VocabWord cand = allWords.get(rng.nextInt(allWords.size()));
            if (!used.contains(cand.key()) && !cand.meaning.equals(target.meaning)) {
                used.add(cand.key());
                opts.add(cand);
            }
        }
        Collections.shuffle(opts, rng);
        return opts;
    }

    public int[] getEbbinghausStageCounts() {
        int[] counts = new int[EBBINGHAUS_DAYS.length];
        for (VocabWord w : allWords) {
            WordProgress p = progressMap.get(w.key());
            if (p != null && p.lastSeenMs > 0) {
                int idx = Math.max(0, Math.min(counts.length - 1, p.stage));
                counts[idx]++;
            }
        }
        return counts;
    }

    /** 本地离线智能生成：把错词自然串联成考研阅读风微型短文 + 中文对照 */
    public StoryResult generateLocalStory(List<VocabWord> sourceWords) {
        List<VocabWord> targets = new ArrayList<>();
        for (int i = 0; i < sourceWords.size() && i < 8; i++) {
            targets.add(sourceWords.get(i));
        }
        if (targets.isEmpty() && !allWords.isEmpty()) {
            for (int i = 0; i < Math.min(5, allWords.size()); i++) {
                targets.add(allWords.get(i));
            }
        }

        StringBuilder en = new StringBuilder();
        StringBuilder cn = new StringBuilder();
        en.append("In contemporary academic debates, graduate researchers often confront complex transformations that require calm reflection. ");
        cn.append("在当代学术讨论中，研究生与科研人员常常面对需要冷静反思的复杂变革。");

        String[] framesEn = {
                "First, scholars highlight the concept of %s, noting that \"%s\" ",
                "Meanwhile, empirical studies bring %s into focus: %s ",
                "Critics, however, examine %s from another angle—%s ",
                "Furthermore, long-term observation underscores %s; indeed, %s ",
                "At the institutional level, policymakers weigh %s carefully: %s ",
                "Yet unexpected shifts surrounding %s remind us that %s ",
                "To reconcile these views, analysts revisit %s because %s ",
                "Ultimately, mastering %s proves essential: %s "
        };
        String[] framesCn = {
                "首先，学者们重点关注「%s（%s）」，指出：%s ",
                "与此同时，实证研究聚焦于「%s（%s）」：%s ",
                "然而批评者从另一视角审视「%s（%s）」——%s ",
                "此外，长期观察进一步印证了「%s（%s）」：%s ",
                "在制度层面，决策者审慎权衡「%s（%s）」：%s ",
                "而围绕「%s（%s）」出现的意外变化也提醒我们：%s ",
                "为调和上述观点，分析人士重新审视「%s（%s）」：%s ",
                "归根结底，把握「%s（%s）」至关重要：%s "
        };

        for (int i = 0; i < targets.size(); i++) {
            VocabWord w = targets.get(i);
            String exSentence = (w.exEn != null && !w.exEn.trim().isEmpty())
                    ? w.exEn.trim()
                    : ("Understanding " + w.word + " sharpens critical reading.");
            String cnSentence = (w.exCn != null && !w.exCn.trim().isEmpty())
                    ? w.exCn.trim()
                    : ("理解该词有助于精准把握文章主旨。");
            en.append(String.format(Locale.US, framesEn[i % framesEn.length], w.word, exSentence));
            cn.append(String.format(Locale.CHINA, framesCn[i % framesCn.length], w.word, w.meaning, cnSentence));
        }

        en.append("By revisiting these terms in authentic context, candidates turn fragile memory into lasting exam fluency.");
        cn.append("通过在真实学术语境中反复串联这些高频词，考生能把易忘词转化为稳固的考场语感。");

        return new StoryResult(
                "小岸错词串珠短文（点击高亮词查释义）",
                en.toString().trim(),
                cn.toString().trim(),
                targets,
                false
        );
    }
}

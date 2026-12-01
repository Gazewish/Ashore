package com.example.ashore.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.example.ashore.util.DateUtil;

/**
 * 数据库总入口：建表 + 预置数据。
 * 共 9 张表，详见项目方案文档第五节。
 */
public class DBHelper extends SQLiteOpenHelper {

    public static final String DB_NAME = "ashore.db";
    public static final int DB_VERSION = 4;
    /** 课程作业为单用户本地应用，固定使用 1 号用户 */
    public static final long DEFAULT_USER_ID = 1L;

    private static DBHelper instance;

    public static synchronized DBHelper get(Context context) {
        if (instance == null) {
            instance = new DBHelper(context.getApplicationContext());
        }
        return instance;
    }

    private DBHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE user ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "nickname TEXT NOT NULL,"
                + "target_school TEXT,"
                + "target_major TEXT,"
                + "target_score INTEGER,"
                + "exam_date TEXT NOT NULL,"
                + "motto TEXT,"
                + "created_at TEXT DEFAULT (datetime('now','localtime')))");

        db.execSQL("CREATE TABLE session ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL,"
                + "type TEXT NOT NULL,"
                + "subject TEXT,"
                + "start_time TEXT NOT NULL,"
                + "end_time TEXT,"
                + "duration_sec INTEGER DEFAULT 0,"
                + "date TEXT NOT NULL,"
                + "interrupted INTEGER DEFAULT 0,"
                + "interrupt_count INTEGER DEFAULT 0,"
                + "FOREIGN KEY (user_id) REFERENCES user(id))");
        db.execSQL("CREATE INDEX idx_session_date ON session(date, type)");

        db.execSQL("CREATE TABLE checkin ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL,"
                + "date TEXT NOT NULL,"
                + "checkin_time TEXT NOT NULL,"
                + "streak_days INTEGER NOT NULL DEFAULT 1,"
                + "checkin_type TEXT DEFAULT 'normal',"
                + "UNIQUE (user_id, date),"
                + "FOREIGN KEY (user_id) REFERENCES user(id))");

        db.execSQL("CREATE TABLE task ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL,"
                + "date TEXT NOT NULL,"
                + "content TEXT NOT NULL,"
                + "subject TEXT,"
                + "done INTEGER DEFAULT 0,"
                + "FOREIGN KEY (user_id) REFERENCES user(id))");

        db.execSQL("CREATE TABLE badge ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "code TEXT NOT NULL UNIQUE,"
                + "name TEXT NOT NULL,"
                + "condition_type TEXT NOT NULL,"
                + "condition_value INTEGER NOT NULL)");

        db.execSQL("CREATE TABLE user_badge ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL,"
                + "badge_id INTEGER NOT NULL,"
                + "got_at TEXT DEFAULT (datetime('now','localtime')),"
                + "UNIQUE (user_id, badge_id),"
                + "FOREIGN KEY (user_id) REFERENCES user(id),"
                + "FOREIGN KEY (badge_id) REFERENCES badge(id))");

        db.execSQL("CREATE TABLE quote ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "cn_text TEXT NOT NULL,"
                + "en_text TEXT,"
                + "author TEXT,"
                + "category TEXT DEFAULT 'persist')");

        db.execSQL("CREATE TABLE daily_metric ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL,"
                + "date TEXT NOT NULL,"
                + "metric_type TEXT NOT NULL,"
                + "value INTEGER DEFAULT 0,"
                + "UNIQUE (user_id, date, metric_type),"
                + "FOREIGN KEY (user_id) REFERENCES user(id))");

        db.execSQL("CREATE TABLE memo ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL,"
                + "date TEXT,"
                + "content TEXT)");

        db.execSQL("CREATE TABLE mock_exam ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL,"
                + "exam_name TEXT NOT NULL,"
                + "date TEXT NOT NULL,"
                + "politics INTEGER DEFAULT 0,"
                + "english INTEGER DEFAULT 0,"
                + "math INTEGER DEFAULT 0,"
                + "major INTEGER DEFAULT 0,"
                + "total INTEGER DEFAULT 0,"
                + "note TEXT,"
                + "FOREIGN KEY (user_id) REFERENCES user(id))");

        createV4Tables(db);
        seed(db);
    }

    private void createV4Tables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS chat_message ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL,"
                + "role TEXT NOT NULL,"
                + "content TEXT NOT NULL,"
                + "created_at TEXT DEFAULT (datetime('now','localtime')),"
                + "FOREIGN KEY (user_id) REFERENCES user(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS review_card ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL,"
                + "subject TEXT NOT NULL,"
                + "title TEXT NOT NULL,"
                + "answer TEXT,"
                + "stage INTEGER DEFAULT 0,"
                + "next_review_date TEXT NOT NULL,"
                + "created_at TEXT DEFAULT (datetime('now','localtime')),"
                + "FOREIGN KEY (user_id) REFERENCES user(id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS study_book ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "user_id INTEGER NOT NULL,"
                + "subject TEXT NOT NULL,"
                + "name TEXT NOT NULL,"
                + "unit TEXT DEFAULT '页',"
                + "current_val INTEGER DEFAULT 0,"
                + "total_val INTEGER DEFAULT 100,"
                + "updated_at TEXT DEFAULT (datetime('now','localtime')),"
                + "FOREIGN KEY (user_id) REFERENCES user(id))");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // v2：只扩充语录库，保留用户已有数据
        if (oldVersion < 2) {
            db.execSQL("DELETE FROM quote");
            seedQuotes(db);
        }
        // v3：新增模考成绩表，保留用户已有数据
        if (oldVersion < 3) {
            db.execSQL("CREATE TABLE IF NOT EXISTS mock_exam ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "user_id INTEGER NOT NULL,"
                    + "exam_name TEXT NOT NULL,"
                    + "date TEXT NOT NULL,"
                    + "politics INTEGER DEFAULT 0,"
                    + "english INTEGER DEFAULT 0,"
                    + "math INTEGER DEFAULT 0,"
                    + "major INTEGER DEFAULT 0,"
                    + "total INTEGER DEFAULT 0,"
                    + "note TEXT,"
                    + "FOREIGN KEY (user_id) REFERENCES user(id))");
        }
        // v4：新增 AI 对话记录、艾宾浩斯复习卡、书本进度表
        if (oldVersion < 4) {
            createV4Tables(db);
        }
    }

    // ------------------------------------------------------------------ 预置数据

    private void seed(SQLiteDatabase db) {
        seedUser(db);
        seedBadges(db);
        seedQuotes(db);
    }

    private void seedUser(SQLiteDatabase db) {
        ContentValues v = new ContentValues();
        v.put("nickname", "考研人");
        v.put("target_school", "待填写");
        v.put("target_major", "待填写");
        v.put("target_score", 380);
        v.put("exam_date", DateUtil.DEFAULT_EXAM_DATE);
        v.put("motto", "日拱一卒，功不唐捐。");
        db.insert("user", null, v);
    }

    private void seedBadges(SQLiteDatabase db) {
        insertBadge(db, "streak_3", "三日不辍", "streak", 3);
        insertBadge(db, "streak_7", "七日之约", "streak", 7);
        insertBadge(db, "streak_21", "习惯成型", "streak", 21);
        insertBadge(db, "streak_50", "半百坚守", "streak", 50);
        insertBadge(db, "streak_100", "百日铸岸", "streak", 100);
        insertBadge(db, "focus_100h", "百小时", "focus_minutes", 6000);
    }

    private void insertBadge(SQLiteDatabase db, String code, String name, String type, int value) {
        ContentValues v = new ContentValues();
        v.put("code", code);
        v.put("name", name);
        v.put("condition_type", type);
        v.put("condition_value", value);
        db.insert("badge", null, v);
    }

    /** 每日一句：中文 + 英文成对存储，category 决定疲劳/焦虑时的推送倾向 */
    private void seedQuotes(SQLiteDatabase db) {
        String[][] data = {
                {"不是因为看到希望才坚持，而是坚持了才看到希望。", "It is not because we see hope that we persist, but because we persist that we see hope.", "persist"},
                {"日拱一卒，功不唐捐。", "Advance one step a day, and no effort is ever wasted.", "persist"},
                {"路虽远，行则将至。", "The road is long, but those who walk will arrive.", "persist"},
                {"把今天过好，就是对明天最好的交代。", "Live today well, and tomorrow will take care of itself.", "persist"},
                {"重复是平庸者的救赎，也是天才的底牌。", "Repetition rescues the ordinary and underpins the brilliant.", "persist"},
                {"你现在偷的每一个懒，都是给未来挖的坑。", "Every shortcut you take today becomes a pit you fall into tomorrow.", "persist"},
                {"焦虑的本质是准备不足，去背一页书它就退了。", "Anxiety is the shadow of insufficient preparation. Read one page and it recedes.", "anxious"},
                {"你不是不行，你只是还没来得及变行。", "You are not incapable. You simply have not had time to become capable.", "anxious"},
                {"怕什么真理无穷，进一寸有一寸的欢喜。", "Why fear that truth is infinite? Every inch of progress brings its own joy.", "anxious"},
                {"别人上岸不代表你沉底，海很大。", "Someone else reaching the shore does not mean you are sinking. The sea is wide.", "anxious"},
                {"把大目标拆小，焦虑就没有落脚的地方。", "Break the big goal into small ones, and anxiety loses its foothold.", "anxious"},
                {"今天只解决今天的事。", "Solve only the problems of today.", "anxious"},
                {"累了就睡，别用熬夜伪装努力。", "When you are tired, sleep. Do not disguise effort as staying up late.", "tired"},
                {"休息不是偷懒，是给下一段路充电。", "Rest is not laziness. It is fuel for the road ahead.", "tired"},
                {"撑不住的时候，先撑住今天。", "When you cannot hold on any longer, just hold on until today ends.", "tired"},
                {"身体是本钱，垮了没人替你考。", "Your health is your capital. If it collapses, no one can sit the exam for you.", "tired"},
                {"慢一点没关系，方向对就行。", "Slower is fine, as long as the direction is right.", "tired"},
                {"你已经走了这么远，别在最后一段松手。", "You have come this far. Do not let go in the final stretch.", "tired"},
                {"你背过的每一页书，都会在考场上替你说话。", "Every page you have memorized will speak for you in the exam room.", "confident"},
                {"把会做的做对，就已经赢了一半。", "Get the questions you know right, and you have already won half the battle.", "confident"},
                {"你比昨天更接近岸边。", "You are closer to the shore than you were yesterday.", "confident"},
                {"复习不是重新开始，是确认你已拥有。", "Review is not starting over. It is confirming what you already own.", "confident"},
                {"既然选了远路，就别羡慕近道。", "Having chosen the long road, do not envy the shortcuts.", "confident"},
                {"岸就在那儿，它不会跑。", "The shore is there. It is not going anywhere.", "confident"},

                {"坚持不是咬牙，是把今天重复一千遍。", "Persistence is not gritting your teeth. It is repeating today a thousand times.", "persist"},
                {"你不需要每天都很燃，只需要每天都在。", "You do not need to burn every day. You only need to show up every day.", "persist"},
                {"一点点，也是一点点。", "A little is still a little.", "persist"},
                {"把书翻旧，把路走熟。", "Wear out the book and learn the road by heart.", "persist"},
                {"别人的进度与你无关，你的页码才是真的。", "The progress of others is none of your business. Your page number is the truth.", "persist"},
                {"现在觉得枯燥的，考场上会替你省时间。", "What feels dull now will save you time in the exam room.", "persist"},
                {"慢就是快，一遍一遍。", "Slow is fast, round after round.", "persist"},
                {"每天多坐十分钟，一年就是六十小时。", "Ten more minutes a day becomes sixty hours a year.", "persist"},
                {"没有白走的路，也没有白背的书。", "No road walked is wasted, and no page memorized is in vain.", "persist"},

                {"焦虑不会替你做那道题，笔会。", "Anxiety will not solve that problem for you. Your pen will.", "anxious"},
                {"你怕的不是考试，是没准备好。那就去准备。", "What you fear is not the exam but being unprepared. So go prepare.", "anxious"},
                {"别人复习到第几轮，不改变你的第一轮。", "How many rounds others have finished does not change your first round.", "anxious"},
                {"今天状态不好，也可以只做一半。", "A bad day still allows half the work.", "anxious"},
                {"与其想还有多少没做，不如看今天做完了几件。", "Instead of counting what is left, count what you finished today.", "anxious"},
                {"所有的来不及，都是从不开始开始的。", "Every too late begins with not starting.", "anxious"},
                {"心跳快是因为在乎，不是因为不行。", "Your heart races because you care, not because you cannot.", "anxious"},
                {"把担心写下来，它会小一点。", "Write your worries down and they shrink.", "anxious"},
                {"一次模考不定义你，它只是提醒。", "One mock exam does not define you. It only reminds you.", "anxious"},

                {"熬夜换来的两小时，第二天要用一整天还。", "Two hours gained by staying up cost a whole day to repay.", "tired"},
                {"眼睛酸了就闭十分钟，不是认输。", "Closing your eyes for ten minutes is not surrender.", "tired"},
                {"你可以停一下，但别停下。", "You may pause, but do not stop.", "tired"},
                {"身体不舒服的时候，休息是第一优先级。", "When your body complains, rest comes first.", "tired"},
                {"撑不下去的那天，允许自己只完成最低限度。", "On the hardest day, allow yourself the bare minimum.", "tired"},
                {"走慢一点的人，也能到岸。", "Those who walk slowly still reach the shore.", "tired"},
                {"你不是机器，效率有起伏是正常的。", "You are not a machine. Efficiency fluctuates.", "tired"},
                {"喝口水，站起来，再坐回去。", "Drink some water, stand up, then sit back down.", "tired"},
                {"休息是为了走完，不是为了舒服。", "Rest is for finishing the road, not for comfort.", "tired"},

                {"你已经比开始那天强太多了。", "You are far stronger than the day you started.", "confident"},
                {"会做的题越来越多，这就是进步。", "More problems feel familiar now. That is progress.", "confident"},
                {"考场上你只需要发挥出练习的水平。", "In the exam you only need to perform at your practice level.", "confident"},
                {"你不是在赌，你是在兑现。", "You are not gambling. You are cashing in.", "confident"},
                {"把该做的做完，剩下的交给时间。", "Finish what must be done and leave the rest to time.", "confident"},
                {"你比想象中更能坐得住。", "You can sit still longer than you think.", "confident"},
                {"每一次按计划完成，都是一次下注成功。", "Every plan completed is a bet that paid off.", "confident"},
                {"岸不远了，水已经浅了。", "The shore is near. The water is already shallow.", "confident"},
                {"你正在成为能考上的人。", "You are becoming someone who can pass.", "confident"}
        };
        for (String[] row : data) {
            ContentValues v = new ContentValues();
            v.put("cn_text", row[0]);
            v.put("en_text", row[1]);
            v.put("category", row[2]);
            db.insert("quote", null, v);
        }
    }
}

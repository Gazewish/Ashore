package com.example.ashore;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.example.ashore.db.DBHelper;
import com.example.ashore.ui.checkin.CheckInFragment;
import com.example.ashore.ui.focus.FocusFragment;
import com.example.ashore.ui.home.HomeFragment;
import com.example.ashore.ui.mine.MineFragment;
import com.example.ashore.ui.stats.StatsFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * 主框架：底部导航 5 个平级页面。
 * 用 FragmentManager 的 add/show/hide 手动切换，不引入 Navigation 组件 ——
 * 页面之间没有跳转图，平级切换用 hide/show 比维护返回栈更简单，也不会产生重复实例。
 */
public class MainActivity extends AppCompatActivity {

    private static final String[] TAGS = {
            "tab_home", "tab_checkin", "tab_focus", "tab_stats", "tab_mine"
    };

    private BottomNavigationView bottomNav;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // 触发建库与预置数据
        DBHelper.get(this).getWritableDatabase();

        bottomNav = findViewById(R.id.bottom_nav);
        bottomNav.setOnItemSelectedListener(item -> {
            int index = indexOf(item.getItemId());
            if (index >= 0) {
                showTab(index);
                return true;
            }
            return false;
        });

        if (savedInstanceState == null) {
            // 首次启动，默认停在首页（会触发上面的监听）
            bottomNav.setSelectedItemId(R.id.tab_home);
            showGuideIfFirstRun();
            new com.example.ashore.logic.AuthClient(this).syncStudySnapshotAsync(null);
        }
    }

    /** 首次启动引导：录一次目标，之后不再打扰 */
    private void showGuideIfFirstRun() {
        android.content.SharedPreferences sp =
                getSharedPreferences("ashore", MODE_PRIVATE);
        if (sp.getBoolean("guided", false)) {
            return;
        }
        android.view.View content = getLayoutInflater()
                .inflate(R.layout.dialog_edit_target, null, false);
        final com.google.android.material.textfield.TextInputEditText etSchool =
                content.findViewById(R.id.et_school);
        final com.google.android.material.textfield.TextInputEditText etMajor =
                content.findViewById(R.id.et_major);
        final com.google.android.material.textfield.TextInputEditText etScore =
                content.findViewById(R.id.et_score);
        final com.google.android.material.textfield.TextInputEditText etDate =
                content.findViewById(R.id.et_exam_date);
        final com.google.android.material.textfield.TextInputEditText etMotto =
                content.findViewById(R.id.et_motto);

        final com.example.ashore.db.UserDao userDao = new com.example.ashore.db.UserDao(this);
        com.example.ashore.model.User current = userDao.get();
        if (current != null) {
            etDate.setText(current.examDate);
            etMotto.setText(current.motto);
        }
        etDate.setFocusable(false);
        etDate.setClickable(true);
        etDate.setOnClickListener(v -> com.example.ashore.util.DateUtil.pickDate(
                this, textOf(etDate), etDate::setText));

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("先定个小目标")
                .setMessage("这些信息只用来算倒计时和进度，随时可以在「我的」里改。")
                .setView(content)
                .setCancelable(false)
                .setPositiveButton("开始", (dialog, which) -> {
                    com.example.ashore.model.User u = userDao.get();
                    if (u == null) {
                        sp.edit().putBoolean("guided", true).apply();
                        return;
                    }
                    String date = textOf(etDate);
                    if (date.matches("\\d{4}-\\d{2}-\\d{2}")) {
                        u.examDate = date;
                    }
                    u.targetSchool = textOf(etSchool);
                    u.targetMajor = textOf(etMajor);
                    try {
                        u.targetScore = Integer.parseInt(textOf(etScore));
                    } catch (Exception ignored) {
                        // 留空就用原来的分数
                    }
                    u.motto = textOf(etMotto);
                    userDao.update(u);
                    new com.example.ashore.logic.AuthClient(this).syncProfileAsync(u);
                    sp.edit().putBoolean("guided", true).apply();
                    refreshHome();
                })
                .show();
    }

    /** 让首页立刻读到最新目标，避免切 Tab 产生的竞态 */
    private void refreshHome() {
        androidx.fragment.app.Fragment f = getSupportFragmentManager()
                .findFragmentByTag(TAGS[0]);
        if (f instanceof HomeFragment) {
            ((HomeFragment) f).reload();
        }
    }

    private String textOf(android.widget.EditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private int indexOf(int itemId) {
        if (itemId == R.id.tab_home) {
            return 0;
        }
        if (itemId == R.id.tab_checkin) {
            return 1;
        }
        if (itemId == R.id.tab_focus) {
            return 2;
        }
        if (itemId == R.id.tab_stats) {
            return 3;
        }
        if (itemId == R.id.tab_mine) {
            return 4;
        }
        return -1;
    }

    private Fragment create(int index) {
        switch (index) {
            case 1:
                return new CheckInFragment();
            case 2:
                return new FocusFragment();
            case 3:
                return new StatsFragment();
            case 4:
                return new MineFragment();
            default:
                return new HomeFragment();
        }
    }

    private void showTab(int index) {
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction tx = fm.beginTransaction();

        for (int i = 0; i < TAGS.length; i++) {
            Fragment existing = fm.findFragmentByTag(TAGS[i]);
            if (i == index) {
                if (existing == null) {
                    tx.add(R.id.fragment_container, create(i), TAGS[i]);
                } else {
                    tx.show(existing);
                }
            } else if (existing != null) {
                tx.hide(existing);
            }
        }
        tx.commitAllowingStateLoss();
    }
}

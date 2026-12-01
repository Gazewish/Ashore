package com.example.ashore.ui.mine;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.ashore.R;
import com.example.ashore.db.BadgeDao;
import com.example.ashore.db.DBHelper;
import com.example.ashore.db.UserDao;
import com.example.ashore.logic.BackupManager;
import com.example.ashore.model.Badge;
import com.example.ashore.model.User;
import com.example.ashore.util.DateUtil;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

/**
 * 我的：目标信息展示与编辑、徽章墙、数据备份与学习报告导出、关于。
 */
public class MineFragment extends Fragment {

    private TextView tvTarget;
    private TextView tvMotto;
    private TextView tvBadgeSummary;
    private TextView tvCloudStatus;
    private TextView tvCloudDesc;
    private ChipGroup chipGroupBadge;
    private MaterialButton btnEditTarget;
    private MaterialButton btnCloudRegister;
    private MaterialButton btnCloudLogin;
    private MaterialButton btnExportReport;
    private MaterialButton btnBackupExport;
    private MaterialButton btnBackupImport;

    private UserDao userDao;
    private BadgeDao badgeDao;

    private ActivityResultLauncher<String> exportLauncher;
    private ActivityResultLauncher<String[]> importLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        exportLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/json"),
                uri -> {
                    if (uri != null) {
                        writeBackupToUri(uri);
                    }
                });
        importLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri != null) {
                        confirmAndImportUri(uri);
                    }
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_mine, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        tvTarget = view.findViewById(R.id.tv_target);
        tvMotto = view.findViewById(R.id.tv_motto);
        tvBadgeSummary = view.findViewById(R.id.tv_badge_summary);
        tvCloudStatus = view.findViewById(R.id.tv_cloud_status);
        tvCloudDesc = view.findViewById(R.id.tv_cloud_desc);
        chipGroupBadge = view.findViewById(R.id.chip_group_badge);
        btnEditTarget = view.findViewById(R.id.btn_edit_target);
        btnCloudRegister = view.findViewById(R.id.btn_cloud_register);
        btnCloudLogin = view.findViewById(R.id.btn_cloud_login);
        btnExportReport = view.findViewById(R.id.btn_export_report);
        btnBackupExport = view.findViewById(R.id.btn_backup_export);
        btnBackupImport = view.findViewById(R.id.btn_backup_import);

        userDao = new UserDao(requireContext());
        badgeDao = new BadgeDao(requireContext());

        btnEditTarget.setOnClickListener(v -> showEditDialog());
        view.findViewById(R.id.btn_open_vocab_mine).setOnClickListener(v ->
                startActivity(new Intent(requireContext(),
                        com.example.ashore.ui.tools.VocabArenaActivity.class)));
        view.findViewById(R.id.btn_open_toolbox).setOnClickListener(v ->
                startActivity(new Intent(requireContext(),
                        com.example.ashore.ui.tools.KaoyanToolboxActivity.class)));
        view.findViewById(R.id.btn_cloud_sync).setOnClickListener(v -> {
            Toast.makeText(requireContext(), "正在同步至云端…", Toast.LENGTH_SHORT).show();
            new com.example.ashore.logic.AuthClient(requireContext()).syncStudySnapshotAsync(
                    new com.example.ashore.logic.AuthClient.AuthCallback() {
                        @Override
                        public void onSuccess(String message) {
                            if (getActivity() != null) {
                                getActivity().runOnUiThread(() ->
                                        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show());
                            }
                        }

                        @Override
                        public void onError(String error) {
                            if (getActivity() != null) {
                                getActivity().runOnUiThread(() ->
                                        Toast.makeText(requireContext(), error, Toast.LENGTH_LONG).show());
                            }
                        }
                    });
        });
        btnCloudRegister.setOnClickListener(v -> showChangePasswordDialog());
        btnCloudLogin.setOnClickListener(v -> confirmLogout());
        btnExportReport.setOnClickListener(v -> showReportDialog());
        btnBackupExport.setOnClickListener(v ->
                exportLauncher.launch("ashore_backup_" + DateUtil.today() + ".json"));
        btnBackupImport.setOnClickListener(v ->
                importLauncher.launch(new String[]{"application/json", "text/plain", "*/*"}));

        refresh();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && userDao != null) {
            refresh();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (userDao != null) {
            refresh();
        }
    }

    private void refresh() {
        User u = userDao.get();
        if (u == null) {
            tvTarget.setText("目标信息待完善");
            tvMotto.setText("");
            return;
        }
        tvTarget.setText("目标院校：" + orPlaceholder(u.targetSchool)
                + "\n报考专业：" + orPlaceholder(u.targetMajor)
                + "\n目标分数：" + (u.targetScore > 0 ? u.targetScore + " 分" : "待填写")
                + "\n考试日期：" + u.examDate);
        tvMotto.setText(isEmpty(u.motto) ? "" : "「" + u.motto + "」");

        buildBadgeWall();
        refreshCloudAuthUi();
    }

    private void refreshCloudAuthUi() {
        com.example.ashore.logic.AuthClient auth = new com.example.ashore.logic.AuthClient(requireContext());
        if (auth.hasSavedSession()) {
            tvCloudStatus.setText("已登录");
            tvCloudDesc.setText("当前账号：" + auth.getUsername()
                    + (auth.getNickname().isEmpty() ? "" : "（" + auth.getNickname() + "）")
                    + " · 目标修改将自动同步至研岸后端");
            btnCloudRegister.setText("修改密码");
            btnCloudLogin.setText("退出登录");
        } else {
            tvCloudStatus.setText("未登录");
            tvCloudDesc.setText("点击右侧去登录或注册研岸账号。");
            btnCloudRegister.setText("修改密码");
            btnCloudLogin.setText("去登录");
        }
    }

    private void showChangePasswordDialog() {
        com.example.ashore.logic.AuthClient auth = new com.example.ashore.logic.AuthClient(requireContext());
        if (!auth.hasSavedSession()) {
            goToLoginPage();
            return;
        }
        View view = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_change_pwd, null, false);
        TextInputEditText etOld = view.findViewById(R.id.et_old_pwd);
        TextInputEditText etNew = view.findViewById(R.id.et_new_pwd);
        TextInputEditText etNew2 = view.findViewById(R.id.et_new_pwd2);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("修改登录密码")
                .setView(view)
                .setPositiveButton("确认修改", (d, w) -> {
                    String oldPwd = etOld.getText() == null ? "" : etOld.getText().toString();
                    String newPwd = etNew.getText() == null ? "" : etNew.getText().toString();
                    String newPwd2 = etNew2.getText() == null ? "" : etNew2.getText().toString();
                    if (newPwd.length() < 6) {
                        Toast.makeText(requireContext(), "新密码不能少于 6 位", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!newPwd.equals(newPwd2)) {
                        Toast.makeText(requireContext(), "两次输入的新密码不一致", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    auth.changePassword(oldPwd, newPwd, new com.example.ashore.logic.AuthClient.AuthCallback() {
                        @Override
                        public void onSuccess(String message) {
                            if (getActivity() != null) {
                                getActivity().runOnUiThread(() -> {
                                    Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                                    goToLoginPage();
                                });
                            }
                        }

                        @Override
                        public void onError(String error) {
                            if (getActivity() != null) {
                                getActivity().runOnUiThread(() ->
                                        Toast.makeText(requireContext(), error, Toast.LENGTH_LONG).show());
                            }
                        }
                    });
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void confirmLogout() {
        com.example.ashore.logic.AuthClient auth = new com.example.ashore.logic.AuthClient(requireContext());
        if (!auth.hasSavedSession()) {
            goToLoginPage();
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("退出登录")
                .setMessage("退出后需要重新输入账号密码才能进入研岸，确定退出吗？")
                .setPositiveButton("确定退出", (d, w) -> {
                    auth.logout();
                    goToLoginPage();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void goToLoginPage() {
        Intent intent = new Intent(requireContext(), com.example.ashore.ui.auth.LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        if (getActivity() != null) {
            getActivity().finish();
        }
    }

    /** 徽章墙：已解锁用主色实心，未解锁用灰底 */
    private void buildBadgeWall() {
        chipGroupBadge.removeAllViews();
        List<Badge> badges = badgeDao.all();
        int owned = 0;
        for (Badge b : badges) {
            Chip chip = new Chip(requireContext());
            chip.setText(b.name);
            chip.setCheckable(false);
            chip.setClickable(false);
            chip.setChipStrokeWidth(0f);
            if (b.owned) {
                owned++;
                chip.setChipBackgroundColor(ColorStateList.valueOf(0xFFC8DFD8));
                chip.setTextColor(0xFF0F4A41);
            } else {
                chip.setChipBackgroundColor(ColorStateList.valueOf(0xFFF1EFE8));
                chip.setTextColor(0xFF9B9A93);
            }
            chipGroupBadge.addView(chip);
        }
        tvBadgeSummary.setText(owned + " / " + badges.size());
    }

    // ------------------------------------------------------------------ 学习报告与备份恢复

    private void showReportDialog() {
        String report = BackupManager.buildStudyReport(requireContext());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("学习报告预览")
                .setMessage(report)
                .setPositiveButton("系统分享", (d, w) -> {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_SUBJECT, "研岸备考学习报告");
                    send.putExtra(Intent.EXTRA_TEXT, report);
                    startActivity(Intent.createChooser(send, "分享学习报告"));
                })
                .setNeutralButton("复制文本", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) requireContext()
                            .getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("ashore_report", report));
                        Toast.makeText(requireContext(), "已复制到剪贴板", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    private void writeBackupToUri(Uri uri) {
        try {
            String json = BackupManager.exportJson(requireContext());
            try (OutputStream out = requireContext().getContentResolver().openOutputStream(uri)) {
                if (out == null) {
                    throw new IllegalStateException("无法写入目标文件");
                }
                out.write(json.getBytes(StandardCharsets.UTF_8));
                out.flush();
            }
            Toast.makeText(requireContext(), "备份已导出成功", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(requireContext(), "导出失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void confirmAndImportUri(Uri uri) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("确认从备份恢复？")
                .setMessage("恢复将覆盖当前本机的计时、签到、任务、复盘与模考记录。确定继续吗？")
                .setPositiveButton("确定恢复", (d, w) -> readAndRestoreUri(uri))
                .setNegativeButton("取消", null)
                .show();
    }

    private void readAndRestoreUri(Uri uri) {
        try {
            StringBuilder sb = new StringBuilder();
            try (InputStream in = requireContext().getContentResolver().openInputStream(uri)) {
                if (in == null) {
                    throw new IllegalStateException("无法读取所选文件");
                }
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            String summary = BackupManager.importJson(requireContext(), sb.toString());
            refresh();
            Toast.makeText(requireContext(), summary, Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(requireContext(), "恢复失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ------------------------------------------------------------------ 编辑目标

    private void showEditDialog() {
        User current = userDao.get();
        if (current == null) {
            return;
        }
        View content = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_edit_target, null, false);
        TextInputEditText etSchool = content.findViewById(R.id.et_school);
        TextInputEditText etMajor = content.findViewById(R.id.et_major);
        TextInputEditText etScore = content.findViewById(R.id.et_score);
        TextInputEditText etDate = content.findViewById(R.id.et_exam_date);
        TextInputEditText etMotto = content.findViewById(R.id.et_motto);

        etSchool.setText(current.targetSchool);
        etMajor.setText(current.targetMajor);
        etScore.setText(current.targetScore > 0 ? String.valueOf(current.targetScore) : "");
        etDate.setText(current.examDate);
        etMotto.setText(current.motto);

        etDate.setFocusable(false);
        etDate.setClickable(true);
        etDate.setOnClickListener(v -> DateUtil.pickDate(
                requireContext(), text(etDate), etDate::setText));

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("编辑目标")
                .setView(content)
                .setPositiveButton("保存", (d, w) -> save(
                        etSchool, etMajor, etScore, etDate, etMotto))
                .setNegativeButton("取消", null)
                .show();
    }

    private void save(TextInputEditText etSchool, TextInputEditText etMajor,
                      TextInputEditText etScore, TextInputEditText etDate,
                      TextInputEditText etMotto) {
        String school = text(etSchool);
        String major = text(etMajor);
        String date = text(etDate);
        String motto = text(etMotto);

        if (!isValidDate(date)) {
            Toast.makeText(requireContext(),
                    "考试日期格式应为 yyyy-MM-dd，本次未保存", Toast.LENGTH_LONG).show();
            return;
        }

        User u = userDao.get();
        if (u == null) {
            u = new User();
            u.id = DBHelper.DEFAULT_USER_ID;
            u.nickname = "考研人";
        }
        u.targetSchool = school;
        u.targetMajor = major;
        u.targetScore = parseScore(text(etScore));
        u.examDate = date;
        u.motto = motto;

        userDao.update(u);
        com.example.ashore.logic.AuthClient auth = new com.example.ashore.logic.AuthClient(requireContext());
        auth.syncProfileAsync(u);
        auth.syncStudySnapshotAsync(null);
        refresh();
        Toast.makeText(requireContext(), "已保存并同步至云端", Toast.LENGTH_SHORT).show();
    }

    private boolean isValidDate(String date) {
        if (date == null || !date.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return false;
        }
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
        f.setLenient(false);
        try {
            f.parse(date);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private int parseScore(String s) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return 0;
        }
    }

    private String text(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private String orPlaceholder(String s) {
        return isEmpty(s) ? "待填写" : s;
    }

    private boolean isEmpty(String s) {
        return s == null || s.trim().isEmpty();
    }
}

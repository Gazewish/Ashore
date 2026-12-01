package com.example.ashore.ui.auth;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.ashore.MainActivity;
import com.example.ashore.R;
import com.example.ashore.db.DBHelper;
import com.example.ashore.logic.AuthClient;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * 研岸启动登录 / 注册门禁界面：
 * - 启动时若已有本地 Token，先向 Spring Boot 校验会话有效性，通过则自动进入 MainActivity；
 * - 未登录或会话失效时需输入正确账号密码登录，或注册新账号后进入主界面；
 * - 注册的新账号与目标信息实时同步至 Spring Boot Admin 后台。
 */
public class LoginActivity extends AppCompatActivity {

    private MaterialButton btnTabLogin;
    private MaterialButton btnTabRegister;
    private MaterialButton btnSubmit;
    private TextInputEditText etUsername;
    private TextInputEditText etNickname;
    private TextInputEditText etPassword;
    private TextInputEditText etPassword2;
    private TextInputLayout tilNickname;
    private TextInputLayout tilPassword2;
    private TextView tvError;
    private TextView tvServerConfig;

    private AuthClient authClient;
    private boolean registerMode = false;
    private boolean busy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 预先触发本地 SQLite 初始化，确保登录后可直接同步目标资料
        DBHelper.get(this).getWritableDatabase();
        authClient = new AuthClient(this);

        setContentView(R.layout.activity_login);

        btnTabLogin = findViewById(R.id.btn_tab_login);
        btnTabRegister = findViewById(R.id.btn_tab_register);
        btnSubmit = findViewById(R.id.btn_login_submit);
        etUsername = findViewById(R.id.et_login_username);
        etNickname = findViewById(R.id.et_login_nickname);
        etPassword = YOUR_SECRET_HERE;
        etPassword2 = findViewById(R.id.et_login_password2);
        tilNickname = findViewById(R.id.til_login_nickname);
        tilPassword2 = findViewById(R.id.til_login_password2);
        tvError = findViewById(R.id.tv_login_error);
        tvServerConfig = findViewById(R.id.tv_server_config);

        btnTabLogin.setOnClickListener(v -> switchMode(false));
        btnTabRegister.setOnClickListener(v -> switchMode(true));
        btnSubmit.setOnClickListener(v -> handleSubmit());
        tvServerConfig.setOnClickListener(v -> showServerUrlDialog());

        updateServerLabel();
        switchMode(false);

        // 若已保存 Token，先向服务端校验会话（防账号被禁用或已改密），有效直接进入主页
        if (authClient.hasSavedSession()) {
            setBusy(true, "正在校验登录状态…");
            authClient.verifySession(new AuthClient.AuthCallback() {
                @Override
                public void onSuccess(String message) {
                    runOnUiThread(() -> enterMain());
                }

                @Override
                public void onError(String error) {
                    runOnUiThread(() -> {
                        setBusy(false, null);
                        showError(error);
                    });
                }
            });
        }
    }

    private void switchMode(boolean isRegister) {
        registerMode = isRegister;
        hideError();
        tilNickname.setVisibility(isRegister ? View.VISIBLE : View.GONE);
        tilPassword2.setVisibility(isRegister ? View.VISIBLE : View.GONE);
        btnSubmit.setText(isRegister ? "注册并进入研岸" : "登录进入研岸");

        int primary = getColor(R.color.brand_primary);
        int white = getColor(R.color.white);
        int soft = getColor(R.color.bg_page);
        int textSecondary = getColor(R.color.text_secondary);

        if (isRegister) {
            btnTabRegister.setBackgroundTintList(ColorStateList.valueOf(primary));
            btnTabRegister.setTextColor(white);
            btnTabLogin.setBackgroundTintList(ColorStateList.valueOf(soft));
            btnTabLogin.setTextColor(textSecondary);
        } else {
            btnTabLogin.setBackgroundTintList(ColorStateList.valueOf(primary));
            btnTabLogin.setTextColor(white);
            btnTabRegister.setBackgroundTintList(ColorStateList.valueOf(soft));
            btnTabRegister.setTextColor(textSecondary);
        }
    }

    private void handleSubmit() {
        if (busy) return;
        hideError();
        String username = textOf(etUsername);
        String password = YOUR_SECRET_HERE;

        if (username.length() < 3) {
            showError("账号长度不能少于 3 位");
            return;
        }
        if (password.length() < 6) {
            showError("密码长度不能少于 6 位");
            return;
        }

        if (registerMode) {
            String pwd2 = rawTextOf(etPassword2);
            if (!password.equals(pwd2)) {
                showError("两次输入的密码不一致");
                return;
            }
            String nickname = textOf(etNickname);
            setBusy(true, "正在注册…");
            authClient.register(username, password, nickname, new AuthClient.AuthCallback() {
                @Override
                public void onSuccess(String message) {
                    runOnUiThread(() -> {
                        Toast.makeText(LoginActivity.this, message, Toast.LENGTH_SHORT).show();
                        enterMain();
                    });
                }

                @Override
                public void onError(String error) {
                    runOnUiThread(() -> {
                        setBusy(false, null);
                        showError(error);
                    });
                }
            });
        } else {
            setBusy(true, "正在验证账号密码…");
            authClient.login(username, password, new AuthClient.AuthCallback() {
                @Override
                public void onSuccess(String message) {
                    runOnUiThread(() -> {
                        Toast.makeText(LoginActivity.this, "欢迎回来，" + authClient.getNickname(),
                                Toast.LENGTH_SHORT).show();
                        enterMain();
                    });
                }

                @Override
                public void onError(String error) {
                    runOnUiThread(() -> {
                        setBusy(false, null);
                        showError(error);
                    });
                }
            });
        }
    }

    private void enterMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void showServerUrlDialog() {
        EditText et = new EditText(this);
        et.setText(authClient.getBackendUrl());
        et.setHint("如 http://10.0.2.2:8080");
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(et, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        new MaterialAlertDialogBuilder(this)
                .setTitle("配置 Spring Boot 后端地址")
                .setMessage("Android 模拟器访问本机使用 http://10.0.2.2:8080；真机请填电脑局域网 IP。")
                .setView(wrap)
                .setPositiveButton("保存", (d, w) -> {
                    String url = et.getText() == null ? "" : et.getText().toString().trim();
                    if (!url.isEmpty()) {
                        authClient.setBackendUrl(url);
                        updateServerLabel();
                        Toast.makeText(this, "服务器地址已更新", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void updateServerLabel() {
        tvServerConfig.setText("服务器：" + authClient.getBackendUrl() + "（点此修改）");
    }

    private void setBusy(boolean loading, String label) {
        busy = loading;
        btnSubmit.setEnabled(!loading);
        btnTabLogin.setEnabled(!loading);
        btnTabRegister.setEnabled(!loading);
        if (loading && label != null) {
            btnSubmit.setText(label);
        } else {
            btnSubmit.setText(registerMode ? "注册并进入研岸" : "登录进入研岸");
        }
    }

    private void showError(String msg) {
        tvError.setText(msg);
        tvError.setVisibility(View.VISIBLE);
    }

    private void hideError() {
        tvError.setVisibility(View.GONE);
    }

    private String textOf(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private String rawTextOf(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString();
    }
}

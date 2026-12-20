package com.campus.rollrun;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import com.campus.rollrun.databinding.ActivityLoginBinding;
import com.campus.rollrun.net.GeeTestController;
import com.campus.rollrun.net.LoginRepository;
import com.campus.rollrun.net.UserInfo;

/** 登录页：真实认证（api/v70100/login），成功后 token/uid 落 DataStore。 */
public final class LoginActivity extends AppCompatActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private ActivityLoginBinding binding;
    private LoginRepository repo;
    private GeeTestController captcha;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        repo = new LoginRepository(this);
        binding.guest.setOnClickListener(v -> finish());
        binding.submit.setOnClickListener(v -> submit());
    }

    private void submit() {
        String account = binding.account.getText() == null ? ""
                : binding.account.getText().toString().trim();
        String password = binding.password.getText() == null ? ""
                : binding.password.getText().toString();
        binding.accountField.setError(account.isEmpty() ? getString(R.string.required) : null);
        binding.passwordField.setError(password.isEmpty() ? getString(R.string.required) : null);
        if (account.isEmpty() || password.isEmpty()) return;
        setLoading(true);
        binding.feedback.setText(R.string.login_connecting);
        captcha = new GeeTestController(this, new com.campus.rollrun.net.GapModel());
        repo.loginWithCaptcha(account, password, 1, captcha::verify, new LoginRepository.Callback() {
            @Override public void onSuccess(UserInfo user) {
                handler.post(() -> {
                    if (isDestroyed()) return;
                    binding.feedback.setText(getString(R.string.login_success,
                            user.nickname == null || user.nickname.isEmpty() ? account : user.nickname));
                    setLoading(false);
                    finish();
                });
            }

            @Override public void onError(String message, Throwable cause) {
                handler.post(() -> {
                    if (isDestroyed()) return;
                    binding.feedback.setText(getString(R.string.login_failed, message));
                    setLoading(false);
                });
            }
        });
    }

    private void setLoading(boolean loading) {
        binding.submit.setEnabled(!loading);
        binding.accountField.setEnabled(!loading);
        binding.passwordField.setEnabled(!loading);
        binding.progress.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    @Override protected void onDestroy() {
        if (captcha != null) captcha.destroy();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}

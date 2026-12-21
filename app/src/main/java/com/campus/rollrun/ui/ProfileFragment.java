package com.campus.rollrun.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import com.campus.rollrun.LoginActivity;
import com.campus.rollrun.R;
import com.campus.rollrun.databinding.FragmentProfileBinding;
import com.campus.rollrun.net.LoginRepository;
import com.campus.rollrun.net.SessionStore;

/**
 * 我的页：观察真实会话（登录态/昵称），退出清 token。
 *
 * V91：退出按钮不再只清本地 —— 先调服务端 {@code POST api/v6/user/logout} 释放账号会话
 * （原厂 HomeViewModel.logout 同路径），否则服务端仍认为在线，换机/重登会被 10121 锁 1 小时。
 * 服务端失败也照常本地清理并提示原因；网络在后台线程，不阻塞 UI。
 */
public final class ProfileFragment extends Fragment {
    public ProfileFragment() { super(R.layout.fragment_profile); }

    @Override public void onViewCreated(@NonNull View view, Bundle state) {
        FragmentProfileBinding binding = FragmentProfileBinding.bind(view);
        binding.openLogin.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), LoginActivity.class)));
        binding.logout.setOnClickListener(v -> {
            binding.logout.setEnabled(false);
            new LoginRepository(requireContext()).logout(result -> {
                if (!isAdded()) return;
                String msg = result.serverReleased
                        ? "已退出登录（服务端会话已释放）"
                        : "已本地退出（服务端未确认：" + result.reason + "）";
                android.widget.Toast.makeText(requireContext(), msg,
                        android.widget.Toast.LENGTH_SHORT).show();
                startActivity(new Intent(requireContext(), LoginActivity.class));
                binding.logout.setEnabled(true);
            });
        });
    }

    @Override public void onResume() {
        super.onResume();
        View view = getView();
        if (view == null) return;
        FragmentProfileBinding binding = FragmentProfileBinding.bind(view);
        SessionStore session = SessionStore.get(requireContext());
        if (session.loggedIn()) {
            String nick = session.nickname().isEmpty() ? session.username() : session.nickname();
            binding.accountStatus.setText(getString(R.string.account_online, nick, session.uid()));
            binding.accountHint.setText(R.string.account_online_hint);
        } else {
            binding.accountStatus.setText(R.string.account_status);
            binding.accountHint.setText(R.string.account_hint);
        }
    }
}

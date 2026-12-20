package com.campus.rollrun.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import com.campus.rollrun.LoginActivity;
import com.campus.rollrun.R;
import com.campus.rollrun.databinding.FragmentProfileBinding;
import com.campus.rollrun.net.SessionStore;

/** 我的页：观察真实会话（登录态/昵称），退出清 token。 */
public final class ProfileFragment extends Fragment {
    public ProfileFragment() { super(R.layout.fragment_profile); }

    @Override public void onViewCreated(@NonNull View view, Bundle state) {
        FragmentProfileBinding binding = FragmentProfileBinding.bind(view);
        binding.openLogin.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), LoginActivity.class)));
        binding.logout.setOnClickListener(v -> {
            SessionStore.get(requireContext()).logout();
            startActivity(new Intent(requireContext(), LoginActivity.class));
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

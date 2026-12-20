package com.campus.rollrun;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;
import com.campus.rollrun.databinding.ActivityMainBinding;

public final class MainActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityMainBinding binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        NavHostFragment host = (NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host);
        if (host == null) throw new IllegalStateException("Missing main navigation host");
        NavigationUI.setupWithNavController(binding.bottomNav, host.getNavController());
        host.getNavController().addOnDestinationChangedListener((controller, destination, arguments) ->
                binding.toolbar.setTitle(destination.getLabel()));
    }
}

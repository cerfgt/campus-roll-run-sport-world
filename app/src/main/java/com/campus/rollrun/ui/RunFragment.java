package com.campus.rollrun.ui;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.campus.rollrun.R;
import com.campus.rollrun.databinding.FragmentRunBinding;
import com.campus.rollrun.net.*;
import com.campus.rollrun.run.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.Gson;
import java.util.*;
import java.util.concurrent.*;

/** Server-selected run form, manual map route, deterministic generation and upload. */
public final class RunFragment extends Fragment {
    private FragmentRunBinding binding;
    private RouteMapPicker picker;
    private final AMapLocationSource locations = new AMapLocationSource();
    // V38-D3: 进程级点位频控（5 分钟内 ≤3 次），跨 fragment 重建共享，避免触发服务器限流。
    private static final RunPointRateLimiter POINT_RATE_LIMITER = new RunPointRateLimiter();
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Track current;
    private Map<String,Object> payload;
    private RunModeCatalog catalog;
    private RunModeConfig selectedConfig;
    private String loadedCatalogJson = "";
    private boolean uploading;
    private boolean refreshingModes;
    private boolean loadingPoints;
    private int pointRequestGeneration;
    private int viewGeneration;
    private final androidx.activity.result.ActivityResultLauncher<String[]> permissions = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), result -> locate());
    public RunFragment() { super(R.layout.fragment_run); }

    @Override public void onViewCreated(@NonNull View view, Bundle state) {
        viewGeneration++;
        binding = FragmentRunBinding.bind(view);
        picker = new RouteMapPicker(binding.map); picker.create(state);
        binding.locate.setOnClickListener(v -> locate());
        binding.undo.setOnClickListener(v -> {
            pointRequestGeneration++; loadingPoints = false; picker.undo(); current = null; payload = null; render();
        });
        binding.clear.setOnClickListener(v -> {
            pointRequestGeneration++; loadingPoints = false; picker.clear(); current = null; payload = null; render();
        });
        binding.primary.setOnClickListener(v -> generate());
        binding.end.setOnClickListener(v -> upload());
        loadCatalog(true);
        refreshCatalogIfNeeded();
        render();
    }

    private void loadCatalog(boolean force) {
        String json = SessionStore.get(requireContext()).runModesJson();
        if (!force && Objects.equals(json, loadedCatalogJson)) return;
        try {
            catalog = json.isEmpty() ? RunModeCatalog.apkFallback() : RunModeCatalog.fromJson(json);
        } catch (IllegalArgumentException e) {
            catalog = RunModeCatalog.apkFallback();
        }
        boolean catalogChanged = selectedConfig != null && !Objects.equals(loadedCatalogJson, json);
        if (catalogChanged) { pointRequestGeneration++; loadingPoints = false; current = null; payload = null; }
        loadedCatalogJson = json;
        selectedConfig = catalog.selected();
        bindModeSpinner();
        applyRuleDefaults(selectedConfig);
        updateModeStatus();
    }

    private void bindModeSpinner() {
        List<String> names = new ArrayList<>();
        int selected = 0;
        for (int i = 0; i < catalog.available().size(); i++) {
            RunModeConfig config = catalog.available().get(i);
            names.add(config.mode().displayName());
            if (config.mode() == selectedConfig.mode()) selected = i;
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.runMode.setAdapter(adapter);
        binding.runMode.setSelection(selected);
        binding.runMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                RunModeConfig next = catalog.available().get(position);
                if (selectedConfig != null && selectedConfig.mode() == next.mode()) return;
                selectedConfig = next;
                pointRequestGeneration++; loadingPoints = false;
                current = null; payload = null;
                applyRuleDefaults(next);
                updateModeStatus();
                render();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void applyRuleDefaults(RunModeConfig config) {
        if (config.minDistance() > 0) binding.distanceInput.setText(String.valueOf(config.minDistance()));
        if (config.minRunTime() > 0) binding.durationInput.setText(String.valueOf(config.minRunTime()));
    }

    private void updateModeStatus() {
        String source = selectedConfig.source() == RunModeConfig.Source.SERVER ? "服务器规则" : "APK 静态回退";
        String warning = catalog.warnings().isEmpty() ? "" : " · " + catalog.warnings().get(0);
        binding.modeStatus.setText("当前：" + selectedConfig.mode().displayName() + " · " + source + warning);
    }

    private void refreshCatalogIfNeeded() {
        SessionStore session = SessionStore.get(requireContext());
        if (!session.loggedIn() || !session.runModesJson().isEmpty() || refreshingModes) return;
        refreshingModes = true;
        binding.modeStatus.setText("正在拉取当前账号跑步形式…");
        Context context = requireContext().getApplicationContext();
        int generation = viewGeneration;
        io.execute(() -> {
            RunModeCatalog fresh;
            try {
                fresh = new RunModeRepository(NetClient.get(context).common()).refresh(session.unid());
            } catch (Exception e) {
                fresh = RunModeCatalog.apkFallback();
            }
            session.saveRunModes(fresh.toJson());
            main.post(() -> {
                refreshingModes = false;
                if (binding != null && generation == viewGeneration) {
                    loadCatalog(true);
                    render();
                }
            });
        });
    }

    private void locate() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissions.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}); return;
        }
        binding.locationStatus.setText("定位中…");
        locations.start(requireContext(), new AMapLocationSource.Listener() {
            @Override public void onLocation(AMapLocationData l) {
                if (binding == null) return;
                GeoPoint p = new GeoPoint(l.latitude, l.longitude); picker.addPoint(p); picker.moveTo(p);
                binding.locationStatus.setText(String.format(Locale.ROOT, "GCJ-02 %.6f,%.6f · GPS %s · %.1fm · trust %d", l.latitude,l.longitude,l.isGps,l.accuracy,l.trustedLevelMinus1));
                locations.stop();
            }
            @Override public void onError(String message) { if (binding != null) binding.locationStatus.setText("定位失败：" + message); }
        });
    }

    private void generate() {
        if (selectedConfig == null) { binding.status.setText("校验失败：跑步形式尚未加载"); return; }
        final RunModeConfig config = selectedConfig;
        final long seconds;
        final double distance;
        final List<GeoPoint> selectedRoute;
        try {
            seconds = Long.parseLong(binding.durationInput.getText().toString());
            distance = Double.parseDouble(binding.distanceInput.getText().toString());
            selectedRoute = picker.route();
        } catch (Exception e) {
            current = null; payload = null; binding.status.setText("校验失败：" + e.getMessage()); render(); return;
        }
        if (config.mode().isCredit()) fetchServerPoints(config, selectedRoute, seconds, distance);
        else generateAndSave(config, selectedRoute, Collections.emptyList(), seconds, distance);
    }

    /**
     * V74: pull up to 3 server point groups (within the 5min/≤3 window), let the user pick one,
     * then generate strictly on the chosen group's server order. No local permutation.
     */
    private void fetchServerPoints(RunModeConfig config, List<GeoPoint> selectedRoute,
                                   long seconds, double distance) {
        SessionStore session = SessionStore.get(requireContext());
        if (!session.loggedIn()) { binding.status.setText("计分跑服务器点位需要登录，请先登录"); return; }
        if (selectedRoute.isEmpty()) {
            binding.status.setText("计分跑服务器点位需要当前位置，请先定位或点击地图起点"); return;
        }
        GeoPoint start = selectedRoute.get(0);
        Context appContext = requireContext().getApplicationContext();
        // One selection round = one run record uuid: all group fetches share it.
        String uuid = SessionStore.newNonce();
        int generation = viewGeneration;
        int request = ++pointRequestGeneration;
        loadingPoints = true; current = null; payload = null;
        binding.status.setText("正在从服务器拉取" + config.mode().displayName() + "点位组…");
        render();
        io.execute(() -> {
            List<RunPointPlan> groups;
            try {
                groups = new RunPointRepository(NetClient.get(appContext).common(),
                        SaltProvider.key5(), POINT_RATE_LIMITER)
                        .fetchGroups(config.mode(), start, config, session.unid(), uuid, 1);
            } catch (Exception e) {
                main.post(() -> {
                    if (binding == null || generation != viewGeneration || request != pointRequestGeneration) return;
                    loadingPoints = false; current = null; payload = null;
                    binding.status.setText("计分跑服务器点位拉取失败，未使用手动点回退：" + e.getMessage());
                    render();
                });
                return;
            }
            if (groups.size() == 1) {
                // Only one group came back: no choice to make, use it verbatim.
                main.post(() -> {
                    if (binding == null || generation != viewGeneration || request != pointRequestGeneration) return;
                    applySelectedGroup(config, groups.get(0), seconds, distance);
                });
                return;
            }
            main.post(() -> {
                if (binding == null || generation != viewGeneration || request != pointRequestGeneration) return;
                loadingPoints = false;
                showGroupPicker(config, groups, seconds, distance, generation, request);
            });
        });
    }

    private void showGroupPicker(RunModeConfig config, List<RunPointPlan> groups,
                                 long seconds, double distance, int generation, int request) {
        CharSequence[] labels = new CharSequence[groups.size()];
        for (int i = 0; i < groups.size(); i++) labels[i] = (i + 1) + ". " + groups.get(i).describe();
        binding.status.setText("请选择要跑的服务器点位组（已拉取 " + groups.size() + " 组）");
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("选择服务器点位组")
                .setSingleChoiceItems(labels, 0, null) // 默认选中第一组
                .setPositiveButton("开始", (dialog, which) -> {
                    int index = ((androidx.appcompat.app.AlertDialog) dialog).getListView().getCheckedItemPosition();
                    if (index < 0) index = 0;
                    if (binding == null || generation != viewGeneration || request != pointRequestGeneration) return;
                    applySelectedGroup(config, groups.get(index), seconds, distance);
                })
                .setNegativeButton("取消", (dialog, which) -> {
                    if (binding == null || generation != viewGeneration) return;
                    current = null; payload = null;
                    binding.status.setText("已取消点位组选择，未生成也未上传");
                    render();
                })
                .setOnCancelListener(dialog -> {
                    if (binding == null || generation != viewGeneration) return;
                    current = null; payload = null;
                    binding.status.setText("已取消点位组选择，未生成也未上传");
                    render();
                })
                .show();
    }

    private void applySelectedGroup(RunModeConfig config, RunPointPlan plan,
                                    long seconds, double distance) {
        loadingPoints = false;
        picker.clear();
        for (GeoPoint point : plan.route()) picker.addPoint(point);
        picker.moveTo(plan.route().get(0));
        generateAndSave(config, plan.route(), plan.points(), seconds, distance);
    }

    private void generateAndSave(RunModeConfig config, List<GeoPoint> route, List<RunPoint> serverPoints,
                                 long seconds, double distance) {
        try {
            long now = System.currentTimeMillis();
            // V75b: server speedTop = fastest pace (= min m/s), speedBottom = slowest pace (= max m/s).
            // Verified against runRuleModel {speedTop:2.17, speedBottom:10.0} — the sensible
            // m/s window is [speedTop, speedBottom]. The old derivation was inverted and
            // clamped every sample to 10 m/s, then failed the average-speed gate.
            double minSpeed = Math.max(2.11, config.speedTop());
            double maxSpeed = Math.min(10.01, config.speedBottom());
            Track generated = new TrackGenerator(now).generate(route, seconds * 1000, distance, now, now,
                    minSpeed, maxSpeed);
            SessionStore session = SessionStore.get(requireContext());
            Map<String,Object> generatedPayload = new RunPayloadBuilder(SaltProvider.key5(), session.weightKg()).build(
                    generated, config, route, serverPoints, session.uid(), session.unid(),
                    generated.sessionId, session.deviceId(), now);
            current = generated; payload = generatedPayload;
            Context appContext = requireContext().getApplicationContext();
            Gson gson = new Gson(); Track saved = current; Map<String,Object> savedPayload = payload;
            io.execute(() -> RunDatabase.get(appContext).runs().upsert(new RunRecord(saved.sessionId,saved.startedAtMillis,saved.stopTimeMillis(),saved.totalDistanceMeters(),saved.durationSeconds(),saved.totalSteps(),gson.toJson(saved.points),gson.toJson(savedPayload),"PENDING",null)));
            String pointSource = config.mode().isCredit() ? " · 服务器点位组 " + serverPoints.size() + " 个（原样顺序）" : "";
            binding.status.setText("已按“" + config.mode().displayName() + "”校验并写入 Room · "
                    + current.points.size() + " 轨迹点" + pointSource);
        } catch (Exception e) { current = null; payload = null; binding.status.setText("校验失败：" + e.getMessage()); }
        render();
    }

    private void upload() {
        if (payload == null || current == null || uploading) return;
        if (!SessionStore.get(requireContext()).loggedIn()) { binding.status.setText("请先登录"); return; }
        uploading = true; binding.status.setText("校时并上传…"); render();
        Track uploadingTrack = current; Map<String,Object> uploadingPayload = payload;
        io.execute(() -> {
            String state, message;
            try {
                RunUploader.Result result = new RunUploader(NetClient.get(requireContext()).common()).upload(uploadingPayload, SaltProvider.key5());
                state = "UPLOADED"; message = result.status + " " + result.message;
            } catch (Exception e) { state = "FAILED"; message = e.toString(); }
            RunDatabase.get(requireContext()).runs().updateState(uploadingTrack.sessionId, state, message);
            String finalMessage = message;
            main.post(() -> { if (binding != null) { uploading = false; binding.status.setText(finalMessage); render(); } });
        });
    }

    private void render() {
        binding.end.setEnabled(payload != null && !uploading);
        binding.primary.setEnabled(!uploading && !loadingPoints && selectedConfig != null);
        binding.runMode.setEnabled(!uploading && !loadingPoints);
        if (current != null) {
            binding.distance.setText(String.format(Locale.ROOT,"%.0fm",current.totalDistanceMeters()));
            binding.duration.setText(String.format(Locale.ROOT,"%02d:%02d",current.durationSeconds()/60,current.durationSeconds()%60));
            double pace = current.durationSeconds()/60d/(current.totalDistanceMeters()/1000d);
            binding.pace.setText(String.format(Locale.ROOT,"%d'%02d\"",(int)pace,(int)((pace%1)*60)));
            binding.validation.setText("PASS · " + current.averageCadence() + " 步/分 · " + current.totalSteps() + " 步");
        }
    }

    @Override public void onResume() {
        super.onResume();
        if (picker != null) picker.resume();
        if (binding != null) { loadCatalog(false); refreshCatalogIfNeeded(); }
    }
    @Override public void onPause() { if (picker != null) picker.pause(); super.onPause(); }
    @Override public void onSaveInstanceState(@NonNull Bundle out) { super.onSaveInstanceState(out); if (picker != null) picker.save(out); }
    @Override public void onDestroyView() {
        viewGeneration++; locations.stop();
        if (picker != null) picker.destroy(); picker = null; binding = null;
        super.onDestroyView();
    }
    @Override public void onDestroy() { io.shutdown(); main.removeCallbacksAndMessages(null); super.onDestroy(); }
}

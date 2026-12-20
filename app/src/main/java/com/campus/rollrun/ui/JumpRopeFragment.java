package com.campus.rollrun.ui;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import com.campus.rollrun.R;
import com.campus.rollrun.data.WorkoutDao;
import com.campus.rollrun.data.WorkoutDatabase;
import com.campus.rollrun.data.WorkoutRecord;
import com.campus.rollrun.databinding.FragmentJumpRopeBinding;
import com.campus.rollrun.jumprope.AiSport;
import com.campus.rollrun.jumprope.AiSportCatalog;
import com.campus.rollrun.jumprope.AiSportMode;
import com.campus.rollrun.jumprope.AiSportSessionPlan;
import com.campus.rollrun.jumprope.AiTargetProfile;
import com.campus.rollrun.jumprope.JumpRopeCurve;
import com.campus.rollrun.jumprope.JumpRopePayload;
import com.campus.rollrun.jumprope.JumpRopeRepository;
import com.campus.rollrun.jumprope.JumpRopeUploader;
import com.google.gson.Gson;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Legacy class/resource name; the screen now implements the complete AI-sport catalog. */
public final class JumpRopeFragment extends Fragment {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private FragmentJumpRopeBinding binding;
    private JumpRopeRepository repository;
    private JumpRopeUploader uploader;
    private WorkoutDao dao;
    private final List<AiSport> sports = new ArrayList<>(AiSportCatalog.all());
    private ArrayAdapter<AiSport> sportAdapter;
    private AiSportSessionPlan sessionPlan;
    /** D4：服务端目标指标（number/frequency/taskId）。null = 尚未取到，禁止开始/跳过。 */
    private AiTargetProfile targetProfile;
    private String targetSource = "unfetched";
    private JumpRopeCurve curve;
    private long startedElapsed;
    private long startedAt;
    private boolean active;
    private boolean saving;
    private WorkoutRecord latest;
    private List<AiSportMode> modes = Collections.emptyList();
    private LiveData<WorkoutRecord> latestSource;

    private final Observer<WorkoutRecord> latestObserver = record -> {
        if (record != null && latest == null && !active && !saving) {
            latest = record;
            renderRecord(record);
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!active || binding == null || sessionPlan == null) return;
            AiSportMode mode = selectedMode();
            long actualElapsed = SystemClock.elapsedRealtime() - startedElapsed;
            long elapsed = Math.min(sessionPlan.durationMillis, actualElapsed);
            AiSport sport = selectedSport();
            binding.count.setText(String.valueOf(sport.onlyTime ? elapsed : curve.countAt(elapsed)));
            renderDuration(elapsed);
            if (sessionPlan.shouldAutoFinish(mode, elapsed)) finishSession(false);
            else handler.postDelayed(this, 100L);
        }
    };

    public JumpRopeFragment() { super(R.layout.fragment_jump_rope); }

    @Override public void onViewCreated(@NonNull View view, Bundle state) {
        binding = FragmentJumpRopeBinding.bind(view);
        dao = WorkoutDatabase.get(requireContext()).workoutDao();
        uploader = new JumpRopeUploader(requireContext());
        repository = new JumpRopeRepository(new JumpRopeRepository.Store() {
            @Override public long insert(WorkoutRecord record) { return dao.insert(record); }
            @Override public WorkoutRecord byUuid(String uuid) { return dao.byUuid(uuid); }
            @Override public void update(WorkoutRecord record) { dao.update(record); }
        }, uploader);

        sportAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, sports);
        sportAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.sportSelector.setAdapter(sportAdapter);
        binding.sportSelector.setSelection(1); // Keep jump rope as the initial selection.
        binding.sportSelector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View selected, int position, long id) {
                onSportChanged();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        binding.modeSelector.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View selected, int position, long id) {
                onModeChanged();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        binding.start.setOnClickListener(v -> startSession());
        binding.end.setOnClickListener(v -> finishSession(false));
        binding.skip.setOnClickListener(v -> finishSession(true));
        binding.upload.setOnClickListener(v -> uploadLatest());
        onSportChanged();
        renderDuration(0);
        updateControls();
        refreshSportCatalog();
    }

    private void onSportChanged() {
        if (binding == null || active || saving) return;
        AiSport sport = selectedSport();
        latest = null;
        binding.count.setText("0");
        binding.payload.setText("");
        binding.status.setText("状态：待机 · " + sport.displayName + " / " + sport.sdkName);
        binding.scoreLabel.setText(sport.onlyTime ? "时长成绩 / 毫秒" : "成绩 / 次");
        modes = sport.onlyTime ? Arrays.asList(AiSportMode.DURATION, AiSportMode.FREE)
                : Arrays.asList(AiSportMode.TIMER, AiSportMode.COUNT, AiSportMode.FREE);
        ArrayAdapter<AiSportMode> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, modes);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.modeSelector.setAdapter(adapter);
        binding.modeSelector.setSelection(sport.onlyTime ? 0 : 1);
        binding.targetCount.setText("");
        binding.targetCount.setError(null);
        onModeChanged();
        observeLatest(sport.sportId);
        updateControls();
        // D4：默认目标不再取本地常量；V78 起走 score/info 每日达标数（sport/ai/info 仅 frequency/兜底）。
        targetProfile = null;
        targetSource = "pending";
        refreshServerTarget(sport);
    }

    /**
     * 拉取服务端目标指标。失败即 fail-closed：清空目标、不允许开始，绝不回退本地默认值。
     */
    private void refreshServerTarget(AiSport sport) {
        if (binding == null) return;
        final int sportId = sport.sportId;
        binding.status.setText("正在获取服务端目标指标 · " + sport.displayName + "…");
        io.execute(() -> {
            try {
                // V78：每日达标数（score/info 链路）；scoreDate=null → 今天（yyyy-MM-dd）。
                AiTargetProfile profile = uploader.loadDailyTargetProfile(sportId, null);
                post(() -> {
                    if (binding == null || active || saving) return;
                    if (selectedSport().sportId != sportId) return;
                    targetProfile = profile;
                    targetSource = profile.source;
                    binding.targetCount.setText(String.valueOf(profile.targetCount()));
                    binding.status.setText("服务端指标 · " + profile.describe());
                    updateControls();
                });
            } catch (Exception | LinkageError e) {
                post(() -> {
                    if (binding == null || active || saving) return;
                    if (selectedSport().sportId != sportId) return;
                    targetProfile = null;
                    targetSource = "unavailable";
                    binding.targetCount.setText("");
                    binding.status.setText("服务端指标不可用 · 禁止本地合成 · " + e.getMessage());
                    updateControls();
                });
            }
        });
    }

    private void onModeChanged() {
        if (binding == null || active || saving || modes.isEmpty()) return;
        boolean targetVisible = hasTargetEditor();
        binding.targetCount.setVisibility(targetVisible ? View.VISIBLE : View.GONE);
        binding.targetCount.setHint(selectedMode() == AiSportMode.FREE
                ? R.string.target_count_optional : R.string.target_count);
        binding.targetCount.setError(null);
    }

    private boolean hasTargetEditor() {
        if (binding == null || modes.isEmpty()) return false;
        AiSportMode mode = selectedMode();
        return !selectedSport().onlyTime
                && (mode == AiSportMode.COUNT || mode == AiSportMode.FREE);
    }

    private void refreshSportCatalog() {
        io.execute(() -> {
            try {
                List<AiSport> remote = uploader.listSports();
                post(() -> {
                    if (active || saving) return;
                    int selectedId = selectedSport().sportId;
                    sports.clear();
                    sports.addAll(remote);
                    sportAdapter.notifyDataSetChanged();
                    int position = 0;
                    for (int i = 0; i < sports.size(); i++) {
                        if (sports.get(i).sportId == selectedId) position = i;
                    }
                    binding.sportSelector.setSelection(position);
                    onSportChanged();
                    binding.status.setText("服务器目录 · " + remote.size() + " 项");
                });
            } catch (Exception | LinkageError e) {
                post(() -> {
                    if (!active && !saving && latest == null) {
                        binding.status.setText("目录暂不可用 · 使用本地 20 项识别映射");
                    }
                });
            }
        });
    }

    private void observeLatest(int sportId) {
        if (latestSource != null) latestSource.removeObserver(latestObserver);
        latestSource = dao.observeLatestAiSport(sportId);
        latestSource.observe(getViewLifecycleOwner(), latestObserver);
    }

    private AiSport selectedSport() {
        int position = binding == null ? 1 : binding.sportSelector.getSelectedItemPosition();
        return sports.get(Math.max(0, Math.min(position, sports.size() - 1)));
    }

    private AiSportMode selectedMode() {
        int position = binding.modeSelector.getSelectedItemPosition();
        return modes.get(Math.max(0, Math.min(position, modes.size() - 1)));
    }

    private void startSession() {
        if (active || saving || binding == null) return;
        AiSport sport = selectedSport();
        AiSportMode mode = selectedMode();
        if (targetProfile == null) {
            binding.targetCount.setError("需先获取服务端目标指标");
            binding.status.setText("服务端指标未就绪（" + targetSource + "） · 未开始");
            return;
        }
        int requestedTarget = 0;
        try {
            if (hasTargetEditor()) {
                requestedTarget = AiSportSessionPlan.parseTarget(
                        binding.targetCount.getText().toString(), mode);
            }
            startedAt = System.currentTimeMillis();
            // D4：计划完全由服务端指标推导（frequency 决定时长），不再使用本地 cadence 常量/随机。
            sessionPlan = AiSportSessionPlan.fromServer(sport, mode, targetProfile, requestedTarget, startedAt);
        } catch (IllegalArgumentException e) {
            sessionPlan = null;
            binding.targetCount.setError("请输入 1–100000 的整数；自由模式可留空");
            binding.status.setText("目标次数无效 · 未开始");
            return;
        }
        active = true;
        latest = null;
        startedElapsed = SystemClock.elapsedRealtime();
        curve = sessionPlan.curve;
        binding.count.setText("0");
        binding.payload.setText("");
        String target = sessionPlan.targetCount > 0
                ? " · 目标 " + sessionPlan.targetCount + " 次 · 约 "
                        + Math.round(sessionPlan.targetCount * 60_000.0 / sessionPlan.durationMillis)
                        + " 次/分"
                : mode == AiSportMode.FREE && !sport.onlyTime ? " · 不限次数" : "";
        binding.status.setText("状态：生成中 · " + sport.displayName + " · "
                + mode.displayName + target);
        handler.post(ticker);
        updateControls();
    }

    /** @param uploadAfterSave skip button path: 按服务端达标指标生成完整表单，persist, then upload. */
    private void finishSession(boolean uploadAfterSave) {
        if (!active || saving || binding == null || sessionPlan == null) return;
        AiSport sport = selectedSport();
        AiSportMode mode = selectedMode();
        final JumpRopePayload payload;
        long elapsed;
        if (uploadAfterSave) {
            if (targetProfile == null) {
                binding.status.setText("跳过失败 · 服务端指标未就绪，禁止本地合成");
                return;
            }
            // D5：跳过等待 → 按服务端指标反推完整表单（score=number、timeConsume=number/frequency、speed=frequency），
            // 不再累积当前进度。
            payload = JumpRopePayload.forServerTarget(sport, mode, targetProfile, startedAt);
            elapsed = payload.timeConsume;
        } else {
            elapsed = Math.max(1_000L,
                    Math.min(sessionPlan.durationMillis, SystemClock.elapsedRealtime() - startedElapsed));
            payload = JumpRopePayload.forSession(sport, mode, sessionPlan, elapsed, startedAt,
                    targetProfile == null ? 0 : (int) targetProfile.taskId);
        }
        active = false;
        saving = true;
        handler.removeCallbacks(ticker);
        binding.count.setText(String.valueOf(payload.score));
        renderDuration(elapsed);
        binding.status.setText(uploadAfterSave
                ? "已跳过等待 · 按服务端指标生成完整表单（目标值反推）· 写入后自动上传…"
                : "正常结束 · 仅写入 Room，不自动上传…");
        updateControls();
        final boolean includeVideo = binding.withVideo.isChecked();
        Context context = requireContext().getApplicationContext();
        io.execute(() -> {
            try {
                WorkoutRecord saved = repository.finish(payload, includeVideo ? prepareVideo(context, sport) : "");
                post(() -> {
                    saving = false;
                    latest = saved;
                    renderRecord(saved);
                    if (uploadAfterSave) uploadLatest();
                    else binding.status.setText("已正常结束并保存 · PENDING · 未发起上传");
                });
            } catch (Exception e) {
                post(() -> {
                    saving = false;
                    binding.status.setText("保存失败 · " + e.getMessage());
                    updateControls();
                });
            }
        });
    }

    private String prepareVideo(Context context, AiSport sport) throws IOException {
        File out = new File(context.getFilesDir(), "ai/sport-" + sport.sportId + "-60s.mp4");
        if (out.isFile() && out.length() > 0) return out.getAbsolutePath();
        File parent = out.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("video directory");
        try (InputStream input = context.getAssets().open("jumprope-60s.mp4");
             OutputStream output = new FileOutputStream(out)) {
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = input.read(buffer)) != -1) output.write(buffer, 0, n);
        }
        return out.getAbsolutePath();
    }

    private void uploadLatest() {
        WorkoutRecord record = latest;
        if (record == null || active || saving || binding == null) return;
        binding.upload.setEnabled(false);
        binding.skip.setEnabled(false);
        binding.status.setText("上传中 · " + record.kind + " · 请勿重复提交");
        io.execute(() -> repository.upload(record.uuid, this::showRecord));
    }

    private void renderRecord(WorkoutRecord record) {
        if (binding == null) return;
        binding.count.setText(String.valueOf(record.count));
        renderDuration(record.durationSeconds * 1_000L);
        binding.status.setText(record.kind + " · Room #" + record.id + " · " + record.uploadStatus
                + (record.serverRecordId > 0 ? " · 服务端 #" + record.serverRecordId : ""));
        JumpRopePayload payload = JumpRopePayload.fromRecord(record);
        binding.payload.setText(new Gson().toJson(payload.toBody()));
        int modePosition = modePosition(record.type);
        if (modePosition >= 0) binding.modeSelector.setSelection(modePosition);
        binding.upload.setText("FAILED".equals(record.uploadStatus) ? "重试上传" : getString(R.string.upload_rope));
        updateControls();
    }

    private int modePosition(int type) {
        for (int i = 0; i < modes.size(); i++) if (modes.get(i).uploadType == type) return i;
        return -1;
    }

    private void updateControls() {
        if (binding == null) return;
        boolean idle = !active && !saving;
        binding.start.setEnabled(idle);
        binding.end.setEnabled(active && !saving);
        binding.skip.setEnabled(active && !saving);
        binding.sportSelector.setEnabled(idle);
        binding.modeSelector.setEnabled(idle);
        binding.targetCount.setEnabled(idle);
        binding.withVideo.setEnabled(idle);
        boolean uploadable = idle && latest != null && !"UPLOADING".equals(latest.uploadStatus)
                && !"UPLOADED".equals(latest.uploadStatus);
        binding.upload.setEnabled(uploadable);
    }

    private void showRecord(WorkoutRecord record, String message) {
        post(() -> {
            latest = record;
            renderRecord(record);
            binding.status.setText(message);
        });
    }

    private void post(Runnable action) {
        if (binding == null) return;
        View root = binding.getRoot();
        root.post(() -> {
            if (binding != null) action.run();
        });
    }

    private void renderDuration(long elapsed) {
        long seconds = elapsed / 1_000L;
        binding.duration.setText(String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60));
    }

    @Override public void onDestroyView() {
        handler.removeCallbacks(ticker);
        if (latestSource != null) latestSource.removeObserver(latestObserver);
        latestSource = null;
        binding = null;
        super.onDestroyView();
    }
}

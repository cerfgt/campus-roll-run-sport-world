package com.campus.rollrun.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.campus.rollrun.R;
import com.campus.rollrun.data.WorkoutDatabase;
import com.campus.rollrun.data.WorkoutRecord;
import com.campus.rollrun.databinding.FragmentRecordsBinding;
import com.campus.rollrun.databinding.ItemRecordBinding;
import com.campus.rollrun.run.RunDatabase;
import com.campus.rollrun.run.RunRecord;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class RecordsFragment extends Fragment {
    public RecordsFragment() { super(R.layout.fragment_records); }

    @Override public void onViewCreated(@NonNull View view, Bundle state) {
        FragmentRecordsBinding binding = FragmentRecordsBinding.bind(view);
        RecordsAdapter adapter = new RecordsAdapter();
        binding.recordsList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.recordsList.setAdapter(adapter);
        binding.empty.setText(R.string.history_loading);
        HistoryMediator timeline = new HistoryMediator(entries -> {
            adapter.submitList(entries);
            boolean empty = entries.isEmpty();
            binding.empty.setText(R.string.empty);
            binding.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.recordsList.setVisibility(empty ? View.GONE : View.VISIBLE);
        });
        RunDatabase.get(requireContext()).runs().observeAll()
                .observe(getViewLifecycleOwner(), timeline::setRuns);
        WorkoutDatabase.get(requireContext()).workoutDao().observeHistory()
                .observe(getViewLifecycleOwner(), timeline::setWorkouts);
    }

    private static final class RecordsAdapter extends ListAdapter<HistoryEntry, RecordHolder> {
        RecordsAdapter() {
            super(new DiffUtil.ItemCallback<HistoryEntry>() {
                @Override public boolean areItemsTheSame(@NonNull HistoryEntry a, @NonNull HistoryEntry b) { return a.id.equals(b.id); }
                @Override public boolean areContentsTheSame(@NonNull HistoryEntry a, @NonNull HistoryEntry b) {
                    return a.startedAtMillis == b.startedAtMillis && a.durationSeconds == b.durationSeconds
                            && a.kind.equals(b.kind) && a.count == b.count && a.totalSteps == b.totalSteps
                            && Double.compare(a.distanceMeters, b.distanceMeters) == 0 && a.status.equals(b.status);
                }
            });
        }

        @NonNull @Override public RecordHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new RecordHolder(ItemRecordBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override public void onBindViewHolder(@NonNull RecordHolder holder, int position) {
            HistoryEntry record = getItem(position);
            holder.binding.recordType.setText(record.kind + " / " + record.status);
            String when = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(record.startedAtMillis));
            String duration = String.format(Locale.ROOT, "%02d:%02d", record.durationSeconds / 60, record.durationSeconds % 60);
            StringBuilder summary = new StringBuilder(holder.itemView.getContext().getString(R.string.record_summary, when, duration));
            if (record.count > 0) summary.append(" · ").append(record.count).append(" 次");
            if (record.distanceMeters > 0) summary.append(" · ").append(String.format(Locale.ROOT, "%.2f km", record.distanceMeters / 1000));
            if (record.totalSteps > 0) summary.append(" · ").append(record.totalSteps).append(" 步");
            holder.binding.recordSummary.setText(summary);
        }
    }

    private static final class RecordHolder extends RecyclerView.ViewHolder {
        private final ItemRecordBinding binding;
        RecordHolder(ItemRecordBinding binding) { super(binding.getRoot()); this.binding = binding; }
    }

    private static final class HistoryMediator {
        private List<RunRecord> runs = new ArrayList<>();
        private List<WorkoutRecord> workouts = new ArrayList<>();
        private final Listener listener;
        HistoryMediator(Listener listener) { this.listener = listener; }
        void setRuns(List<RunRecord> values) { runs = values; publish(); }
        void setWorkouts(List<WorkoutRecord> values) { workouts = values; publish(); }
        private void publish() { listener.accept(HistoryEntry.merge(runs, workouts)); }
    }
    private interface Listener { void accept(List<HistoryEntry> entries); }
}

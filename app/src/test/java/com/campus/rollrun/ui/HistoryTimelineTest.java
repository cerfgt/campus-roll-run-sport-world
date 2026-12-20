package com.campus.rollrun.ui;

import com.campus.rollrun.data.WorkoutRecord;
import com.campus.rollrun.run.RunRecord;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class HistoryTimelineTest {
    @Test public void combinesRunsAndJumpRopesNewestFirst() {
        RunRecord run = new RunRecord("run-2", 2_000L, 3_000L, 1500, 600,
                1500, "[]", "{}", "PENDING", null);
        WorkoutRecord rope = new WorkoutRecord("JUMP_ROPE", 1_000L, 60);
        rope.id = 7;
        rope.count = 120;
        rope.uploadStatus = "UPLOADED";
        List<HistoryEntry> result = HistoryEntry.merge(Arrays.asList(run), Arrays.asList(rope));
        assertEquals(2, result.size());
        assertEquals("run-2", result.get(0).id);
        assertEquals("rope-7", result.get(1).id);
        assertEquals("UPLOADED", result.get(1).status);
        assertEquals(120, result.get(1).count);
    }

    @Test public void preservesEachAiSportDisplayName() {
        WorkoutRecord pushUp = new WorkoutRecord("俯卧撑", 1_000L, 60);
        pushUp.id = 8;
        pushUp.sportId = 3;
        HistoryEntry entry = HistoryEntry.merge(null, Collections.singletonList(pushUp)).get(0);
        assertEquals("俯卧撑", entry.kind);
        assertEquals("rope-8", entry.id);
    }

    @Test public void acceptsEmptySnapshots() {
        assertTrue(HistoryEntry.merge(null, Collections.emptyList()).isEmpty());
    }
}

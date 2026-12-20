package com.campus.rollrun.jumprope;

import static org.junit.Assert.assertEquals;

import com.campus.rollrun.data.WorkoutRecord;
import org.junit.Test;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public final class JumpRopeRepositoryTest {
    private static final class MemoryStore implements JumpRopeRepository.Store {
        final Map<Long, WorkoutRecord> values = new HashMap<>();
        long next = 1;
        @Override public long insert(WorkoutRecord r) { r.id = next; values.put(next++, r); return r.id; }
        @Override public WorkoutRecord byUuid(String uuid) {
            for (WorkoutRecord r : values.values()) if (r.uuid.equals(uuid)) return r;
            return null;
        }
        @Override public void update(WorkoutRecord r) { values.put(r.id, r); }
    }

    @Test public void resultIsStoredBeforeUploadAndFailedUploadCanRetry() {
        MemoryStore store = new MemoryStore();
        AtomicInteger calls = new AtomicInteger();
        JumpRopeRepository.Uploader uploader = new JumpRopeRepository.Uploader() {
            @Override public long upload(JumpRopePayload payload) {
                if (calls.incrementAndGet() == 1) throw new RuntimeException("offline");
                return 789L;
            }
            @Override public void attachVideo(long id, String path) { }
        };
        JumpRopeRepository repository = new JumpRopeRepository(store, uploader);
        JumpRopePayload payload = JumpRopePayload.create(2, true, 120, 60_000L, 1234L, "uuid-1", 0);
        WorkoutRecord saved = repository.finish(payload, "/video.mp4");
        assertEquals("PENDING", saved.uploadStatus);
        repository.upload(saved.uuid, (r, m) -> { });
        assertEquals("FAILED", saved.uploadStatus);
        repository.upload(saved.uuid, (r, m) -> { });
        assertEquals("UPLOADED", saved.uploadStatus);
        assertEquals(789L, saved.serverRecordId);
        assertEquals(2, calls.get());
    }

    @Test public void nonRopeTimerResultKeepsNameModeAndDerivedFieldsOnUpload() {
        MemoryStore store = new MemoryStore();
        final JumpRopePayload[] uploaded = new JumpRopePayload[1];
        JumpRopeRepository repository = new JumpRopeRepository(store, new JumpRopeRepository.Uploader() {
            @Override public long upload(JumpRopePayload payload) {
                uploaded[0] = payload;
                return 790L;
            }
            @Override public void attachVideo(long id, String path) { }
        });
        JumpRopePayload payload = JumpRopePayload.create(AiSportCatalog.require(3), AiSportMode.TIMER,
                137, 61_250L, 1234L, "pushup-uuid", 0);
        WorkoutRecord saved = repository.finish(payload, "");
        assertEquals("俯卧撑", saved.kind);
        assertEquals(1, saved.type);
        repository.upload(saved.uuid, (r, m) -> { });
        assertEquals("俯卧撑", uploaded[0].sportName);
        assertEquals(1, uploaded[0].type);
        assertEquals(120L, uploaded[0].speed);
        assertEquals("39.1", uploaded[0].consume);
        assertEquals("UPLOADED", saved.uploadStatus);
    }
}

package dev.lsh.downlink.store;

import dev.lsh.downlink.codec.payload.DeviceInfo;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

@Repository
public class BootSessionRepository {

    private final JdbcClient db;

    public BootSessionRepository(JdbcClient db) {
        this.db = db;
    }

    public long open(Instant firstSeenAt) {
        return db.sql("""
                        INSERT INTO boot_session (first_seen_at)
                        VALUES (?)
                        RETURNING id
                        """)
                .param(Timestamp.from(firstSeenAt))
                .query(Long.class)
                .single();
    }

    public void resolveT0(long id, Instant t0) {
        db.sql("UPDATE boot_session SET t0 = ? WHERE id = ?")
                .params(Timestamp.from(t0), id)
                .update();
    }

    public void applyDeviceInfo(long id, DeviceInfo info) {
        db.sql("""
                        UPDATE boot_session
                           SET fw_ver = ?, model_params = ?, model_cksum = ?,
                               n_channels = ?, window_len = ?
                         WHERE id = ?
                        """)
                .params(info.fwVer(), info.modelParams(), info.modelCksum(),
                        info.nChannels(), info.windowLen(), id)
                .update();
    }

    public void close(long id, Instant closedAt) {
        db.sql("UPDATE boot_session SET closed_at = ? WHERE id = ? AND closed_at IS NULL")
                .params(Timestamp.from(closedAt), id)
                .update();
    }

    public Optional<BootSession> find(long id) {
        return db.sql("SELECT * FROM boot_session WHERE id = ?")
                .param(id)
                .query(BootSession.class)
                .optional();
    }

    /** 아직 닫히지 않은 가장 최근 세션. 앱을 재시작해도 이어서 쓰기 위한 것. */
    public Optional<BootSession> findOpen() {
        return db.sql("""
                        SELECT * FROM boot_session
                         WHERE closed_at IS NULL
                         ORDER BY id DESC
                         LIMIT 1
                        """)
                .query(BootSession.class)
                .optional();
    }
}

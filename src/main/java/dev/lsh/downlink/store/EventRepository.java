package dev.lsh.downlink.store;

import dev.lsh.downlink.codec.payload.Event;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

@Repository
public class EventRepository {

    private static final String INSERT = """
            INSERT INTO evt_event (
                boot_session_id, ts, ts_ms, seq, received_at,
                mse, z_max, worst_ch, alarm_flags, event_id,
                err_ch_0, err_ch_1, err_ch_2, err_ch_3, err_ch_4, err_ch_5
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (boot_session_id, ts_ms) DO NOTHING
            """;

    private final JdbcClient db;

    public EventRepository(JdbcClient db) {
        this.db = db;
    }

    /** @return 삽입된 행 수. 중복이면 0. */
    public int insert(BootSession session, Event e, int seq, Instant receivedAt) {
        return db.sql(INSERT)
                .params(
                        session.id(),
                        Timestamp.from(session.toInstant(e.tsMs())),
                        e.tsMs(),
                        seq,
                        Timestamp.from(receivedAt),

                        e.mse(),
                        e.zMax(),
                        e.worstCh(),
                        e.alarmFlags(),
                        e.eventId(),

                        e.errCh().get(0),
                        e.errCh().get(1),
                        e.errCh().get(2),
                        e.errCh().get(3),
                        e.errCh().get(4),
                        e.errCh().get(5))
                .update();
    }
}

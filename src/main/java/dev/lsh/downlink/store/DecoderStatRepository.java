package dev.lsh.downlink.store;

import dev.lsh.downlink.codec.DecoderStats;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

@Repository
public class DecoderStatRepository {

    private static final String INSERT = """
            INSERT INTO decoder_stat (
                boot_session_id, reader_started_at, captured_at,
                err_version, err_length, err_crc, lost_frames, unknown_type
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private final JdbcClient db;

    public DecoderStatRepository(JdbcClient db) {
        this.db = db;
    }

    /** @param bootSessionId 세션이 열리기 전이면 null */
    public void insert(Long bootSessionId,
                       Instant readerStartedAt,
                       Instant capturedAt,
                       DecoderStats stats,
                       long unknownType) {
        db.sql(INSERT)
                .params(
                        bootSessionId,
                        Timestamp.from(readerStartedAt),
                        Timestamp.from(capturedAt),

                        stats.errVersion(),
                        stats.errLength(),
                        stats.errCrc(),
                        stats.lostFrames(),
                        unknownType)
                .update();
    }
}

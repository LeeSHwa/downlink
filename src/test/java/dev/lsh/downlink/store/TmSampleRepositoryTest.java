package dev.lsh.downlink.store;

import dev.lsh.downlink.TestcontainersConfiguration;
import dev.lsh.downlink.codec.FrameDecoder;
import dev.lsh.downlink.codec.payload.Telemetry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class TmSampleRepositoryTest {

    private static final byte[] TM_FRAME = HexFormat.ofDelimiter(" ").parseHex(
            "AA 55 01 01 01 00 7E 00 DF 05 00 00 04 32 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "78 8B");

    @Autowired TmSampleRepository repo;
    @Autowired BootSessionRepository sessions;
    @Autowired JdbcTemplate jdbc;

    BootSession session;
    Telemetry tm;
    Instant receivedAt;

    @BeforeEach
    void setUp() {
        receivedAt = Instant.parse("2026-08-21T09:00:00Z");

        long id = sessions.open(receivedAt);
        sessions.resolveT0(id, receivedAt.minusMillis(1503));
        session = sessions.find(id).orElseThrow();

        tm = Telemetry.parse(new FrameDecoder().push(TM_FRAME, 0, TM_FRAME.length).get(0));
    }

    @Test
    void 한_프레임이_표본_수만큼_행이_된다() {
        int inserted = repo.insertAll(session, tm, 1, receivedAt);

        assertThat(inserted).isEqualTo(4);
        assertThat(count()).isEqualTo(4);
    }

    @Test
    void 같은_프레임을_두_번_넣어도_늘지_않는다() {
        repo.insertAll(session, tm, 1, receivedAt);
        int again = repo.insertAll(session, tm, 1, receivedAt);

        assertThat(again).isZero();
        assertThat(count()).isEqualTo(4);
    }

    @Test
    void 물리량이_손실없이_저장된다() {
        repo.insertAll(session, tm, 1, receivedAt);

        Map<String, Object> row = jdbc.queryForMap("""
                SELECT * FROM tm_sample
                 WHERE boot_session_id = ? ORDER BY ts_ms LIMIT 1
                """, session.id());

        assertThat(row.get("v_vddreg")).isEqualTo(new BigDecimal("1068.9"));
        assertThat(row.get("v_vdda25")).isEqualTo(new BigDecimal("2399.0"));
        assertThat(row.get("i_vddreg")).isEqualTo(new BigDecimal("1074.2"));
        assertThat(row.get("i_vdd25")).isEqualTo(new BigDecimal("18.5"));
        assertThat(row.get("temp_c")).isEqualTo(new BigDecimal("27.5000"));
        assertThat(row.get("p1_acc_mean")).isEqualTo(new BigDecimal("945608.00"));
        assertThat(row.get("acc_n")).isEqualTo(4);
    }

    @Test
    void 표본_시각이_기준시각에서_전개된다() {
        repo.insertAll(session, tm, 1, receivedAt);

        // t0 = 09:00:00 - 1503ms 이고 표본은 1503 / 2003 / 2503 / 3003 ms
        assertThat(jdbc.queryForList("""
                        SELECT ts FROM tm_sample
                         WHERE boot_session_id = ? ORDER BY ts_ms
                        """, Instant.class, session.id()))
                .containsExactly(
                        Instant.parse("2026-08-21T09:00:00Z"),
                        Instant.parse("2026-08-21T09:00:00.500Z"),
                        Instant.parse("2026-08-21T09:00:01Z"),
                        Instant.parse("2026-08-21T09:00:01.500Z"));
    }

    private int count() {
        return jdbc.queryForObject(
                "SELECT count(*) FROM tm_sample WHERE boot_session_id = ?",
                Integer.class, session.id());
    }
}

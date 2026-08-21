package dev.lsh.downlink.store;

import dev.lsh.downlink.codec.payload.Sample;
import dev.lsh.downlink.codec.payload.Telemetry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Repository
public class TmSampleRepository {

    private static final String INSERT = """
            INSERT INTO tm_sample (
                boot_session_id, ts, ts_ms, seq, received_at,
                v_vddreg, v_vdda25, v_vdd25, v_vdda_reg,
                i_vddreg, i_vdda25, i_vdd25, i_vdda_reg,
                temp_c, acc_n, p1_acc_mean,
                hart2, hart3, hart4
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (boot_session_id, ts_ms) DO NOTHING
            """;

    private final JdbcTemplate jdbc;

    public TmSampleRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 한 프레임의 표본을 한 번에 적재한다.
     *
     * @return 실제로 삽입된 행 수. 중복이면 그만큼 줄어든다.
     */
    public int insertAll(BootSession session, Telemetry tm, int seq, Instant receivedAt) {
        List<Object[]> rows = new ArrayList<>(tm.nSamples());

        for (int i = 0; i < tm.nSamples(); i++) {
            long tsMs = tm.tsMs(i);
            rows.add(toRow(session, tm.samples().get(i), tsMs, seq, receivedAt));
        }

        int inserted = 0;
        for (int n : jdbc.batchUpdate(INSERT, rows)) {
            inserted += n;
        }
        return inserted;
    }

    private static Object[] toRow(BootSession session, Sample s,
                                  long tsMs, int seq, Instant receivedAt) {
        return new Object[]{
                session.id(),
                Timestamp.from(session.toInstant(tsMs)),
                tsMs,
                seq,
                Timestamp.from(receivedAt),

                milli(s.vDmV().get(Sample.VDDREG)),
                milli(s.vDmV().get(Sample.VDDA25)),
                milli(s.vDmV().get(Sample.VDD25)),
                milli(s.vDmV().get(Sample.VDDA_REG)),

                milli(s.iDmA().get(Sample.VDDREG)),
                milli(s.iDmA().get(Sample.VDDA25)),
                milli(s.iDmA().get(Sample.VDD25)),
                milli(s.iDmA().get(Sample.VDDA_REG)),

                celsius(s.tempQ16()),
                s.accN(),
                accMean(s.p1AccQ4()),

                s.hart().get(0),
                s.hart().get(1),
                s.hart().get(2)
        };
    }

    // 부호화 값에서 곧바로 BigDecimal 을 만든다. double 을 거치면 1068.9 같은 값이
    // 근사되지만, 배율만 지정하면 원본 정수 그대로라 손실이 없다.

    /** 0.1 단위 정수 → mV 또는 mA */
    private static BigDecimal milli(int deci) {
        return BigDecimal.valueOf(deci, 1);
    }

    /** 1/16 단위 정수 → °C. 0.0625 단위라 소수 4자리로 딱 떨어진다. */
    private static BigDecimal celsius(int q16) {
        return BigDecimal.valueOf(q16).divide(BigDecimal.valueOf(16), 4, RoundingMode.UNNECESSARY);
    }

    /** 1/4 단위 정수 → 원시 단위. 0.25 단위라 소수 2자리면 충분하다. */
    private static BigDecimal accMean(long q4) {
        return BigDecimal.valueOf(q4).divide(BigDecimal.valueOf(4), 2, RoundingMode.UNNECESSARY);
    }
}

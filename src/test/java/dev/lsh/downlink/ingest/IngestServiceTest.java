package dev.lsh.downlink.ingest;

import dev.lsh.downlink.TestcontainersConfiguration;
import dev.lsh.downlink.codec.Frame;
import dev.lsh.downlink.codec.FrameDecoder;
import dev.lsh.downlink.codec.FrameEncoder;
import dev.lsh.downlink.codec.TestVectors;
import dev.lsh.downlink.codec.payload.DeviceInfo;
import dev.lsh.downlink.codec.payload.Event;
import dev.lsh.downlink.codec.payload.Telemetry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 바이트 스트림에서 DB 행까지 전 구간. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class IngestServiceTest {

    @Autowired IngestService ingest;
    @Autowired JdbcTemplate jdbc;

    FrameDecoder decoder;
    Instant now;

    @BeforeEach
    void setUp() {
        decoder = new FrameDecoder();
        now = Instant.parse("2026-08-21T09:00:10Z");
    }

    /** 기존 텔레메트리 벡터의 페이로드에서 기준 시각만 바꾼다. */
    private static byte[] telemetry(int seq, long baseTsMs) {
        byte[] payload = TestVectors.payloadOf(TestVectors.TM_FRAME);
        payload[0] = (byte) (baseTsMs & 0xFF);
        payload[1] = (byte) ((baseTsMs >>> 8) & 0xFF);
        payload[2] = (byte) ((baseTsMs >>> 16) & 0xFF);
        payload[3] = (byte) ((baseTsMs >>> 24) & 0xFF);
        return FrameEncoder.encode(Telemetry.TYPE, seq, payload);
    }

    private List<Frame> decode(byte[]... frames) {
        return decoder.push(TestVectors.concat(frames), 0,
                TestVectors.concat(frames).length);
    }

    @Test
    void 바이트를_넣으면_표본이_행으로_남는다() {
        byte[] stream = TestVectors.concat(
                FrameEncoder.encode(DeviceInfo.TYPE, 4, new byte[DeviceInfo.BYTES]),
                telemetry(5, 10_000));

        ingest.accept(decoder.push(stream, 0, stream.length), now);

        assertThat(count("tm_sample")).isEqualTo(4);
        assertThat(count("boot_session")).isEqualTo(1);
    }

    @Test
    void 부팅_시험_프레임은_기준시각을_오염시키지_않는다() {
        // 보드는 기동 직후 값이 고정된 시험 프레임부터 내보낸다.
        // 거기 실린 시각은 실제 가동시간이 아니므로 기준으로 삼으면 안 된다.
        byte[] stream = TestVectors.concat(
                TestVectors.UNKNOWN_TYPE_FRAME,                                   // seq 0
                TestVectors.TM_FRAME,                                             // seq 1, baseTs=1503
                TestVectors.EVENT_FRAME,                                          // seq 2
                TestVectors.EVENT_ACTIVE_FRAME,                                   // seq 3
                FrameEncoder.encode(DeviceInfo.TYPE, 4, new byte[DeviceInfo.BYTES]),
                telemetry(5, 10_000));                                            // 첫 실데이터

        ingest.accept(decoder.push(stream, 0, stream.length), now);

        // 시험 프레임 구간의 표본과 이벤트는 버려지고, 실데이터만 남는다.
        assertThat(count("tm_sample")).isEqualTo(4);
        assertThat(count("evt_event")).isZero();

        // t0 = 09:00:10 - 10000ms = 09:00:00
        // TIMESTAMPTZ 는 시점을 담으므로 Instant 로 읽는다. Map 으로 꺼내면
        // 세션 타임존으로 렌더된 문자열이라 비교가 어긋난다.
        assertThat(jdbc.queryForObject(
                "SELECT t0 FROM boot_session ORDER BY id DESC LIMIT 1", Instant.class))
                .isEqualTo(Instant.parse("2026-08-21T09:00:00Z"));

        // 표본 시각도 그 기준에서 전개된다.
        assertThat(jdbc.queryForList("SELECT ts FROM tm_sample ORDER BY ts_ms", Instant.class))
                .containsExactly(
                        Instant.parse("2026-08-21T09:00:10Z"),
                        Instant.parse("2026-08-21T09:00:10.500Z"),
                        Instant.parse("2026-08-21T09:00:11Z"),
                        Instant.parse("2026-08-21T09:00:11.500Z"));
    }

    @Test
    void 기준시각_확정_이후의_이벤트는_적재된다() {
        byte[] stream = TestVectors.concat(
                FrameEncoder.encode(DeviceInfo.TYPE, 4, new byte[DeviceInfo.BYTES]),
                telemetry(5, 10_000),
                TestVectors.EVENT_ACTIVE_FRAME);   // eventId=7, EDGE_UP

        ingest.accept(decoder.push(stream, 0, stream.length), now);

        Map<String, Object> e = jdbc.queryForMap(
                "SELECT event_id, worst_ch, alarm_flags FROM evt_event LIMIT 1");

        assertThat(e.get("event_id")).isEqualTo(7);
        assertThat(e.get("worst_ch")).isEqualTo(4);
        assertThat(e.get("alarm_flags")).isEqualTo(
                Event.ALARM_MSE | Event.ALARM_Z | Event.OVER_MSE
                        | Event.OVER_Z | Event.EDGE_UP);
    }

    @Test
    void 미정의_TYPE은_아무것도_남기지_않는다() {
        byte[] stream = TestVectors.concat(
                FrameEncoder.encode(DeviceInfo.TYPE, 4, new byte[DeviceInfo.BYTES]),
                telemetry(5, 10_000),
                FrameEncoder.encode(0x7F, 6, new byte[8]));

        ingest.accept(decoder.push(stream, 0, stream.length), now);

        assertThat(count("tm_sample")).isEqualTo(4);
        assertThat(count("evt_event")).isZero();
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }
}

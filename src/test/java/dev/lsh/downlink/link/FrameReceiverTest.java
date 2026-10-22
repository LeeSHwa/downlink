package dev.lsh.downlink.link;

import dev.lsh.downlink.TestcontainersConfiguration;
import dev.lsh.downlink.codec.FrameDecoder;
import dev.lsh.downlink.codec.FrameDispatcher;
import dev.lsh.downlink.codec.FrameEncoder;
import dev.lsh.downlink.codec.TestVectors;
import dev.lsh.downlink.codec.payload.DeviceInfo;
import dev.lsh.downlink.codec.payload.Event;
import dev.lsh.downlink.codec.payload.Telemetry;
import dev.lsh.downlink.ingest.BootSessionManager;
import dev.lsh.downlink.ingest.IngestService;
import dev.lsh.downlink.store.BootSessionRepository;
import dev.lsh.downlink.store.EventRepository;
import dev.lsh.downlink.store.TmSampleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static dev.lsh.downlink.codec.TestVectors.*;
import static org.assertj.core.api.Assertions.assertThat;

/** 옥텟 뭉치에서 DB 행까지. 포트 없이 배열로만 시험한다. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class FrameReceiverTest {

    @Autowired BootSessionRepository sessionRepo;
    @Autowired TmSampleRepository tmRepo;
    @Autowired EventRepository evtRepo;
    @Autowired JdbcTemplate jdbc;

    FrameReceiver receiver;

    @BeforeEach
    void setUp() {
        // 디코더와 세션 매니저는 상태를 든 싱글턴이고 그 상태는 롤백되지 않는다.
        // 리포지토리만 빌려 파이프라인을 새로 조립해 매 테스트를 깨끗하게 시작한다.
        IngestService ingest = new IngestService(
                new FrameDispatcher(),
                new BootSessionManager(sessionRepo),
                tmRepo,
                evtRepo);

        receiver = new FrameReceiver(new FrameDecoder(), ingest);
    }

    @Test
    void 부팅_시험_프레임_구간은_세션만_열고_적재하지_않는다() {
        byte[] stream = bootStream();

        receiver.onBytes(stream, stream.length);

        assertThat(count("boot_session")).isEqualTo(1);
        assertThat(count("tm_sample")).isZero();
        assertThat(count("evt_event")).isZero();
        assertThat(latestT0()).isNull();
    }

    @Test
    void 한_옥텟씩_넣어도_결과가_같다() {
        feed(bootStream(), 1);

        assertThat(count("boot_session")).isEqualTo(1);
        assertThat(count("tm_sample")).isZero();
        assertThat(count("evt_event")).isZero();
        assertThat(receiver.stats().resync()).isZero();
    }

    @Test
    void 임의_크기로_쪼개도_결과가_같다() {
        feed(bootStream(), 100);

        assertThat(count("boot_session")).isEqualTo(1);
        assertThat(count("tm_sample")).isZero();
        assertThat(count("evt_event")).isZero();
        assertThat(receiver.stats().resync()).isZero();
    }

    @Test
    void 실데이터가_들어오면_표본이_행으로_남는다() {
        byte[] stream = TestVectors.concat(
                deviceInfo(4),
                telemetry(5, 10_000));

        receiver.onBytes(stream, stream.length);

        assertThat(count("tm_sample")).isEqualTo(4);
        assertThat(latestT0()).isNotNull();
    }

    @Test
    void 프레임_하나가_실패해도_다음_프레임은_적재된다() {
        byte[] stream = TestVectors.concat(
                deviceInfo(4),
                telemetry(5, 10_000),
                brokenEvent(6),
                goodEvent(7));

        receiver.onBytes(stream, stream.length);

        assertThat(count("tm_sample")).isEqualTo(4);
        assertThat(count("evt_event")).isEqualTo(1);
    }

    @Test
    void 읽은_옥텟이_없으면_아무_일도_없다() {
        receiver.onBytes(new byte[4096], 0);

        assertThat(count("boot_session")).isZero();
        assertThat(count("tm_sample")).isZero();
    }

    // ------------------------------------------------------------ 거들 것들

    /** 실제 시리얼처럼 버퍼 하나를 재사용하며 chunk 옥텟씩 밀어 넣는다. */
    private void feed(byte[] stream, int chunk) {
        byte[] buf = new byte[chunk];

        for (int pos = 0; pos < stream.length; pos += chunk) {
            int n = Math.min(chunk, stream.length - pos);
            System.arraycopy(stream, pos, buf, 0, n);
            receiver.onBytes(buf, n);
        }
    }

    private static byte[] bootStream() {
        return TestVectors.concat(
                UNKNOWN_TYPE_FRAME,     // A.4  seq 0
                TM_FRAME,               // A.2  seq 1
                EVENT_FRAME,            // A.3  seq 2
                EVENT_ACTIVE_FRAME);    // A.5  seq 3
    }

    private static byte[] deviceInfo(int seq) {
        return FrameEncoder.encode(DeviceInfo.TYPE, seq, new byte[DeviceInfo.BYTES]);
    }

    private static byte[] telemetry(int seq, long baseTsMs) {
        byte[] payload = TestVectors.payloadOf(TM_FRAME);
        payload[0] = (byte) (baseTsMs & 0xFF);
        payload[1] = (byte) ((baseTsMs >>> 8) & 0xFF);
        payload[2] = (byte) ((baseTsMs >>> 16) & 0xFF);
        payload[3] = (byte) ((baseTsMs >>> 24) & 0xFF);
        return FrameEncoder.encode(Telemetry.TYPE, seq, payload);
    }

    /** CRC 는 맞지만 worst_ch 가 범위 밖이라 파서가 거부한다. */
    private static byte[] brokenEvent(int seq) {
        byte[] payload = TestVectors.payloadOf(EVENT_ACTIVE_FRAME);
        payload[12] = 9;
        return FrameEncoder.encode(Event.TYPE, seq, payload);
    }

    private static byte[] goodEvent(int seq) {
        return FrameEncoder.encode(Event.TYPE, seq, TestVectors.payloadOf(EVENT_ACTIVE_FRAME));
    }

    private Instant latestT0() {
        return jdbc.queryForObject(
                "SELECT t0 FROM boot_session ORDER BY id DESC LIMIT 1", Instant.class);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }
}

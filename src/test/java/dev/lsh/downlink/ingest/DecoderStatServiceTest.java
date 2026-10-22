package dev.lsh.downlink.ingest;

import dev.lsh.downlink.TestcontainersConfiguration;
import dev.lsh.downlink.codec.FrameDecoder;
import dev.lsh.downlink.codec.FrameDispatcher;
import dev.lsh.downlink.codec.TestVectors;
import dev.lsh.downlink.store.BootSessionRepository;
import dev.lsh.downlink.store.DecoderStatRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class DecoderStatServiceTest {

    @Autowired BootSessionRepository sessions;
    @Autowired DecoderStatRepository statRepo;
    @Autowired JdbcTemplate jdbc;

    FrameDecoder decoder;
    FrameDispatcher dispatcher;
    DecoderStatService service;

    @BeforeEach
    void setUp() {
        // 계수기를 이 테스트가 직접 올릴 수 있어야 하므로 손으로 조립한다
        decoder = new FrameDecoder();
        dispatcher = new FrameDispatcher();
        service = new DecoderStatService(decoder, dispatcher, sessions, statRepo);
    }

    @Test
    void 아무것도_안_받았어도_스냅샷은_남는다() {
        service.capture();

        assertThat(count()).isEqualTo(1);
        assertThat(latest("err_crc")).isZero();
        assertThat(latest("lost_frames")).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT boot_session_id FROM decoder_stat", Long.class)).isNull();
    }

    @Test
    void 계수기_값이_그대로_실린다() {
        byte[] broken = TestVectors.TM_FRAME.clone();
        broken[20] ^= 0xFF;                                   // CRC 가 깨진다
        decoder.push(broken, 0, broken.length);

        dispatcher.dispatch(TestVectors.frameOf(TestVectors.UNKNOWN_TYPE_FRAME));

        service.capture();

        assertThat(latest("err_crc")).isEqualTo(1);
        assertThat(latest("unknown_type")).isEqualTo(1);
    }

    @Test
    void 세션이_열려_있으면_그_세션에_붙는다() {
        long sessionId = sessions.open(Instant.parse("2026-08-25T09:00:00Z"));

        service.capture();

        assertThat(jdbc.queryForObject(
                "SELECT boot_session_id FROM decoder_stat", Long.class)).isEqualTo(sessionId);
    }

    @Test
    void 여러_번_찍어도_reader_started_at_은_같다() {
        service.capture();
        service.capture();

        List<Instant> startedAt = jdbc.queryForList(
                "SELECT reader_started_at FROM decoder_stat ORDER BY id", Instant.class);

        assertThat(startedAt).hasSize(2);
        assertThat(startedAt.get(0)).isEqualTo(startedAt.get(1));
    }

    private int count() {
        return jdbc.queryForObject("SELECT count(*) FROM decoder_stat", Integer.class);
    }

    private long latest(String column) {
        return jdbc.queryForObject(
                "SELECT " + column + " FROM decoder_stat ORDER BY id DESC LIMIT 1", Long.class);
    }
}

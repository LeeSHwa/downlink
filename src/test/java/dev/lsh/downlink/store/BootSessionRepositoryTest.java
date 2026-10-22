package dev.lsh.downlink.store;

import dev.lsh.downlink.TestcontainersConfiguration;
import dev.lsh.downlink.codec.payload.DeviceInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class BootSessionRepositoryTest {

    @Autowired
    BootSessionRepository repo;

    @Test
    void 세션을_열고_다시_읽는다() {
        Instant at = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        long id = repo.open(at);
        BootSession s = repo.find(id).orElseThrow();

        assertThat(s.id()).isEqualTo(id);
        assertThat(s.firstSeenAt()).isEqualTo(at);
        assertThat(s.t0()).isNull();
        assertThat(s.hasT0()).isFalse();
        assertThat(s.fwVer()).isNull();
        assertThat(s.closedAt()).isNull();
    }

    @Test
    void 기준시각을_확정하면_절대시각을_계산할_수_있다() {
        Instant at = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        long id = repo.open(at);

        Instant t0 = at.minusMillis(8000);
        repo.resolveT0(id, t0);

        BootSession s = repo.find(id).orElseThrow();
        assertThat(s.hasT0()).isTrue();
        assertThat(s.toInstant(8000)).isEqualTo(at);
    }

    @Test
    void 장비_정보를_반영한다() {
        long id = repo.open(Instant.now());
        repo.applyDeviceInfo(id, new DeviceInfo(0x0102, 123456, 3.5, 6, 64));

        BootSession s = repo.find(id).orElseThrow();

        assertThat(s.fwVer()).isEqualTo(0x0102);
        assertThat(s.modelParams()).isEqualTo(123456);
        assertThat(s.modelCksum()).isEqualTo(3.5);
        assertThat(s.nChannels()).isEqualTo(6);
        assertThat(s.windowLen()).isEqualTo(64);
    }

    @Test
    void 닫힌_세션은_열린_세션_조회에서_빠진다() {
        long id = repo.open(Instant.now());
        assertThat(repo.findOpen().orElseThrow().id()).isEqualTo(id);

        repo.close(id, Instant.now());

        assertThat(repo.findOpen().map(BootSession::id).orElse(-1L)).isNotEqualTo(id);
    }
}

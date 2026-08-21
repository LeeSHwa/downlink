package dev.lsh.downlink.codec.payload;

import dev.lsh.downlink.codec.FrameEncoder;
import dev.lsh.downlink.codec.TestVectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** 텔레메트리 페이로드 복호화. */
class TelemetryTest {

    Telemetry t;

    @BeforeEach
    void setUp() {
        t = Telemetry.parse(TestVectors.frameOf(TestVectors.TM_FRAME));
    }

    @Test
    void 페이로드_머리부분() {
        assertThat(t.baseTsMs()).isEqualTo(1503);
        assertThat(t.nSamples()).isEqualTo(4);
        assertThat(t.intervalCs()).isEqualTo(50);
        assertThat(t.payloadLen()).isEqualTo(126);
    }

    @Test
    void 표본_시각은_간격만큼_전개된다() {
        // ts_ms(i) = base + i × interval_cs × 10
        assertThat(t.tsMs(0)).isEqualTo(1503);
        assertThat(t.tsMs(1)).isEqualTo(2003);
        assertThat(t.tsMs(2)).isEqualTo(2503);
        assertThat(t.tsMs(3)).isEqualTo(3003);
    }

    @Test
    void 표본_원시값() {
        Sample s = t.samples().get(0);

        assertThat(s.vDmV()).containsExactly(10689, 23990, 23990, 10440);
        assertThat(s.iDmA()).containsExactly(10742, 368, 185, 940);
        assertThat(s.tempQ16()).isEqualTo(440);
        assertThat(s.accN()).isEqualTo(4);
        assertThat(s.p1AccQ4()).isEqualTo(3782432);
        assertThat(s.hart()).containsExactly(0, 0, 0);
    }

    @Test
    void 스케일링() {
        Sample s = t.samples().get(0);

        assertThat(s.tempC()).isEqualTo(27.5);
        assertThat(s.p1AccMean()).isEqualTo(945608.0);

        assertThat(s.voltMv(Sample.VDDREG)).isCloseTo(1068.9, within(1e-9));
        assertThat(s.voltMv(Sample.VDDA25)).isCloseTo(2399.0, within(1e-9));
        assertThat(s.currMa(Sample.VDDREG)).isCloseTo(1074.2, within(1e-9));
        assertThat(s.currMa(Sample.VDD25)).isCloseTo(18.5, within(1e-9));
    }

    @Test
    void 표본_4개가_모두_같다() {
        List<Sample> s = t.samples();

        assertThat(s).hasSize(4);
        assertThat(s.get(1)).isEqualTo(s.get(0));
        assertThat(s.get(2)).isEqualTo(s.get(0));
        assertThat(s.get(3)).isEqualTo(s.get(0));
    }
}

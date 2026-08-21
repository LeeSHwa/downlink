package dev.lsh.downlink.codec.payload;

import dev.lsh.downlink.codec.FrameEncoder;
import dev.lsh.downlink.codec.TestVectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** 이벤트 페이로드 복호화. */
class EventTest {

    Event e;

    @BeforeEach
    void setUp() {
        e = Event.parse(TestVectors.frameOf(TestVectors.EVENT_FRAME));
    }

    /** 시험 벡터의 errCh 를 빌려 임의 플래그의 이벤트를 만든다. */
    private Event withFlags(int flags, int eventId) {
        return new Event(1000, 0.1f, 0.2f, 0, flags, eventId, e.errCh());
    }

    @Test
    void 스칼라_필드() {
        assertThat(e.tsMs()).isEqualTo(2000);
        assertThat(e.mse()).isCloseTo(0.00123f, within(1e-7f));
        assertThat(e.zMax()).isCloseTo(1.85f, within(1e-6f));
        assertThat(e.worstCh()).isEqualTo(3);
        assertThat(e.alarmFlags()).isEqualTo(0x01);
    }

    @Test
    void 채널별_재구성오차() {
        assertThat(e.errCh()).hasSize(6);

        float[] expected = {0.0012f, 0.0034f, 0.0021f, 0.0450f, 0.0011f, 0.0009f};
        for (int i = 0; i < expected.length; i++) {
            assertThat(e.errCh().get(i))
                    .as("errCh[%d]", i)
                    .isCloseTo(expected[i], within(1e-7f));
        }
    }

    @Test
    void 예약구간이_0이면_정상_구간으로_읽힌다() {
        assertThat(e.eventId()).isEqualTo(Event.NO_EVENT);
        assertThat(e.inEvent()).isFalse();
    }

    @Test
    void 지속경보_비트() {
        assertThat(e.alarmMse()).isTrue();
        assertThat(e.alarmZ()).isFalse();
        assertThat(e.hasAlarm()).isTrue();
    }

    @Test
    void 알람이_없으면_hasAlarm은_거짓() {
        Event none = withFlags(0x00, Event.NO_EVENT);

        assertThat(none.hasAlarm()).isFalse();
        assertThat(none.inEvent()).isFalse();
    }

    @Test
    void 순간초과와_지속경보는_별개_비트() {
        // 지속 경보가 뜨기 전, 순간 초과만 켜진 구간
        Event rising = withFlags(Event.OVER_MSE | Event.OVER_Z, Event.NO_EVENT);

        assertThat(rising.overMse()).isTrue();
        assertThat(rising.overZ()).isTrue();
        assertThat(rising.alarmMse()).isFalse();
        assertThat(rising.hasAlarm()).isFalse();
    }

    @Test
    void 이벤트_시작_프레임() {
        Event up = withFlags(Event.ALARM_MSE | Event.EDGE_UP, 7);

        assertThat(up.edgeUp()).isTrue();
        assertThat(up.edgeDown()).isFalse();
        assertThat(up.inEvent()).isTrue();
        assertThat(up.eventId()).isEqualTo(7);
    }

    @Test
    void 이벤트_종료_프레임도_event_id를_유지한다() {
        // 종료 프레임에 n 을 남겨야 마지막 표본까지 이벤트에 귀속된다.
        Event down = withFlags(Event.EDGE_DOWN, 7);

        assertThat(down.edgeDown()).isTrue();
        assertThat(down.inEvent()).isTrue();
        assertThat(down.eventId()).isEqualTo(7);
    }

    @Test
    void 이벤트_진행중_프레임을_복호화한다() {
        Event a = Event.parse(TestVectors.frameOf(TestVectors.EVENT_ACTIVE_FRAME));

        assertThat(a.tsMs()).isEqualTo(120000);
        assertThat(a.mse()).isCloseTo(0.20293334f, within(1e-7f));
        assertThat(a.zMax()).isCloseTo(210.5f, within(1e-4f));
        assertThat(a.worstCh()).isEqualTo(4);
        assertThat(a.alarmFlags()).isEqualTo(0x1F);
        assertThat(a.eventId()).isEqualTo(7);

        assertThat(a.alarmMse()).isTrue();
        assertThat(a.alarmZ()).isTrue();
        assertThat(a.overMse()).isTrue();
        assertThat(a.overZ()).isTrue();
        assertThat(a.edgeUp()).isTrue();
        assertThat(a.edgeDown()).isFalse();
        assertThat(a.inEvent()).isTrue();
    }

    @Test
    void worstCh는_errCh의_최댓값_색인과_일치한다() {
        // 필드 정렬이 한 칸이라도 밀리면 깨진다.
        Event a = Event.parse(TestVectors.frameOf(TestVectors.EVENT_ACTIVE_FRAME));

        int maxIdx = 0;
        for (int i = 1; i < a.errCh().size(); i++) {
            if (a.errCh().get(i) > a.errCh().get(maxIdx)) {
                maxIdx = i;
            }
        }
        assertThat(maxIdx).isEqualTo(a.worstCh());
        assertThat(a.errCh().get(maxIdx)).isCloseTo(1.19f, within(1e-3f));
    }

    @Test
    void 여섯_비트가_모두_켜질_수_있다() {
        int all = Event.ALARM_MSE | Event.ALARM_Z | Event.OVER_MSE
                | Event.OVER_Z | Event.EDGE_UP | Event.EDGE_DOWN;
        Event ev = withFlags(all, 1);

        assertThat(List.of(ev.alarmMse(), ev.alarmZ(), ev.overMse(),
                        ev.overZ(), ev.edgeUp(), ev.edgeDown()))
                .containsOnly(true);
    }
}

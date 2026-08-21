package dev.lsh.downlink.codec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.lsh.downlink.codec.payload.DeviceInfo;
import dev.lsh.downlink.codec.payload.Event;
import dev.lsh.downlink.codec.payload.Payload;
import dev.lsh.downlink.codec.payload.Telemetry;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

/** TYPE 분기와 미정의 TYPE 처리. */
class FrameDispatcherTest {

    FrameDispatcher d;

    @BeforeEach
    void setUp() {
        d = new FrameDispatcher();
    }

    @Test
    void TM은_Telemetry로() {
        Optional<Payload> p = d.dispatch(TestVectors.frameOf(TestVectors.TM_FRAME));

        assertThat(p).containsInstanceOf(Telemetry.class);
        assertThat(p.get().type()).isEqualTo(Telemetry.TYPE);
        assertThat(d.unknownType()).isZero();
    }

    @Test
    void EVT는_Event로() {
        Optional<Payload> p = d.dispatch(TestVectors.frameOf(TestVectors.EVENT_FRAME));

        assertThat(p).containsInstanceOf(Event.class);
        assertThat(p.get().type()).isEqualTo(Event.TYPE);
        assertThat(d.unknownType()).isZero();
    }

    @Test
    void INFO는_DeviceInfo로() {
        byte[] frame = FrameEncoder.encode(DeviceInfo.TYPE, 0, new byte[DeviceInfo.BYTES]);

        Optional<Payload> p = d.dispatch(TestVectors.frameOf(frame));

        assertThat(p).containsInstanceOf(DeviceInfo.class);
        assertThat(p.get().type()).isEqualTo(DeviceInfo.TYPE);
    }

    @Test
    void 미정의_TYPE은_오류없이_계수만_한다() {
        Optional<Payload> p = d.dispatch(TestVectors.frameOf(TestVectors.UNKNOWN_TYPE_FRAME));

        assertThat(p).isEmpty();
        assertThat(d.unknownType()).isEqualTo(1);
    }

    @Test
    void 미정의_TYPE이_예외를_던지지_않는다() {
        assertThatNoException().isThrownBy(
                () -> d.dispatch(TestVectors.frameOf(TestVectors.UNKNOWN_TYPE_FRAME)));
    }

    @Test
    void 예약된_TYPE들도_조용히_넘어간다() {
        // 예약된 종별. 상위 버전 송신기가 보낼 수 있으므로 무해하게 소비해야 한다.
        for (int type : new int[]{0x03, 0x10, 0x11}) {
            byte[] frame = FrameEncoder.encode(type, 0, new byte[4]);
            assertThat(d.dispatch(TestVectors.frameOf(frame)))
                    .as("type=0x%02X", type)
                    .isEmpty();
        }
        assertThat(d.unknownType()).isEqualTo(3);
    }

    @Test
    void 미정의_TYPE_뒤의_정상_프레임도_처리된다() {
        d.dispatch(TestVectors.frameOf(TestVectors.UNKNOWN_TYPE_FRAME));

        Optional<Payload> p = d.dispatch(TestVectors.frameOf(TestVectors.TM_FRAME));

        assertThat(p).containsInstanceOf(Telemetry.class);
        assertThat(d.unknownType()).isEqualTo(1);
    }
}

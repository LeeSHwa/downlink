package dev.lsh.downlink.codec;

import org.junit.jupiter.api.Test;

import static dev.lsh.downlink.codec.FrameEncoder.encode;
import static dev.lsh.downlink.codec.TestVectors.*;
import static org.assertj.core.api.Assertions.assertThat;

public class FrameEncoderTest {

    @Test
    void 텔레메트리_프레임을_그대로_재현한다(){
        byte[] a = encode(1,1, payloadOf(TM_FRAME));
        assertThat(a).isEqualTo(TM_FRAME);
    }

    @Test
    void 이벤트_프레임을_그대로_재현한다(){
        byte[] a = encode(0x02, 2, payloadOf(EVENT_FRAME));
        assertThat(a).isEqualTo(EVENT_FRAME);
    }

    @Test
    void 빈_페이로드도_부호화된다(){
        byte[] a = encode(0x7F,0, payloadOf(UNKNOWN_TYPE_FRAME));
        assertThat(a).isEqualTo(UNKNOWN_TYPE_FRAME);
    }

}

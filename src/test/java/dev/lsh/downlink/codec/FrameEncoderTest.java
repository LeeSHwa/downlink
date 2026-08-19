package dev.lsh.downlink.codec;

import org.junit.jupiter.api.Test;

import static dev.lsh.downlink.codec.FrameEncoder.encode;
import static dev.lsh.downlink.codec.TestVectors.*;
import static org.assertj.core.api.Assertions.assertThat;

public class FrameEncoderTest {

    @Test
    void A2_TM_프레임(){
        byte[] a = encode(1,1, payloadOf(A2_TM));
        assertThat(a).isEqualTo(A2_TM);
    }

    @Test
    void A3_EVT_프레임(){
        byte[] a = encode(0x02, 2, payloadOf(A3_EVT));
        assertThat(a).isEqualTo(A3_EVT);
    }

    @Test
    void A4_UNKNOWN_프레임(){
        byte[] a = encode(0x7F,0, payloadOf(A4_UNKNOWN));
        assertThat(a).isEqualTo(A4_UNKNOWN);
    }

}

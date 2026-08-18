package dev.lsh.downlink.codec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FrameDecoderTest {

    byte[] v;
    FrameDecoder d;

    @BeforeEach
    void setUp() {
        v = HexFormat.ofDelimiter(" ").parseHex(
                "AA 55 01 01 01 00 7E 00 DF 05 00 00 04 32 " +
                        "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
                        "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
                        "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
                        "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
                        "78 8B"
        );
        d = new FrameDecoder();
    }

    @Test
    void transferVector(){
        Frame f = d.decode(v);

        assertThat(f.ver()).isEqualTo(0x01);
        assertThat(f.type()).isEqualTo(0x01);
        assertThat(f.seq()).isEqualTo(1);
        assertThat(f.len()).isEqualTo(126);
        assertThat(f.crc16()).isEqualTo(0x8B78);
    }

    @Test
    void crcValidation(){

        v[20] ^= 0x01;

        assertThatThrownBy(() -> d.decode(v))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CRC");
    }

    @Test
        void 버퍼에_잘_남나(){

        byte[] vv = Arrays.copyOf(v, v.length * 2);
        System.arraycopy(v, 0, vv, v.length, v.length);

        List<Frame> out = d.push(vv, 0, (v.length + 1));

        assertThat(out.size()).isEqualTo(1);

        out = d.push(vv, v.length + 1, v.length - 1);

        assertThat(out.size()).isEqualTo(1);
    }

    @Test
    void 한바이트씩(){
        List<Frame> out;

        for (int i = 0; i < v.length - 1; i++){
            out = d.push(v, i, 1);
            assertThat(out).as("i=%d", i).isEmpty();
        }

        out = d.push(v, v.length - 1, 1);

        assertThat(out.size()).isEqualTo(1);
    }

    @Test
    void 한번에_2프레임(){
        byte[] vv = Arrays.copyOf(v, v.length * 2);
        System.arraycopy(v, 0, vv, v.length, v.length);

        List<Frame> out1 = d.push(vv, 0, vv.length);

        assertThat(out1.size()).isEqualTo(2);

        List<Frame> out2 = d.push(vv, 0, vv.length);

        assertThat(out1).isEqualTo(out2);
    }

}
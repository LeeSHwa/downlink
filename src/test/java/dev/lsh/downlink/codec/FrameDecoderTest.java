package dev.lsh.downlink.codec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HexFormat;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;

class FrameDecoderTest {

    byte[] v;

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
    }

    @Test
    void transferVector(){
        Frame f = new FrameDecoder().decode(v);

        assertThat(f.ver()).isEqualTo(0x01);
        assertThat(f.type()).isEqualTo(0x01);
        assertThat(f.seq()).isEqualTo(1);
        assertThat(f.len()).isEqualTo(126);
        assertThat(f.crc16()).isEqualTo(0x8B78);
    }

    @Test
    void crcValidation(){

        v[20] ^= 0x01;

        assertThatThrownBy(() -> new FrameDecoder().decode(v))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CRC");
    }

}
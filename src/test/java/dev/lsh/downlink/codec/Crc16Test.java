package dev.lsh.downlink.codec;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

class Crc16Test {

    @Test
    void 표준_검사벡터() {
        byte[] v = "123456789".getBytes(StandardCharsets.US_ASCII);
        assertThat(Crc16.ccittFalse(v, 0, v.length)).isEqualTo(0x29B1);
    }

    @Test
    void 빈_입력은_초기값() {
        assertThat(Crc16.ccittFalse(new byte[0], 0, 0)).isEqualTo(0xFFFF);
    }
}
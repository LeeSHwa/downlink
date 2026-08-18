package dev.lsh.downlink.codec;

import java.util.Arrays;
import java.util.HexFormat;

/** DUSI-2509-TFP 0.2판 부록 A 의 규범 시험 벡터. */
final class TestVectors {
    private TestVectors() { }

    private static final HexFormat HEX = HexFormat.ofDelimiter(" ");

    /** A.2 TM 프레임. VER=0x01, TYPE=0x01, SEQ=1, LEN=126, CRC16=0x8B78. 136 옥텟. */
    static final byte[] A2_TM = HEX.parseHex(
            "AA 55 01 01 01 00 7E 00 DF 05 00 00 04 32 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "78 8B");

    /** A.3 EVT 프레임. VER=0x01, TYPE=0x02, SEQ=2, LEN=40, CRC16=0x471E. 50 옥텟. */
    static final byte[] A3_EVT = HEX.parseHex(
            "AA 55 01 02 02 00 28 00 D0 07 00 00 F4 37 A1 3A " +
            "CD CC EC 3F 03 01 00 00 52 49 9D 3A 89 D2 5E 3B " +
            "27 A0 09 3B EC 51 38 3D E0 2D 90 3A FA ED 6B 3A " +
            "1E 47");

    /** A.4 미정의 TYPE 프레임. TYPE=0x7F, LEN=0, CRC16=0x8844. 10 옥텟. */
    static final byte[] A4_UNKNOWN = HEX.parseHex(
            "AA 55 01 7F 00 00 00 00 44 88");

    /** 프레임에서 페이로드 구간만 잘라낸다. 헤더 8 옥텟과 CRC 2 옥텟을 제외한 나머지. */
    static byte[] payloadOf(byte[] frame) {
        return Arrays.copyOfRange(frame, 8, frame.length - 2);
    }

    /** 바이트 배열 여럿을 순서대로 이어붙인다. */
    static byte[] concat(byte[]... parts) {
        int total = 0;
        for (byte[] p : parts) {
            total += p.length;
        }
        byte[] out = new byte[total];
        int pos = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, out, pos, p.length);
            pos += p.length;
        }
        return out;
    }
}

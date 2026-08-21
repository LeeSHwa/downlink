package dev.lsh.downlink.codec;

import java.util.Arrays;
import java.util.HexFormat;

/** 시험 벡터. */
public final class TestVectors {
    private TestVectors() { }

    private static final HexFormat HEX = HexFormat.ofDelimiter(" ");

    /** 텔레메트리 프레임. TYPE=0x01, SEQ=1, LEN=126. 136 옥텟. */
    public static final byte[] TM_FRAME = HEX.parseHex(
            "AA 55 01 01 01 00 7E 00 DF 05 00 00 04 32 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 " +
            "78 8B");

    /** 이벤트 프레임. TYPE=0x02, SEQ=2, LEN=40. 50 옥텟. */
    public static final byte[] EVENT_FRAME = HEX.parseHex(
            "AA 55 01 02 02 00 28 00 D0 07 00 00 F4 37 A1 3A " +
            "CD CC EC 3F 03 01 00 00 52 49 9D 3A 89 D2 5E 3B " +
            "27 A0 09 3B EC 51 38 3D E0 2D 90 3A FA ED 6B 3A " +
            "1E 47");

    /** 이벤트 진행 중인 프레임. eventId=7, 엣지·순간초과 비트가 켜져 있다. 50 옥텟. */
    public static final byte[] EVENT_ACTIVE_FRAME = HEX.parseHex(
            "AA 55 01 02 03 00 28 00 C0 D4 01 00 C2 CD 4F 3E " +
            "00 80 52 43 04 1F 07 00 5F 29 4B 3B C3 64 AA 3B " +
            "E0 2D 90 3B 72 8A 0E 3C EC 51 98 3F 5F 29 CB 3B " +
            "EC F5");

    /** 미정의 TYPE 프레임. TYPE=0x7F, LEN=0. 10 옥텟. */
    public static final byte[] UNKNOWN_TYPE_FRAME = HEX.parseHex(
            "AA 55 01 7F 00 00 00 00 44 88");

    /** 완전한 프레임 바이트를 디코더에 통과시켜 Frame 하나를 얻는다. */
    public static Frame frameOf(byte[] bytes) {
        var out = new FrameDecoder().push(bytes, 0, bytes.length);
        if (out.size() != 1) {
            throw new IllegalStateException("expected 1 frame but got " + out.size());
        }
        return out.get(0);
    }

    /** 프레임에서 페이로드 구간만 잘라낸다. 헤더 8 옥텟과 CRC 2 옥텟을 제외한 나머지. */
    public static byte[] payloadOf(byte[] frame) {
        return Arrays.copyOfRange(frame, 8, frame.length - 2);
    }

    /** 바이트 배열 여럿을 순서대로 이어붙인다. */
    public static byte[] concat(byte[]... parts) {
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

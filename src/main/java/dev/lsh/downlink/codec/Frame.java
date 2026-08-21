package dev.lsh.downlink.codec;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.HexFormat;

/** CRC 검증을 통과한 단일 프레임. */
public record Frame(
        int ver,
        int type,
        int seq,
        byte[] payload,
        int crc16
) {

    public static final int SYNC0 = 0xAA;
    public static final int SYNC1 = 0x55;
    public static final int VER_1 = 0x01;
    public static final int HEADER_LEN = 8;
    public static final int CRC_LEN = 2;
    public static final int MAX_PAYLOAD = 512;

    public Frame {
        if (ver < 0 || ver > 0xFF) {
            throw new IllegalArgumentException("ver out of range: " + ver);
        }
        if (type < 0 || type > 0xFF) {
            throw new IllegalArgumentException("type out of range: " + type);
        }
        if (seq < 0 || seq > 0xFFFF) {
            throw new IllegalArgumentException("seq out of range: " + seq);
        }
        if (crc16 < 0 || crc16 > 0xFFFF) {
            throw new IllegalArgumentException("crc16 out of range: " + crc16);
        }
        if (payload == null) {
            throw new IllegalArgumentException("payload == null");
        }
        if (payload.length > MAX_PAYLOAD) {
            throw new IllegalArgumentException("payload too long: " + payload.length);
        }
        payload = payload.clone();
    }

    public int len() {
        return payload.length;
    }

    public int totalLen() {
        return HEADER_LEN + payload.length + CRC_LEN;
    }

    /** 페이로드 파싱용 리틀 엔디안 뷰. 복사가 없어 payload() 보다 낫다. */
    public ByteBuffer reader() {
        // asReadOnlyBuffer() 가 바이트 순서를 물려받지 않으므로 뷰를 만든 뒤에 order() 를 건다.
        return ByteBuffer.wrap(payload)
                .asReadOnlyBuffer()
                .order(ByteOrder.LITTLE_ENDIAN);
    }

    @Override
    public byte[] payload() {
        return payload.clone();
    }

    // 배열은 equals/hashCode/toString 을 오버라이드하지 않아 주소로 비교된다. 직접 쓴다.

    @Override
    public boolean equals(Object o) {
        return o instanceof Frame f
                && ver == f.ver
                && type == f.type
                && seq == f.seq
                && crc16 == f.crc16
                && Arrays.equals(payload, f.payload);
    }

    @Override
    public int hashCode() {
        int h = Integer.hashCode(ver);
        h = 31 * h + Integer.hashCode(type);
        h = 31 * h + Integer.hashCode(seq);
        h = 31 * h + Integer.hashCode(crc16);
        return 31 * h + Arrays.hashCode(payload);
    }

    @Override
    public String toString() {
        return "Frame[ver=0x%02X, type=0x%02X, seq=%d, len=%d, crc16=0x%04X, payload=%s]"
                .formatted(ver, type, seq, payload.length, crc16,
                        HexFormat.ofDelimiter(" ").withUpperCase().formatHex(payload));
    }
}

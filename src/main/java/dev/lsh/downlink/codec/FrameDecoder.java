package dev.lsh.downlink.codec;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 바이트 스트림에서 프레임을 복원한다. 입력은 프레임 경계와 무관하게 분할될 수 있다. */
public class FrameDecoder {

    private byte[] buf = new byte[2048];
    private int size = 0;

    public List<Frame> push(byte[] data, int off, int len) {
        appendToBuffer(data, off, len);

        List<Frame> out = new ArrayList<>();
        int pos = 0;

        while (true) {
            int remaining = size - pos;

            // LEN 이 오프셋 6 에 있어, 헤더가 다 와야 프레임 길이를 알 수 있다.
            if (remaining < 8) break;

            int flen = u16(buf, pos + 6);
            int total = 8 + flen + 2;
            if (remaining < total) break;

            out.add(decodeAt(buf, pos, flen));
            pos += total;
        }

        compact(pos);
        return out;
    }

    private void appendToBuffer(byte[] data, int off, int len) {
        if (size + len > buf.length) {
            buf = Arrays.copyOf(buf, Math.max(buf.length * 2, size + len));
        }
        System.arraycopy(data, off, buf, size, len);
        size += len;
    }

    private void compact(int consumed) {
        if (consumed == 0) return;
        System.arraycopy(buf, consumed, buf, 0, size - consumed);
        size -= consumed;
    }

    private static Frame decodeAt(byte[] d, int off, int flen) {
        int ver = d[off + 2] & 0xFF;
        int type = d[off + 3] & 0xFF;
        int seq = u16(d, off + 4);
        byte[] payload = Arrays.copyOfRange(d, off + 8, off + 8 + flen);
        int recv = u16(d, off + 8 + flen);

        int calc = Crc16.ccittFalse(d, off, 8 + flen);
        if (calc != recv) {
            throw new IllegalArgumentException(
                    "CRC mismatch: calc=0x%04X recv=0x%04X".formatted(calc, recv));
        }
        return new Frame(ver, type, seq, payload, recv);
    }

    public Frame decode(byte[] d) {
        return decodeAt(d, 0, u16(d, 6));
    }

    private static int u16(byte[] d, int i) {
        return (d[i] & 0xFF) | ((d[i + 1] & 0xFF) << 8);
    }
}

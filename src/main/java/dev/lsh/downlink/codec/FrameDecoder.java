package dev.lsh.downlink.codec;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static dev.lsh.downlink.codec.Frame.*;

/**
 * 바이트 스트림에서 프레임을 복원한다. 입력은 프레임 경계와 무관하게 분할될 수 있다.
 */
public class FrameDecoder {

    private byte[] buf = new byte[2048];
    private int size = 0;

    private long errVersion, errLength, errCrc, lostFrames;
    private int lastSeq = -1;

    public DecoderStats stats(){
        return new DecoderStats(errVersion, errLength, errCrc, lostFrames);
    }

    public List<Frame> push(byte[] data, int off, int len) {
        appendToBuffer(data, off, len);

        List<Frame> out = new ArrayList<>();
        int pos = 0;

        while (true) {
            pos = indexOfSync(pos);
            if (pos < 0) {             // 0A 55를 못찾고 -1을 반환했다면
                pos = (size > 0 && (buf[size - 1] & 0xFF) == SYNC0) ? size - 1 : size;
                break;                 // 대기
            }

            if (size - pos < 8) break; // 헤더 조차도 안채워졌다면 대기

            if ((buf[pos + 2] & 0xFF) != VER_1) {
                pos++;
                errVersion ++;
                continue;
            }

            int payloadLen = u16(buf, pos + 6);
            if (payloadLen > MAX_PAYLOAD) {
                pos++;
                errLength++;
                continue;
            }

            int total = 8 + payloadLen + 2;
            if (size - pos < total) break;

            int recv = u16(buf, pos + 8 + payloadLen);
            int calc = Crc16.ccittFalse(buf, pos, 8 + payloadLen);

            if (calc != recv) {
                pos++;
                errCrc++;
                continue;
            }

            // CRC 통과, 유효한 프레임이 확인됨
            Frame f = decodeAt(buf, pos, payloadLen, recv);

            // 유실된 프레임이 있나 확인하기 위해 갭 계산
            if (lastSeq >= 0) {
                lostFrames += Math.floorMod(f.seq() - lastSeq - 1, 65536);
            }
            lastSeq = f.seq();

            out.add(f);

            pos += total;
        }

        compact(pos);
        return out;
    }

    private int indexOfSync(int pos) {
        for (int i = pos; i < size - 1; i++) {
            if ((buf[i] & 0xFF) == SYNC0 && (buf[i + 1] & 0xFF) == SYNC1) {
                return i;
            }
        }
        return -1;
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

    private static Frame decodeAt(byte[] d, int off, int flen, int recv) {
        int ver = d[off + 2] & 0xFF;
        int type = d[off + 3] & 0xFF;
        int seq = u16(d, off + 4);
        byte[] payload = Arrays.copyOfRange(d, off + 8, off + 8 + flen);

        return new Frame(ver, type, seq, payload, recv);
    }

    private static int u16(byte[] d, int i) {
        /*
        d[i]   = 0x78        d[i+1] = 0x8B

        ① d[i] & 0xFF           →  0x0078
        ② d[i+1] & 0xFF         →  0x008B
        ③ ② << 8                →  0x8B00      ← 상위 자리로 올림
        ④ ① | ③                →  0x8B78  ✓
         */
        return (d[i] & 0xFF) | ((d[i + 1] & 0xFF) << 8);
    }


}

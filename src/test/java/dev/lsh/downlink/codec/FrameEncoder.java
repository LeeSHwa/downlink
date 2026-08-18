package dev.lsh.downlink.codec;

import java.nio.ByteBuffer;

class FrameEncoder {

    static byte[] encode(int type, int seq, byte[] payload) {
        int len = payload.length;
        byte[] out = new byte[8 + len + 2];

        out[0] = (byte) Frame.SYNC0;
        out[1] = (byte) Frame.SYNC1;
        out[2] = (byte) Frame.VER_1;
        out[3] = (byte) type;
        // Little Endian
        out[4] = (byte) (seq & 0xFF);         // 하위 비트만 살리기
        out[5] = (byte) ((seq >>> 8) * 0xFF); // 오른쪽으로 밀고 하위비트만 살리기

        out[6] = (byte) (len & 0xFF);
        out[7] = (byte) ((len >>> 8) * 0xFF);

        for (int idx = 8; idx < 8 + len; idx ++){
            out[idx] = (byte) payload[idx - 8];
        }
        // out[8] 부터 payload 복사 (System.arraycopy)
        // crc = Crc16.ccittFalse(out, 0, 8 + len)
        // out[8+len], out[8+len+1] ← crc 를 리틀엔디안으로

        return out;
    }
}

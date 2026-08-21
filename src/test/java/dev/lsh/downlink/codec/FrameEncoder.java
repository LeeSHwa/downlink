package dev.lsh.downlink.codec;

public class FrameEncoder {

    public static byte[] encode(int type, int seq, byte[] payload) {
        int len = payload.length;
        byte[] out = new byte[8 + len + 2];

        out[0] = (byte) Frame.SYNC0;
        out[1] = (byte) Frame.SYNC1;
        out[2] = (byte) Frame.VER_1;
        out[3] = (byte) type;
        // Little Endian
        out[4] = (byte) (seq & 0xFF);         // 하위 비트만 살리기
        out[5] = (byte) ((seq >>> 8) & 0xFF); // 오른쪽으로 밀고 하위비트만 살리기

        out[6] = (byte) (len & 0xFF);
        out[7] = (byte) ((len >>> 8) & 0xFF);

        System.arraycopy(payload,0, out, 8, len);

        int crc = Crc16.ccittFalse(out, 0, 8 + len);
        out[8 + len]     = (byte) (crc & 0xFF);
        out[8 + len + 1] = (byte) ((crc >>> 8) & 0xFF);

        return out;
    }


}

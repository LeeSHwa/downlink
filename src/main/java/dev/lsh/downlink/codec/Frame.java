package dev.lsh.downlink.codec;

public class Frame {

    public int   SYNC0;
    public int   SYNC1;
    public int   VER;
    public int   TYPE;
    public int   SEQ;
    public int   LEN;
    public int[] PAYLOAD;
    public int   CRC16;

    public Frame(int SYNC0, int SYNC1, int VER, int TYPE, int SEQ, int LEN, int[] PAYLOAD, int CRC16) {
        this.SYNC0 = SYNC0;
        this.SYNC1 = SYNC1;
        this.VER = VER;
        this.TYPE = TYPE;
        this.SEQ = SEQ;
        this.LEN = LEN;
        this.PAYLOAD = PAYLOAD;
        this.CRC16 = CRC16;
    }
}

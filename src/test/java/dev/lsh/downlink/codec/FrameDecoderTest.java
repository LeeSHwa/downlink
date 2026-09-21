package dev.lsh.downlink.codec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

import static dev.lsh.downlink.codec.TestVectors.concat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FrameDecoderTest {

    byte[] v;
    FrameDecoder d;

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
        d = new FrameDecoder();
    }

    @Test
    void transferVector(){
        Frame f = d.push(v, 0, v.length).get(0);

        assertThat(f.ver()).isEqualTo(0x01);
        assertThat(f.type()).isEqualTo(0x01);
        assertThat(f.seq()).isEqualTo(1);
        assertThat(f.len()).isEqualTo(126);
        assertThat(f.crc16()).isEqualTo(0x8B78);
    }

    @Test
    void Crc가_틀리면_프레임을_버림(){

        v[20] ^= 0x01;

        List<Frame> out = d.push(v, 0, v.length);

        assertThat(out.size()).isEqualTo(0);
    }

    @Test
        void 버퍼에_잘_남나(){

        byte[] vv = Arrays.copyOf(v, v.length * 2);
        System.arraycopy(v, 0, vv, v.length, v.length);

        List<Frame> out = d.push(vv, 0, (v.length + 1));

        assertThat(out.size()).isEqualTo(1);

        out = d.push(vv, v.length + 1, v.length - 1);

        assertThat(out.size()).isEqualTo(1);
    }

    @Test
    void 한바이트씩(){
        List<Frame> out;

        for (int i = 0; i < v.length - 1; i++){
            out = d.push(v, i, 1);
            assertThat(out).as("i=%d", i).isEmpty();
        }

        out = d.push(v, v.length - 1, 1);

        assertThat(out.size()).isEqualTo(1);
    }

    @Test
    void 한번에_2프레임(){
        byte[] vv = Arrays.copyOf(v, v.length * 2);
        System.arraycopy(v, 0, vv, v.length, v.length);

        List<Frame> out1 = d.push(vv, 0, vv.length);

        assertThat(out1.size()).isEqualTo(2);

        List<Frame> out2 = d.push(vv, 0, vv.length);

        assertThat(out1).isEqualTo(out2);
    }

    @Test
    void 쓰레기_프레임(){
        byte[] junk = HexFormat.ofDelimiter(" ").parseHex("FF FF AA");
        List<Frame> out = d.push(concat(junk,v), 0, v.length + 3);

        assertThat(out.size()).isEqualTo(1);
    }

    @Test
    void 길이초과(){
        byte[] f = FrameEncoder.encode(0x01, 1, new byte[126]);
        f[6] = 0x01;
        f[7] = 0x02; // LEN = 0x0201 = 513

        List<Frame> out = d.push(f, 0, f.length);
        assertThat(out.size()).isEqualTo(0); // 대기중..

        out = d.push(v, 0, v.length);            // ?
        assertThat(out.size()).isEqualTo(1);
    }

    @Test
    void 손상프레임_뒤_정상(){
        byte[] broken = FrameEncoder.encode(0x01, 1, new byte[126]);
        broken[20] ^= 0x01; // crc가 잡아내게 됨
        List<Frame> out = d.push(concat(broken, v), 0, broken.length + v.length);

        assertThat(out.size()).isEqualTo(1);
    }

    @Test
    void 건너뛴_SEQ는_유실로_센다(){
        pushSeq(10);
        pushSeq(13);

        assertThat(d.stats().lostFrames()).isEqualTo(2);
    }

    @Test
    void SEQ_순환은_유실이_아니다(){
        pushSeq(65534);
        pushSeq(65535);
        pushSeq(0);
        pushSeq(1);

        assertThat(d.stats().lostFrames()).isZero();
    }

    @Test
    void 재부팅으로_SEQ가_0이면_유실이_아니다(){
        pushSeq(482);
        pushSeq(0);
        pushSeq(1);

        assertThat(d.stats().lostFrames()).isZero();
    }

    @Test
    void SEQ_0을_놓친_재부팅도_유실이_아니다(){
        pushSeq(482);
        pushSeq(1);

        assertThat(d.stats().lostFrames()).isZero();
    }

    private void pushSeq(int seq) {
        byte[] f = FrameEncoder.encode(0x7F, seq, new byte[0]);
        d.push(f, 0, f.length);
    }
}
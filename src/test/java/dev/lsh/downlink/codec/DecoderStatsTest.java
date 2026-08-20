package dev.lsh.downlink.codec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DecoderStatsTest {

    private static final int TM = 0x01;

    FrameDecoder d;

    @BeforeEach
    void setUp() {
        d = new FrameDecoder();
    }

    private static byte[] frame(int seq) {
        return FrameEncoder.encode(TM, seq, new byte[126]);
    }

    private void push(byte[] bytes) {
        d.push(bytes, 0, bytes.length);
    }

    @Test
    void 정상프레임만_넣으면_계수기가_전부_0() {
        push(frame(1));

        assertThat(d.stats()).isEqualTo(new DecoderStats(0, 0, 0, 0));
    }

    @Test
    void CRC_손상이면_errCrc가_1() {
        byte[] f = frame(1);
        f[20] ^= 0x01;

        push(f);

        assertThat(d.stats()).isEqualTo(new DecoderStats(0, 0, 1, 0));
        assertThat(d.stats().resync()).isEqualTo(1);
        // frame(1) 을 만들고 아무 바이트나 1비트 뒤집기 (예: f[20] ^= 0x01)
        // push 후
        //   errCrc() == 1
        //   resync() == 1
        //   나머지 계수기는 0
    }

    @Test
    void LEN_초과면_errLength가_1() {
        byte[] f = frame(1);
        f[6] = 0x01;
        f[7] = 0x02;
        // frame(1) 의 [6], [7] 을 01 02 로 덮어써서 LEN = 0x0201 = 513
        // push 후 errLength() == 1
        push(f);
        assertThat(d.stats()).isEqualTo(new DecoderStats(0, 1, 0, 0));

    }

    @Test
    void VER_이_틀리면_errVersion이_1() {
        byte[] f = frame(1);
        f[2] = 0x02;
        // frame(1) 의 [2] 를 0x02 로 덮어쓰기
        // push 후 errVersion() == 1
        push(f);
        assertThat(d.stats()).isEqualTo(new DecoderStats(1, 0, 0, 0));
    }

    @Test
    void SEQ가_1에서_5로_뛰면_lostFrames가_3() {

        // frame(1) push, frame(5) push
        // gap = 5 - 1 - 1 = 3
        // 유실은 오류가 아니므로 resync() 는 여전히 0 이어야 한다
        push(frame(1));
        push(frame(5));
        assertThat(d.stats()).isEqualTo(new DecoderStats(0, 0, 0, 3));
        assertThat(d.stats().resync()).isEqualTo(0);
    }

    @Test
    void 첫_프레임에서는_결손이_없다() {
        // frame(5) 하나만 push
        // lastSeq = -1 가드가 없으면 4 가 잡힌다
        push(frame(5));
        assertThat(d.stats()).isEqualTo(new DecoderStats(0, 0, 0, 0));
        assertThat(d.stats().resync()).isEqualTo(0);
    }

    @Test
    void SEQ_경계처리_확인() {
        // frame(65535) push, frame(1) push
        // floorMod(1 - 65535 - 1, 65536) = 1
        // 자바 % 를 쓰면 -65535 가 나온다
        push(frame(0xFFFF));
        push(frame(0x0000));  // lostFrames -> 0

        assertThat(d.stats()).isEqualTo(new DecoderStats(0, 0, 0, 0));

        push(frame(0x0003));  // lostFrames -> 2

        assertThat(d.stats()).isEqualTo(new DecoderStats(0, 0, 0, 2));
        assertThat(d.stats().resync()).isEqualTo(0);

    }
}

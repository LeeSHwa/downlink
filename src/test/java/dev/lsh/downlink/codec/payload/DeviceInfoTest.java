package dev.lsh.downlink.codec.payload;

import dev.lsh.downlink.codec.FrameEncoder;
import dev.lsh.downlink.codec.TestVectors;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 장비 정보 복호화.
 *
 * <p>시험 벡터가 없어 부호화 → 복호화 왕복으로 검증한다.
 */
class DeviceInfoTest {

    /** 16옥텟 페이로드를 만든다. */
    private static byte[] payload(int fwVer, long modelParams, double cksum,
                                  int nChannels, int windowLen) {
        ByteBuffer b = ByteBuffer.allocate(DeviceInfo.BYTES).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort((short) fwVer);
        b.putInt((int) modelParams);
        b.putDouble(cksum);
        b.put((byte) nChannels);
        b.put((byte) windowLen);
        return b.array();
    }

    private static DeviceInfo roundTrip(int fwVer, long modelParams, double cksum,
                                        int nChannels, int windowLen) {
        byte[] frame = FrameEncoder.encode(DeviceInfo.TYPE, 0,
                payload(fwVer, modelParams, cksum, nChannels, windowLen));
        return DeviceInfo.parse(TestVectors.frameOf(frame));
    }

    @Test
    void 왕복하면_같은_값() {
        DeviceInfo d = roundTrip(0x0102, 123456, 3.14159265358979, 6, 64);

        assertThat(d.fwVer()).isEqualTo(0x0102);
        assertThat(d.modelParams()).isEqualTo(123456);
        assertThat(d.modelCksum()).isEqualTo(3.14159265358979);
        assertThat(d.nChannels()).isEqualTo(6);
        assertThat(d.windowLen()).isEqualTo(64);
    }

    @Test
    void u16과_u32의_상한도_견딘다() {
        // 부호 없는 최대값. 마스크를 빠뜨리면 음수로 뒤집힌다.
        DeviceInfo d = roundTrip(0xFFFF, 0xFFFFFFFFL, -1.5, 255, 255);

        assertThat(d.fwVer()).isEqualTo(0xFFFF);
        assertThat(d.modelParams()).isEqualTo(0xFFFFFFFFL);
        assertThat(d.modelCksum()).isEqualTo(-1.5);
        assertThat(d.nChannels()).isEqualTo(255);
        assertThat(d.windowLen()).isEqualTo(255);
    }

    @Test
    void LEN이_16이_아니면_거부() {
        byte[] frame = FrameEncoder.encode(DeviceInfo.TYPE, 0, new byte[15]);

        assertThatThrownBy(() -> DeviceInfo.parse(TestVectors.frameOf(frame)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("LEN");
    }

    @Test
    void TYPE이_다르면_거부() {
        assertThatThrownBy(() -> DeviceInfo.parse(TestVectors.frameOf(TestVectors.TM_FRAME)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("device info");
    }
}

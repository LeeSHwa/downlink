package dev.lsh.downlink.codec.payload;

import dev.lsh.downlink.codec.Frame;

import java.nio.ByteBuffer;

/**
 * 장비 정보. 기동 시 1회 송출된다.
 *
 * <p>수신 측은 이 프레임을 기동 세션의 시작 신호로도 쓴다. 다만 송출이 권고 사항이므로
 * 이 프레임 없이 시작하는 경우도 처리할 수 있어야 한다.
 */
public record DeviceInfo(
        int fwVer,           // u16  펌웨어 버전
        long modelParams,    // u32  모델 파라미터 개수
        double modelCksum,   // f64  가중치 체크섬
        int nChannels,       // u8   모델 입력 채널 수
        int windowLen        // u8   모델 입력 창 길이
) implements Payload {

    public static final int TYPE = 0x04;
    public static final int BYTES = 16;

    public DeviceInfo {
        if (fwVer < 0 || fwVer > 0xFFFF) {
            throw new IllegalArgumentException("fwVer out of range: " + fwVer);
        }
        if (modelParams < 0 || modelParams > 0xFFFFFFFFL) {
            throw new IllegalArgumentException("modelParams out of range: " + modelParams);
        }
        if (nChannels < 0 || nChannels > 0xFF) {
            throw new IllegalArgumentException("nChannels out of range: " + nChannels);
        }
        if (windowLen < 0 || windowLen > 0xFF) {
            throw new IllegalArgumentException("windowLen out of range: " + windowLen);
        }
    }

    @Override
    public int type() {
        return TYPE;
    }

    public static DeviceInfo parse(Frame f) {
        if (f.type() != TYPE) {
            throw new IllegalArgumentException(
                    "not a device info frame: type=0x%02X".formatted(f.type()));
        }
        if (f.len() != BYTES) {
            throw new IllegalArgumentException(
                    "device info LEN must be %d but was %d".formatted(BYTES, f.len()));
        }

        ByteBuffer b = f.reader();
        return new DeviceInfo(
                b.getShort() & 0xFFFF,
                b.getInt() & 0xFFFFFFFFL,
                b.getDouble(),
                b.get() & 0xFF,
                b.get() & 0xFF);
    }
}

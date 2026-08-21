package dev.lsh.downlink.codec;

import dev.lsh.downlink.codec.payload.DeviceInfo;
import dev.lsh.downlink.codec.payload.Event;
import dev.lsh.downlink.codec.payload.Payload;
import dev.lsh.downlink.codec.payload.Telemetry;

import java.util.Optional;

/**
 * CRC 검증을 통과한 프레임을 TYPE 에 따라 페이로드로 해석한다.
 *
 * <p>디코더가 TYPE 을 모르는 것과 짝을 이룬다. 미정의 TYPE 은 오류가 아니며 계수만 하고
 * 버린다. 상위 버전 송신기와의 전방 호환을 위한 것이다.
 */
public class FrameDispatcher {

    private long unknownType;

    /**
     * @return 알려진 TYPE 이면 해석된 페이로드, 미정의 TYPE 이면 빈 값
     */
    public Optional<Payload> dispatch(Frame f) {
        return switch (f.type()) {
            case Telemetry.TYPE -> Optional.of(Telemetry.parse(f));
            case Event.TYPE -> Optional.of(Event.parse(f));
            case DeviceInfo.TYPE -> Optional.of(DeviceInfo.parse(f));
            default -> {
                unknownType++;
                yield Optional.empty();
            }
        };
    }

    /** 미정의 TYPE 프레임 수. */
    public long unknownType() {
        return unknownType;
    }
}

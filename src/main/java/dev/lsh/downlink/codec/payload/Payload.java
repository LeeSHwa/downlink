package dev.lsh.downlink.codec.payload;

/**
 * 해석된 페이로드.
 *
 * <p>sealed 이므로 switch 에서 모든 갈래를 다뤘는지 컴파일러가 검사한다.
 * 종별이 추가되면 처리를 빠뜨린 switch 가 컴파일 에러로 드러난다.
 */
public sealed interface Payload permits Telemetry, Event, DeviceInfo {

    /** 이 페이로드를 실어온 프레임의 TYPE. */
    int type();
}

package dev.lsh.downlink.codec.payload;

import dev.lsh.downlink.codec.Frame;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * 이상 판정 결과. 주기 송신된다.
 *
 * <p>엣지만 보내면 단방향 링크에서 프레임 하나만 유실돼도 수신 측 이벤트 상태가
 * 영구히 어긋난다. 매 프레임이 현재 상태의 전체 스냅샷이라 유실이 있어도 다음
 * 프레임에서 자가치유된다.
 */
public record Event(
        long tsMs,           // u32  판정 시각
        float mse,           // f32  재구성 오차
        float zMax,          // f32  채널별 z 점수 최대값
        int worstCh,         // u8   최대 오차 채널 색인
        int alarmFlags,      // u8
        int eventId,         // u16  0 = 정상 구간, n = 기동 후 n번째 이벤트
        List<Float> errCh    // f32[6] 채널별 재구성 오차
) implements Payload {

    public static final int TYPE = 0x02;
    public static final int BYTES = 40;
    public static final int CHANNELS = 6;

    /** 정상 구간을 뜻하는 eventId 예약값. */
    public static final int NO_EVENT = 0;

    public static final int ALARM_MSE = 1 << 0;   // 지속 경보
    public static final int ALARM_Z = 1 << 1;     // 지속 경보
    public static final int OVER_MSE = 1 << 2;    // 순간 임계 초과
    public static final int OVER_Z = 1 << 3;      // 순간 임계 초과
    public static final int EDGE_UP = 1 << 4;     // 이 프레임에서 이벤트 시작
    public static final int EDGE_DOWN = 1 << 5;   // 이 프레임에서 이벤트 종료

    public Event {
        if (errCh == null || errCh.size() != CHANNELS) {
            throw new IllegalArgumentException(
                    "errCh size must be %d but was %s"
                            .formatted(CHANNELS, errCh == null ? "null" : errCh.size()));
        }
        if (worstCh < 0 || worstCh >= CHANNELS) {
            throw new IllegalArgumentException("worstCh out of range: " + worstCh);
        }
        if (alarmFlags < 0 || alarmFlags > 0xFF) {
            throw new IllegalArgumentException("alarmFlags out of range: " + alarmFlags);
        }
        if (eventId < 0 || eventId > 0xFFFF) {
            throw new IllegalArgumentException("eventId out of range: " + eventId);
        }
        if (tsMs < 0 || tsMs > 0xFFFFFFFFL) {
            throw new IllegalArgumentException("tsMs out of range: " + tsMs);
        }
        errCh = List.copyOf(errCh);
    }

    @Override
    public int type() {
        return TYPE;
    }

    public boolean alarmMse() {
        return (alarmFlags & ALARM_MSE) != 0;
    }

    public boolean alarmZ() {
        return (alarmFlags & ALARM_Z) != 0;
    }

    public boolean hasAlarm() {
        return alarmMse() || alarmZ();
    }

    public boolean overMse() {
        return (alarmFlags & OVER_MSE) != 0;
    }

    public boolean overZ() {
        return (alarmFlags & OVER_Z) != 0;
    }

    /** 알람 발송은 레벨이 아니라 이쪽으로 건다. 레벨로 걸면 지속되는 내내 발송된다. */
    public boolean edgeUp() {
        return (alarmFlags & EDGE_UP) != 0;
    }

    public boolean edgeDown() {
        return (alarmFlags & EDGE_DOWN) != 0;
    }

    /** 종료 프레임도 eventId 를 유지하므로 참이다. */
    public boolean inEvent() {
        return eventId != NO_EVENT;
    }

    public static Event parse(Frame f) {
        if (f.type() != TYPE) {
            throw new IllegalArgumentException(
                    "not an event frame: type=0x%02X".formatted(f.type()));
        }
        if (f.len() != BYTES) {
            throw new IllegalArgumentException(
                    "event LEN must be %d but was %d".formatted(BYTES, f.len()));
        }

        ByteBuffer b = f.reader();
        long tsMs = b.getInt() & 0xFFFFFFFFL;
        float mse = b.getFloat();
        float zMax = b.getFloat();
        int worstCh = b.get() & 0xFF;
        int alarmFlags = b.get() & 0xFF;
        int eventId = b.getShort() & 0xFFFF;

        List<Float> errCh = new ArrayList<>(CHANNELS);
        for (int i = 0; i < CHANNELS; i++) {
            errCh.add(b.getFloat());
        }
        return new Event(tsMs, mse, zMax, worstCh, alarmFlags, eventId, errCh);
    }
}

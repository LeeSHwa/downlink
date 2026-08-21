package dev.lsh.downlink.store;

import java.time.Instant;

/**
 * 기동 세션 한 건.
 *
 * <p>보드에 비휘발성 저장장치가 없어 재부팅하면 경과시각도 이벤트 번호도 0 으로 돌아간다.
 * 세션이 그 값들의 해석 범위를 한정한다.
 *
 * @param firstSeenAt 이 세션의 첫 프레임을 받은 시각. 관측된 사실.
 * @param t0          보드가 기동한 것으로 추정되는 시각. 확정 전에는 null.
 */
public record BootSession(
        long id,
        Instant firstSeenAt,
        Instant t0,
        Integer fwVer,
        Long modelParams,
        Double modelCksum,
        Integer nChannels,
        Integer windowLen,
        Instant closedAt
) {

    public boolean hasT0() {
        return t0 != null;
    }

    /** 기동 후 경과 밀리초를 절대시각으로 옮긴다. */
    public Instant toInstant(long tsMs) {
        if (t0 == null) {
            throw new IllegalStateException("t0 not resolved for session " + id);
        }
        return t0.plusMillis(tsMs);
    }
}

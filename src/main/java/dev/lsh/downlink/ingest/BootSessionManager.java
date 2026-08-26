package dev.lsh.downlink.ingest;

import dev.lsh.downlink.codec.Frame;
import dev.lsh.downlink.codec.payload.DeviceInfo;
import dev.lsh.downlink.codec.payload.Event;
import dev.lsh.downlink.codec.payload.Payload;
import dev.lsh.downlink.codec.payload.Telemetry;
import dev.lsh.downlink.store.BootSession;
import dev.lsh.downlink.store.BootSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;

/**
 * 기동 세션의 경계를 판정하고 기준 시각을 확정한다.
 *
 * <p>보드가 주는 시각은 기동 후 경과 밀리초라 절대시각이 아니고, 재부팅하면 0 으로
 * 돌아간다. 세션마다 {@code t0} 를 하나 잡아두면 그 세션의 모든 시각을 옮길 수 있다.
 */
@Service
public class BootSessionManager {

    private static final Logger log = LoggerFactory.getLogger(BootSessionManager.class);

    /**
     * 보드가 기동 직후 내보내는 고정 시험 프레임의 개수.
     *
     * <p>이 프레임들은 값이 고정이라 실린 시각이 실제 가동시간이 아니다. 기준으로 삼으면
     * 세션 전체가 어긋나므로 {@code t0} 확정에서 제외한다.
     */
    private static final int BOOT_TEST_FRAMES = 4;

    private final BootSessionRepository repo;

    private Long currentId;
    private Instant t0;
    private boolean deviceInfoSeen;

    /** 직전 TM 의 base_ts_ms. EVT 는 판정 시점을, TM 은 구간의 시작을 실어서 기준이 다르다. */
    private long lastTsMs = -1;

    public BootSessionManager(BootSessionRepository repo) {
        this.repo = repo;
    }

    /**
     * 프레임 하나를 세션 관점에서 처리하고 적재에 쓸 세션을 돌려준다.
     *
     * @return 기준 시각이 아직 확정되지 않았으면 빈 값. 이때 표본은 적재하지 않는다.
     */
    public Optional<BootSession> accept(Frame frame, Payload payload, Instant receivedAt) {
        if (payload instanceof DeviceInfo info) {
            onDeviceInfo(info, receivedAt);
            return Optional.empty();
        }

        long tsMs = tsMsOf(payload);
        boolean isTelemetry = payload instanceof Telemetry;

        if (currentId == null) {
            openSession(receivedAt, "첫 프레임");
        } else if (t0 != null && isTelemetry && tsMs < lastTsMs) {
            // 시각이 뒤로 갔다. 장비 정보 프레임을 놓친 재부팅이다.
            openSession(receivedAt, "경과시각 역행 %d → %d".formatted(lastTsMs, tsMs));
        }

        if (t0 == null && canResolveT0(frame)) {
            t0 = receivedAt.minusMillis(tsMs);
            repo.resolveT0(currentId, t0);
            log.info("세션 {} 기준 시각 확정: {}", currentId, t0);
        }

        if (t0 == null) {
            return Optional.empty();
        }

        if (isTelemetry) {
            lastTsMs = tsMs;
        }
        return repo.find(currentId);
    }

    private void onDeviceInfo(DeviceInfo info, Instant receivedAt) {
        // 기준 시각이 이미 확정된 세션에서 장비 정보가 오면 재부팅이다.
        // 확정 전이라면 지금 세션의 장비 정보이므로 세션을 새로 열지 않는다.
        if (currentId == null || t0 != null) {
            openSession(receivedAt, "장비 정보 수신");
        }
        deviceInfoSeen = true;
        repo.applyDeviceInfo(currentId, info);
    }

    private void openSession(Instant at, String reason) {
        if (currentId != null) {
            repo.close(currentId, at);
        }
        currentId = repo.open(at);
        t0 = null;
        deviceInfoSeen = false;
        lastTsMs = -1;
        log.info("기동 세션 {} 시작 ({})", currentId, reason);
    }

    /**
     * 부팅 시험 프레임을 기준으로 삼지 않기 위한 조건.
     * 장비 정보를 이미 봤거나, 시험 프레임 구간을 지난 일련번호여야 한다.
     */
    private boolean canResolveT0(Frame frame) {
        return deviceInfoSeen || frame.seq() >= BOOT_TEST_FRAMES;
    }

    private static long tsMsOf(Payload p) {
        return switch (p) {
            case Telemetry t -> t.baseTsMs();
            case Event e -> e.tsMs();
            case DeviceInfo ignored -> throw new IllegalStateException("장비 정보에는 시각이 없다");
        };
    }
}

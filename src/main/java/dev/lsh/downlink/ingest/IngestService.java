package dev.lsh.downlink.ingest;

import dev.lsh.downlink.codec.Frame;
import dev.lsh.downlink.codec.FrameDispatcher;
import dev.lsh.downlink.codec.payload.DeviceInfo;
import dev.lsh.downlink.codec.payload.Event;
import dev.lsh.downlink.codec.payload.Payload;
import dev.lsh.downlink.codec.payload.Telemetry;
import dev.lsh.downlink.store.BootSession;
import dev.lsh.downlink.store.EventRepository;
import dev.lsh.downlink.store.TmSampleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 복원된 프레임을 해석해 적재한다.
 *
 * <p>판단은 전부 아래 계층이 한다. 이 클래스는 순서만 정한다.
 *
 * <p>트랜잭션으로 묶지 않는다. 세션 매니저가 메모리에 상태를 들고 있어서, 롤백되면
 * DB 는 되돌아가지만 매니저는 그대로라 둘이 어긋난다. 표본 삽입이 중복에 안전하므로
 * 각 연산이 독립적으로 커밋되는 편이 낫다.
 */
@Service
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);

    private final FrameDispatcher dispatcher;
    private final BootSessionManager sessions;
    private final TmSampleRepository tmRepo;
    private final EventRepository evtRepo;

    public IngestService(FrameDispatcher dispatcher,
                         BootSessionManager sessions,
                         TmSampleRepository tmRepo,
                         EventRepository evtRepo) {
        this.dispatcher = dispatcher;
        this.sessions = sessions;
        this.tmRepo = tmRepo;
        this.evtRepo = evtRepo;
    }

    public void accept(List<Frame> frames, Instant receivedAt) {
        for (Frame f : frames) {
            accept(f, receivedAt);
        }
    }

    public void accept(Frame frame, Instant receivedAt) {
        Optional<Payload> payload = dispatcher.dispatch(frame);
        if (payload.isEmpty()) {
            return;                       // 미정의 TYPE. 디스패처가 계수했다
        }

        Optional<BootSession> session = sessions.accept(frame, payload.get(), receivedAt);
        if (session.isEmpty()) {
            return;                       // 기준 시각 미확정. 부팅 시험 프레임 구간이다
        }

        store(session.get(), payload.get(), frame.seq(), receivedAt);
    }

    private void store(BootSession session, Payload payload, int seq, Instant receivedAt) {
        switch (payload) {
            case Telemetry t -> {
                int n = tmRepo.insertAll(session, t, seq, receivedAt);
                if (n != t.nSamples()) {
                    log.warn("표본 {}건 중 {}건만 적재됨 (중복). seq={}", t.nSamples(), n, seq);
                }
            }
            case Event e -> {
                evtRepo.insert(session, e, seq, receivedAt);
                if (e.edgeUp()) {
                    log.warn("이상 감지 개시. event={} worstCh={} zMax={}",
                            e.eventId(), e.worstCh(), e.zMax());
                } else if (e.edgeDown()) {
                    log.info("이상 종료. event={}", e.eventId());
                }
            }
            // 장비 정보는 세션 매니저가 이미 세션 행에 반영했다.
            case DeviceInfo ignored -> { }
        }
    }
}

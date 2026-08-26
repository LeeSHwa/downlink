package dev.lsh.downlink.ingest;

import dev.lsh.downlink.codec.FrameDecoder;
import dev.lsh.downlink.codec.FrameDispatcher;
import dev.lsh.downlink.store.BootSession;
import dev.lsh.downlink.store.BootSessionRepository;
import dev.lsh.downlink.store.DecoderStatRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;

/** 디코더 계수기를 주기적으로 표에 남긴다. 수신 흐름에는 끼어들지 않는다. */
@Service
@ConditionalOnProperty(name = "downlink.stats.enabled", havingValue = "true")
public class DecoderStatService {

    private final FrameDecoder decoder;
    private final FrameDispatcher dispatcher;
    private final BootSessionRepository sessions;
    private final DecoderStatRepository stats;

    /** 계수기는 이 프로세스와 함께 0 에서 시작한다. 차분의 경계를 알리는 값이다. */
    private final Instant readerStartedAt = Instant.now();

    public DecoderStatService(FrameDecoder decoder,
                              FrameDispatcher dispatcher,
                              BootSessionRepository sessions,
                              DecoderStatRepository stats) {
        this.decoder = decoder;
        this.dispatcher = dispatcher;
        this.sessions = sessions;
        this.stats = stats;
    }

    @Scheduled(fixedDelayString = "${downlink.stats.interval-ms:10000}")
    void capture() {
        // 세션 id 를 매니저가 아니라 DB 에서 가져온다. 이 메서드는 스케줄러 스레드에서
        // 도는데, 매니저의 필드를 읽으면 수신 스레드와 상태를 공유하게 된다.
        Long sessionId = sessions.findOpen().map(BootSession::id).orElse(null);

        stats.insert(sessionId,
                readerStartedAt,
                Instant.now(),
                decoder.stats(),
                dispatcher.unknownType());
    }
}

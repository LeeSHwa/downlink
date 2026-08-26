package dev.lsh.downlink.link;

import dev.lsh.downlink.codec.DecoderStats;
import dev.lsh.downlink.codec.Frame;
import dev.lsh.downlink.codec.FrameDecoder;
import dev.lsh.downlink.ingest.IngestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

/** 옥텟을 프레임으로 복원해 적재로 넘긴다. 시리얼을 모르므로 배열로 시험할 수 있다. */
@Component
public class FrameReceiver {

    private static final Logger log = LoggerFactory.getLogger(FrameReceiver.class);
    private static final HexFormat HEX = HexFormat.ofDelimiter(" ").withUpperCase();

    private final FrameDecoder decoder;
    private final IngestService ingest;

    public FrameReceiver(FrameDecoder decoder, IngestService ingest) {
        this.decoder = decoder;
        this.ingest = ingest;
    }

    /** @param len 읽은 옥텟 수. 버퍼 길이를 넘기면 직전 읽기의 잔여가 섞인다. */
    public void onBytes(byte[] buf, int len) {
        if (len <= 0) {
            return;                          // 읽기 시간초과. 오류가 아니다
        }

        Instant receivedAt = Instant.now();  // 뭉치 단위로 한 번만 찍는다
        List<Frame> frames = decoder.push(buf, 0, len);

        // 옥텟은 오는데 프레임이 0 이면 프레이밍이 어긋난 것이다. TRACE 로 원문을 본다.
        log.debug("수신 {} 옥텟 → 프레임 {}", len, frames.size());
        if (log.isTraceEnabled()) {
            log.trace("  {}", HEX.formatHex(buf, 0, Math.min(len, 32)));
        }

        for (Frame f : frames) {
            try {
                ingest.accept(f, receivedAt);
            } catch (RuntimeException e) {
                // 안 막으면 이상 프레임 하나가 수신 스레드를 끝낸다
                log.warn("프레임 처리 실패. 건너뛴다. seq={} type=0x{}",
                        f.seq(), Integer.toHexString(f.type()), e);
            }
        }
    }

    public DecoderStats stats() {
        return decoder.stats();
    }
}

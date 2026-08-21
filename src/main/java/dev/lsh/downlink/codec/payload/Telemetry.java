package dev.lsh.downlink.codec.payload;

import dev.lsh.downlink.codec.Frame;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

public record Telemetry(
        long baseTsMs,        // u32  첫 표본의 시각. 기동 후 경과 밀리초
        int intervalCs,       // u8   표본 간격. 10ms 단위
        List<Sample> samples
) implements Payload {

    public static final int TYPE = 0x01;

    /** 표본 배열 앞에 붙는 고정 부분. base_ts_ms(4) + n_samples(1) + interval_cs(1) */
    public static final int PREFIX_BYTES = 6;

    public static final int MIN_SAMPLES = 1;
    public static final int MAX_SAMPLES = 16;

    public Telemetry {
        if (samples == null) {
            throw new IllegalArgumentException("samples == null");
        }
        if (samples.size() < MIN_SAMPLES || samples.size() > MAX_SAMPLES) {
            throw new IllegalArgumentException(
                    "n_samples must be %d-%d but was %d"
                            .formatted(MIN_SAMPLES, MAX_SAMPLES, samples.size()));
        }
        if (baseTsMs < 0 || baseTsMs > 0xFFFFFFFFL) {
            throw new IllegalArgumentException("baseTsMs out of range: " + baseTsMs);
        }
        if (intervalCs < 0 || intervalCs > 0xFF) {
            throw new IllegalArgumentException("intervalCs out of range: " + intervalCs);
        }
        samples = List.copyOf(samples);
    }

    public int nSamples() {
        return samples.size();
    }

    @Override
    public int type() {
        return TYPE;
    }

    public long tsMs(int i) {
        return baseTsMs + (long) i * intervalCs * 10;
    }

    public int payloadLen() {
        return PREFIX_BYTES + Sample.BYTES * samples.size();
    }

    public static Telemetry parse(Frame f) {
        if (f.type() != TYPE) {
            throw new IllegalArgumentException(
                    "not a TM frame: type=0x%02X".formatted(f.type()));
        }

        ByteBuffer b = f.reader();          // 리틀엔디안, 위치 0
        long baseTsMs = b.getInt() & 0xFFFFFFFFL;
        int nSamples = b.get() & 0xFF;
        int intervalCs = b.get() & 0xFF;

        int expected = PREFIX_BYTES + Sample.BYTES * nSamples;
        if (f.len() != expected) {
            throw new IllegalArgumentException(
                    "LEN mismatch: n_samples=%d expects %d but LEN=%d"
                            .formatted(nSamples, expected, f.len()));
        }

        List<Sample> samples = new ArrayList<>(nSamples);
        for (int i = 0; i < nSamples; i++) {
            samples.add(Sample.parse(b));
        }
        return new Telemetry(baseTsMs, intervalCs, samples);
    }
}

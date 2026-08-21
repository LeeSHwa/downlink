package dev.lsh.downlink.codec.payload;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/** 텔레메트리 표본 하나. 30옥텟, 패딩 없음. 값은 부호화 상태 그대로 담고 물리량은 접근자가 계산한다. */
public record Sample(
        List<Integer> vDmV,   // u16[4] 전압, 0.1 mV
        List<Integer> iDmA,   // u16[4] 전류, 0.1 mA
        int tempQ16,          // i16    온도, 1/16 °C — 부호 있음
        int accN,             // u16    누적 표본 수
        long p1AccQ4,         // u32    전력 누적 평균, 1/4 단위
        List<Integer> hart    // u16[3] 코어별 작업 카운터 증분
) {

    public static final int BYTES = 30;
    public static final int CHANNELS = 4;
    public static final int HARTS = 3;

    // 채널 색인은 전원 레일에 고정 대응한다.
    public static final int VDDREG = 0;
    public static final int VDDA25 = 1;
    public static final int VDD25 = 2;
    public static final int VDDA_REG = 3;

    public Sample {
        vDmV = requireSize(vDmV, CHANNELS, "vDmV");
        iDmA = requireSize(iDmA, CHANNELS, "iDmA");
        hart = requireSize(hart, HARTS, "hart");

        if (accN < 0 || accN > 0xFFFF) {
            throw new IllegalArgumentException("accN out of range: " + accN);
        }
        if (p1AccQ4 < 0 || p1AccQ4 > 0xFFFFFFFFL) {
            throw new IllegalArgumentException("p1AccQ4 out of range: " + p1AccQ4);
        }
        if (tempQ16 < Short.MIN_VALUE || tempQ16 > Short.MAX_VALUE) {
            throw new IllegalArgumentException("tempQ16 out of range: " + tempQ16);
        }
    }

    /** 길이 검증 겸 불변 사본. */
    private static List<Integer> requireSize(List<Integer> v, int n, String name) {
        if (v == null) {
            throw new IllegalArgumentException(name + " == null");
        }
        if (v.size() != n) {
            throw new IllegalArgumentException(
                    "%s size must be %d but was %d".formatted(name, n, v.size()));
        }
        return List.copyOf(v);
    }

    static Sample parse(ByteBuffer b) {
        List<Integer> v = new ArrayList<>(CHANNELS);
        for (int i = 0; i < CHANNELS; i++) {
            v.add(b.getShort() & 0xFFFF);
        }

        List<Integer> a = new ArrayList<>(CHANNELS);
        for (int i = 0; i < CHANNELS; i++) {
            a.add(b.getShort() & 0xFFFF);
        }

        int tempQ16 = b.getShort();              // 부호 있는 값이라 마스크하지 않는다
        int accN = b.getShort() & 0xFFFF;
        long p1AccQ4 = b.getInt() & 0xFFFFFFFFL;

        List<Integer> h = new ArrayList<>(HARTS);
        for (int i = 0; i < HARTS; i++) {
            h.add(b.getShort() & 0xFFFF);
        }

        return new Sample(v, a, tempQ16, accN, p1AccQ4, h);
    }

    public double voltMv(int ch) {
        return vDmV.get(ch) / 10.0;
    }

    public double currMa(int ch) {
        return iDmA.get(ch) / 10.0;
    }

    public double tempC() {
        return tempQ16 / 16.0;
    }

    public double p1AccMean() {
        return p1AccQ4 / 4.0;
    }
}

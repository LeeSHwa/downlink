package dev.lsh.downlink.codec;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

public record Sample(
        List<Integer> vDmV,   // u16[4] PAC1934 VBUS 1–4,   0.1 mV
        List<Integer> iDmA,   // u16[4] PAC1934 VSENSE 1–4, 0.1 mA
        int tempQ16,          // i16    TMP100 12bit,       1/16 °C  ← 부호 있음
        int accN,             // u16    PAC1934 ACC_COUNT
        long p1AccQ4,         // u32    VPOWER1_ACC / ACC_COUNT, 1/4 원시 단위
        List<Integer> hart    // u16[3] 하트 2–4 작업 카운터
) {

    /** 표본 하나의 옥텟 수. 8 + 8 + 2 + 2 + 4 + 6 = 30 */
    public static final int BYTES = 30;

    public static final int CHANNELS = 4;
    public static final int HARTS = 3;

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
        // tempQ16 은 i16 이라 음수가 정상이다. 범위만 확인한다.
        if (tempQ16 < Short.MIN_VALUE || tempQ16 > Short.MAX_VALUE) {
            throw new IllegalArgumentException("tempQ16 out of range: " + tempQ16);
        }
    }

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

        int tempQ16 = b.getShort();              // i16 — 마스크 금지
        int accN = b.getShort() & 0xFFFF;
        long p1AccQ4 = b.getInt() & 0xFFFFFFFFL; // u32 는 int 에 안 들어간다

        List<Integer> h = new ArrayList<>(HARTS);
        for (int i = 0; i < HARTS; i++) {
            h.add(b.getShort() & 0xFFFF);
        }

        return new Sample(v, a, tempQ16, accN, p1AccQ4, h);
    }

    // ── §6.2 복호화 ──

    /** 채널 전압 (mV). ch 는 VDDREG · VDDA25 · VDD25 · VDDA_REG. */
    public double voltMv(int ch) {
        return vDmV.get(ch) / 10.0;
    }

    /** 채널 전류 (mA). */
    public double currMa(int ch) {
        return iDmA.get(ch) / 10.0;
    }

    /** 온도 (°C). */
    public double tempC() {
        return tempQ16 / 16.0;
    }

    /** VPOWER1 누적 평균 (원시 단위). */
    public double p1AccMean() {
        return p1AccQ4 / 4.0;
    }
}

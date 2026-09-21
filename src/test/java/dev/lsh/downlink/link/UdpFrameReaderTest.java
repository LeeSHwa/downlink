package dev.lsh.downlink.link;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static dev.lsh.downlink.codec.TestVectors.*;
import static org.assertj.core.api.Assertions.assertThat;

/** 실제 루프백 소켓으로 보내고, 수신기에 넘어온 옥텟을 그대로 비교한다. */
class UdpFrameReaderTest {

    BlockingQueue<byte[]> received = new LinkedBlockingQueue<>();
    UdpFrameReader reader;
    int port;

    @BeforeEach
    void setUp() throws Exception {
        try (DatagramSocket probe = new DatagramSocket(0, InetAddress.getLoopbackAddress())) {
            port = probe.getLocalPort();
        }

        FrameReceiver recorder = new FrameReceiver(null, null) {
            @Override
            public void onBytes(byte[] buf, int len) {
                received.add(Arrays.copyOf(buf, len));
            }
        };

        reader = new UdpFrameReader(recorder, "127.0.0.1", port);
        reader.start();
    }

    @AfterEach
    void tearDown() {
        reader.stop();
    }

    @Test
    void 데이터그램_하나가_그대로_넘어간다() throws Exception {
        send(TM_FRAME);

        assertThat(next()).isEqualTo(TM_FRAME);
    }

    @Test
    void 짧은_데이터그램_뒤의_긴_데이터그램이_잘리지_않는다() throws Exception {
        send(UNKNOWN_TYPE_FRAME);
        send(TM_FRAME);

        assertThat(next()).isEqualTo(UNKNOWN_TYPE_FRAME);
        assertThat(next()).isEqualTo(TM_FRAME);
    }

    private void send(byte[] data) throws Exception {
        try (DatagramSocket s = new DatagramSocket()) {
            s.send(new DatagramPacket(data, data.length, InetAddress.getLoopbackAddress(), port));
        }
    }

    private byte[] next() throws InterruptedException {
        byte[] b = received.poll(2, TimeUnit.SECONDS);
        assertThat(b).as("2초 안에 수신").isNotNull();
        return b;
    }
}

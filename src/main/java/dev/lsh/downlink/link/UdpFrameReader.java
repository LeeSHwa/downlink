package dev.lsh.downlink.link;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;

/** 루프백 UDP 로 옥텟을 받아 수신기에 넘긴다. 보드 대신 생성기가 송신할 때 쓴다. */
@Component
@ConditionalOnProperty(name = "downlink.link.source", havingValue = "udp")
public class UdpFrameReader implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(UdpFrameReader.class);

    // 최대 프레임(8 + 512 + 2)보다 커야 한다. 작으면 넘친 부분이 조용히 잘린다
    private static final int READ_BUFFER = 2048;

    private final FrameReceiver receiver;
    private final String bind;
    private final int port;

    private DatagramSocket socket;
    private Thread thread;
    private volatile boolean running;

    public UdpFrameReader(FrameReceiver receiver,
                          @Value("${downlink.udp.bind}") String bind,
                          @Value("${downlink.udp.port}") int port) {
        this.receiver = receiver;
        this.bind = bind;
        this.port = port;
    }

    @PostConstruct
    void start() {
        try {
            socket = new DatagramSocket(new InetSocketAddress(bind, port));
        } catch (SocketException e) {
            throw new IllegalStateException("UDP 포트를 열 수 없다: %s:%d".formatted(bind, port), e);
        }

        log.info("UDP 수신 시작. {}", socket.getLocalSocketAddress());

        running = true;
        thread = new Thread(this, "udp-rx");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    public void run() {
        byte[] buf = new byte[READ_BUFFER];
        DatagramPacket packet = new DatagramPacket(buf, buf.length);

        try {
            while (running) {
                packet.setLength(buf.length);   // receive 가 직전 수신 길이로 줄여 놓는다
                socket.receive(packet);
                receiver.onBytes(buf, packet.getLength());
            }
        } catch (IOException e) {
            if (running) {                      // 종료 중이면 close 가 깨운 것이다
                log.error("UDP 읽기 실패. 수신을 중단한다. port={}", port, e);
            }
        } catch (RuntimeException e) {
            log.error("수신 루프가 예외로 종료됐다. port={}", port, e);
        } finally {
            running = false;
            log.info("UDP 수신 종료. 최종 계수기: {}", receiver.stats());
        }
    }

    @PreDestroy
    void stop() {
        running = false;

        if (socket != null) {
            socket.close();     // 블로킹 중인 receive 를 풀려면 먼저 닫아야 한다
        }
        if (thread != null) {
            thread.interrupt();
        }
    }
}

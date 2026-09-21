package dev.lsh.downlink.link;

import com.fazecast.jSerialComm.SerialPort;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.stream.Collectors;

/** 시리얼 포트에서 옥텟을 읽어 수신기에 넘긴다. jSerialComm 을 아는 유일한 곳. */
@Component
@ConditionalOnProperty(name = "downlink.link.source", havingValue = "serial", matchIfMissing = true)
public class SerialPortReader implements Runnable {

    private static final Logger log = LoggerFactory.getLogger(SerialPortReader.class);

    // 규격이 고정한 값이라 설정으로 빼지 않는다
    private static final int BAUD_RATE = 115_200;
    private static final int DATA_BITS = 8;

    private static final int READ_BUFFER = 4096;

    private final FrameReceiver receiver;
    private final String portName;
    private final int readTimeoutMs;

    private SerialPort port;
    private Thread thread;
    private volatile boolean running;

    public SerialPortReader(FrameReceiver receiver,
                            @Value("${downlink.serial.port}") String portName,
                            @Value("${downlink.serial.read-timeout-ms:200}") int readTimeoutMs) {
        this.receiver = receiver;
        this.portName = portName;
        this.readTimeoutMs = readTimeoutMs;
    }

    @PostConstruct
    void start() {
        log.info("사용 가능한 시리얼 포트: {}", listPorts());

        port = SerialPort.getCommPort(portName);
        port.setComPortParameters(BAUD_RATE, DATA_BITS, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY);
        port.setFlowControl(SerialPort.FLOW_CONTROL_DISABLED);

        // 기본값인 논블로킹으로 두면 readBytes 가 즉시 0 을 반환해 빈 루프가 CPU 를 태운다
        port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING, readTimeoutMs, 0);

        if (!port.openPort()) {
            throw new IllegalStateException(
                    "시리얼 포트를 열 수 없다: %s. 사용 가능한 포트: %s"
                            .formatted(portName, listPorts()));
        }

        log.info("시리얼 수신 시작. port={} ({} bps 8N1)", portName, BAUD_RATE);

        running = true;
        thread = new Thread(this, "serial-rx");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    public void run() {
        byte[] buf = new byte[READ_BUFFER];

        try {
            while (running) {
                int n = port.readBytes(buf, buf.length);
                if (n < 0) {
                    log.error("시리얼 읽기 실패. 수신을 중단한다. port={}", portName);
                    break;
                }
                receiver.onBytes(buf, n);   // n == 0 은 시간초과다
            }
        } catch (RuntimeException e) {
            log.error("수신 루프가 예외로 종료됐다. port={}", portName, e);
        } finally {
            running = false;
            log.info("시리얼 수신 종료. 최종 계수기: {}", receiver.stats());
        }
    }

    @PreDestroy
    void stop() {
        running = false;

        if (port != null && port.isOpen()) {
            port.closePort();   // 블로킹 중인 readBytes 를 풀려면 먼저 닫아야 한다
        }
        if (thread != null) {
            thread.interrupt();
        }
    }

    /** 인식된 포트 목록. 어느 COM 번호가 붙었는지 확인용. */
    public static String listPorts() {
        return Arrays.stream(SerialPort.getCommPorts())
                .map(p -> "%s (%s)".formatted(p.getSystemPortName(), p.getDescriptivePortName()))
                .collect(Collectors.joining(", "));
    }
}

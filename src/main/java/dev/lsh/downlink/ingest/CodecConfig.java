package dev.lsh.downlink.ingest;

import dev.lsh.downlink.codec.FrameDispatcher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 코덱 객체를 빈으로 올린다.
 *
 * <p>codec 패키지는 스프링을 모른다. 프레임워크 없이 단위 테스트할 수 있고 다른 곳에
 * 그대로 옮길 수 있게 하려는 것이므로, 배선은 쓰는 쪽인 여기서 한다.
 */
@Configuration
public class CodecConfig {

    @Bean
    public FrameDispatcher frameDispatcher() {
        return new FrameDispatcher();
    }
}

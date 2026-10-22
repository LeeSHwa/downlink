package dev.lsh.downlink;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 테스트용 Postgres 를 컨테이너로 띄운다. 로컬 docker compose DB 에 기대지 않으므로
 * CI 에서도 같은 테스트가 돈다. 접속 정보는 @ServiceConnection 이 datasource 에 꽂는다.
 * 컨텍스트 캐시가 같으면 컨테이너도 한 벌만 뜨고, 컨텍스트가 닫힐 때 같이 지워진다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        // docker-compose.yml 과 같은 태그를 쓴다. 운영 DB 와 버전이 갈리면 테스트가 의미 없다.
        return new PostgreSQLContainer("postgres:17.11-alpine");
    }
}

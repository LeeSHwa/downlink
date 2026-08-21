# downlink

임베디드 보드가 UART로 내려보내는 **이진 텔레메트리를 수신·해석·저장**하는 서비스.

`Java 21` · `Spring Boot 4` · `PostgreSQL 17` · `Gradle` · `Docker Compose`

---

## 무엇을 하나

보드는 2초마다 센서 표본 4개와 이상 판정 결과를 이진 프레임으로 내려보낸다. 이 서비스는 경계 없는 옥텟 스트림에서 프레임을 복원하고, CRC로 검증하고, 종별에 따라 해석해 PostgreSQL에 적재한다.

기존 펌웨어는 같은 값을 CSV 텍스트로 보냈다. 이진 전환으로 얻은 것:

| | 표본당 | 일간 | 무결성 검사 |
|---|---|---|---|
| CSV 텍스트 | 86 옥텟 | 15.0 MB | 없음 |
| 이진 프레임 | 34 옥텟 | 5.9 MB | CRC-16 |

용량은 60% 줄었고, 손상 검출과 복구가 생겼다.

---

## 특징

- **재동기화** — 손상 구간에서 1옥텟씩 전진하며 복구한다. 버퍼를 통째로 버리지 않는다
- **전방 호환** — 디코더는 TYPE을 모른다. 모르는 종별이 와도 소비하고 넘어간다
- **기동 세션** — 보드가 주는 시각은 기동 후 경과 밀리초다. 세션마다 기준 시각을 잡아 절대시각으로 옮긴다
- **무손실 적재** — 고정소수점 정수에서 `BigDecimal`을 직접 만들어 부동소수점 근사를 피한다
- **프레임워크 독립** — `codec` 패키지는 스프링을 모른다. 단위 테스트에 컨테이너가 필요 없다

---

## 구조

```mermaid
flowchart LR
    UART["UART"] --> DEC["FrameDecoder<br/>경계 · CRC"]
    DEC --> DISP["FrameDispatcher<br/>TYPE 분기"]
    DISP --> PARSE["페이로드 파서"]
    PARSE --> ING["IngestService<br/>세션 · 적재"]
    ING --> DB[("PostgreSQL")]
```

자세한 계층 구조와 데이터 모델은 [`docs/architecture.md`](docs/architecture.md).

---

## 실행

```bash
docker compose up -d
```

```bash
./gradlew bootRun
```

스키마는 기동 시 `schema.sql`로 적용된다.

---

## 테스트

```bash
./gradlew test
```

60개. 프레임 복원·재동기화·페이로드 해석은 컨테이너 없이 돌고, 영속화 테스트는 PostgreSQL을 요구한다.

---

## 문서

| | |
|---|---|
| [아키텍처](docs/architecture.md) | 계층 구조, 데이터 모델, 수신 흐름, 상태기계 |
| [설계 노트](docs/design-notes.md) | 주요 결정과 근거 |

---

## 진행 상황

| | |
|---|---|
| 프레임 복원 · 재동기화 · 통계 | ✅ |
| 페이로드 파서 · TYPE 디스패치 | ✅ |
| 기동 세션 · 영속화 | ✅ |
| 조회 API | 예정 |
| 시리얼 입력 | 예정 |
| 운영 (헬스체크 · 통합시험) | 예정 |

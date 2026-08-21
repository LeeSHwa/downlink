# downlink

임베디드 보드가 UART로 내려보내는 이진 텔레메트리를 수신·해석·저장하는 Spring Boot 서비스.

---

## 왜 이진 프로토콜인가

기존 펌웨어는 센서값을 `printf("%.4f,...")` 로 포맷한 **CSV 텍스트**를 UART로 흘려보냈다. 실제 수집 로그를 재보면 표본 하나가 **86 옥텟**이다.

```
1207.003,1074.7,2399.9,2398.5,1043.5,1182.3,36.9,17.9,93.8,32.1875,4,1109741.50,8,9,8
```

같은 값을 고정소수점 정수로 부호화하면 **표본당 30 옥텟**이고, 4개를 한 프레임으로 묶으면 헤더와 CRC를 상각해 **34 옥텟**이 된다.

| | 표본당 | 일간 (0.5초 주기) |
|---|---|---|
| CSV 텍스트 | 86 옥텟 | **15.0 MB** |
| 이진 프레임 | 34 옥텟 | **5.9 MB** |
| | | **60% 절감** |

다만 용량이 전부는 아니고, 오히려 나머지가 더 크다.

**무결성.** CSV에는 검사 수단이 없다. 한 옥텟이 뒤집히면 값이 조용히 틀리거나 줄이 통째로 버려지는데, 어느 쪽인지 수신 측이 알 방법이 없다. 이진 프레임은 CRC로 검출하고 재동기화로 복구한다.

**송신 비용.** 베어메탈에서 부동소수점 `printf` 는 비싸다. 정수를 옥텟으로 쓰는 것과 비교가 안 된다. 표본을 묶어 보내면 CRC 계산과 UART 인터럽트도 1/4로 줄어든다.

**정밀도.** `%.4f` 는 반올림이다. 고정소수점 정수는 원본 그대로이고 역변환도 정확하다.

---

## 그래서 어려운 점

이진 스트림을 받는 쪽에는 텍스트에 없던 문제가 생긴다.

**메시지 경계가 없다.** 개행문자가 사라졌다. 한 번 읽어온 덩어리 안에 프레임이 몇 개인지, 어디서 시작하는지, 앞뒤가 잘렸는지 수신기가 직접 찾아야 한다.

**재전송이 없다.** 단방향 링크라 놓친 것은 영영 못 받는다. 손상 구간에서 스스로 복구해야 하고, 상태를 프레임 하나에 의존하면 그 프레임의 유실이 영구적인 오류가 된다.

**시각이 벽시계가 아니다.** 보드가 주는 건 기동 후 경과 밀리초라 재부팅하면 0으로 돌아간다.

---

## 아키텍처

```mermaid
flowchart TB
    subgraph L1["물리 · 전송"]
        UART["UART 115200 8N1<br/>단방향"]
        SR["SerialReader<br/>(예정)"]
    end

    subgraph L2["codec — TYPE 을 모른다"]
        FD["FrameDecoder<br/>동기 탐색 · CRC · 재동기화"]
        ST["DecoderStats<br/>오류 계수기"]
    end

    subgraph L3["codec.payload — TYPE 별 해석"]
        DISP{"FrameDispatcher"}
        TM["Telemetry"]
        SM["Sample"]
        EV["Event"]
        DI["DeviceInfo"]
        UNK["미정의 TYPE<br/>계수 후 폐기"]
    end

    subgraph L4["ingest · store"]
        BSM["BootSessionManager<br/>세션 경계 · 기준 시각"]
        IS["IngestService"]
        REPO["Repository<br/>배치 삽입"]
        DB[("PostgreSQL")]
    end

    UART -->|"바이트 청크"| SR
    SR -->|"push"| FD
    FD -.-> ST
    FD -->|"Frame"| DISP
    DISP -->|"0x01"| TM
    DISP -->|"0x02"| EV
    DISP -->|"0x04"| DI
    DISP -->|"그 외"| UNK
    TM --> SM
    TM --> IS
    EV --> IS
    DI --> BSM
    IS --> BSM
    IS --> REPO
    REPO --> DB

    classDef done fill:#1f6f43,stroke:#3ddc84,color:#fff
    classDef todo fill:#3a3a3a,stroke:#888,color:#ccc
    class FD,ST,DISP,TM,SM,EV,DI,UNK,BSM,IS,REPO,DB done
    class UART,SR todo
```

계층마다 아는 범위가 다르고, **아래층은 위층을 모른다.**

| 계층 | 아는 것 | 모르는 것 |
|---|---|---|
| `codec` | 프레임 경계, CRC | TYPE 이 무엇인지 · 스프링 · DB |
| `codec.payload` | 페이로드의 의미 | DB · HTTP |
| `ingest` · `store` | 적재와 배선 | 바이트 |

패키지 분리로 의존 방향을 강제한다. `codec` 에는 스프링 애너테이션이 하나도 없어서 프레임워크 없이 단위 테스트가 돌고, 그대로 떼어낼 수 있다.

---

## 데이터 모델

```mermaid
erDiagram
    boot_session ||--o{ tm_sample : "표본"
    boot_session ||--o{ evt_event : "판정"
    boot_session ||--o{ decoder_stat : "계수기"

    boot_session {
        bigint id PK
        timestamptz first_seen_at "관측 — 첫 프레임 수신"
        timestamptz t0 "추론 — 기동 추정 시각 (nullable)"
        int fw_ver "장비 정보 (nullable)"
        bigint model_params
        double model_cksum
        timestamptz closed_at
    }

    tm_sample {
        bigint id PK
        bigint boot_session_id FK
        timestamptz ts "t0 + ts_ms"
        bigint ts_ms "원본 경과시각"
        timestamptz received_at "관측 — 수신 시각"
        numeric v_vddreg "전압 4채널 (mV)"
        numeric i_vddreg "전류 4채널 (mA)"
        numeric temp_c
        numeric p1_acc_mean
        int hart2 "코어별 작업 증분"
    }

    evt_event {
        bigint id PK
        bigint boot_session_id FK
        timestamptz ts
        real mse
        real z_max
        smallint worst_ch
        smallint alarm_flags "경보 · 순간초과 · 엣지"
        int event_id "0 = 정상 구간"
        real err_ch_0 "채널별 오차 6개"
    }

    decoder_stat {
        bigint id PK
        bigint boot_session_id FK
        timestamptz captured_at
        bigint err_crc "단조 증가"
        bigint lost_frames
        bigint unknown_type
    }
```

**시각 컬럼이 셋인 이유**가 있다. `ts_ms` 는 송신기가 준 원본, `received_at` 은 관측된 사실, `ts` 는 `t0` 에서 파생된 계산값이다. `t0` 추정이 틀렸을 때 `received_at` 이 있어야 `ts` 를 재계산할 수 있다.

`(boot_session_id, ts_ms)` 에 유니크 제약을 두고 삽입은 `ON CONFLICT DO NOTHING` 으로 흘린다. 재전송이 없는 링크에서 중복은 적재 버그를 뜻하므로, 배치 전체를 터뜨리지 않으면서 막는다.

---

## 수신 흐름

기동 직후가 가장 까다롭다. 보드는 값이 고정된 시험 프레임부터 내보내는데, 거기 실린 시각은 실제 가동시간이 아니라 기준으로 삼으면 세션 전체가 어긋난다.

```mermaid
sequenceDiagram
    autonumber
    participant B as 보드
    participant D as FrameDecoder
    participant P as FrameDispatcher
    participant S as BootSessionManager
    participant R as Repository
    participant DB as PostgreSQL

    Note over B,DB: 기동 직후 — 고정 시험 프레임

    B->>D: seq 0 · 미정의 TYPE
    D->>P: Frame
    P-->>P: unknown_type++ 후 폐기

    B->>D: seq 1 · 텔레메트리 (시각 1503 — 가짜)
    D->>P: Frame
    P->>S: Telemetry
    S->>DB: 세션 생성 (t0 = NULL)
    S-->>P: 빈 값 — seq 4 미만이라 기준 삼지 않음
    Note right of S: 적재하지 않는다

    B->>D: seq 4 · 장비 정보
    D->>P: Frame
    P->>S: DeviceInfo
    S->>DB: 세션에 모델 정보 반영

    Note over B,DB: 실데이터 시작

    B->>D: seq 5 · 텔레메트리 (시각 10000 — 실제)
    D->>P: Frame
    P->>S: Telemetry
    S->>S: t0 = 수신시각 − 10000ms
    S->>DB: t0 확정
    S-->>R: BootSession
    R->>DB: 표본 4행 배치 삽입

    B->>D: seq 6 · 판정 결과 (event_id=7, EDGE_UP)
    D->>P: Frame
    P->>S: Event
    S-->>R: BootSession
    R->>DB: 이벤트 1행
    Note right of R: 엣지에서만 알람 발송
```

손상 프레임이 섞이면 `FrameDecoder` 안에서 처리된다. 위로 올라오지 않고 계수기만 오른다.

```mermaid
stateDiagram-v2
    [*] --> HUNT
    HUNT --> HUNT : 동기 패턴 불일치 · 1옥텟 전진
    HUNT --> HEADER : AA 55 발견
    HEADER --> HEADER : 8옥텟 미만 · 대기
    HEADER --> RESYNC : VER 불일치 · LEN 초과
    HEADER --> PAYLOAD : 헤더 유효
    PAYLOAD --> PAYLOAD : 프레임 미완 · 대기
    PAYLOAD --> VERIFY : 전체 수신
    VERIFY --> RESYNC : CRC 불일치
    VERIFY --> HUNT : 프레임 인도
    RESYNC --> HUNT : 1옥텟 전진 · 계수기 증가
```

**대기와 오류를 구분하는 것**이 핵심이다. 옥텟이 아직 안 온 것은 오류가 아니므로 상태를 보존하고 다음 입력에서 재개한다.

---

## 프레임 형식

```
 0      1      2      3      4    5      6    7     8 ...        8+LEN
+------+------+------+------+-----------+-----------+-----+-----+------+
| 0xAA | 0x55 | VER  | TYPE |    SEQ    |    LEN    |  PAYLOAD  | CRC16|
+------+------+------+------+-----------+-----------+-----+-----+------+
                              u16 LE      u16 LE      LEN 옥텟   u16 LE
```

전부 리틀 엔디안. CRC-16/CCITT-FALSE 를 오프셋 0부터 `8+LEN-1` 까지 적용한다 — 동기 패턴을 포함하고 CRC 필드만 제외한다.

| TYPE | 내용 | 주기 | LEN |
|---|---|---|---|
| `0x01` | 센서 표본 묶음 | 2초 | 126 |
| `0x02` | 이상 판정 결과 | 2초 | 40 |
| `0x04` | 장비·모델 정보 | 기동 시 1회 | 16 |

---

## 설계 결정

### 재동기화는 1옥텟만 전진한다

손상을 만났을 때 버퍼를 통째로 비우면 안 된다. 폐기하려는 구간 안에 다음 유효 프레임이 들어 있을 수 있기 때문이다.

`push()` 는 어떤 경우에도 예외를 던지지 않는다. VER 불일치·LEN 초과·CRC 불일치가 모두 "한 칸 밀고 재시도"로 수렴하고, 오류는 계수기로만 드러난다.

### 디코더는 TYPE 을 모른다

모르는 TYPE 은 오류가 아니다. `LEN` 만큼 소비하고 넘어간다. 상위 버전 송신기가 새 종별을 보내도 수신기가 깨지지 않는다.

TYPE 판단은 `FrameDispatcher` 한 곳에만 있고, 페이로드 세 종별은 `sealed interface` 로 한정된다. 종별이 추가되면 처리를 빠뜨린 `switch` 가 **컴파일 에러**로 드러난다.

### 기동 세션이 시각의 해석 범위를 한정한다

보드에 비휘발성 저장장치가 없어 재부팅하면 경과시각도 이벤트 번호도 0으로 돌아간다. 세션마다 기준 시각 `t0` 를 잡으면 그 세션의 모든 값을 절대시각으로 옮길 수 있다.

```
t0 = 첫 실데이터 수신시각 − 그 프레임의 경과시각
```

기준이 확정되기 전에 도착한 프레임은 절대시각을 계산할 수 없으므로 적재하지 않는다. 해당하는 것은 값이 고정된 시험 프레임뿐이다.

### 판정 결과는 정상일 때도 저장한다

이상이 있을 때만 보내면 그 프레임 하나의 유실이 상태를 영구히 어긋나게 한다. 매 프레임이 현재 상태의 전체 스냅샷이라 유실이 2초 구멍 하나로 끝난다.

정상 구간을 남겨야 얻는 것도 있다 — 임계값 조정에 필요한 기준선, 경보가 확정되기 직전 구간의 거동, 설정을 바꿨을 때의 소급 검증.

### JPA 대신 JDBC

적재가 거의 전부 단순 INSERT 이고 조회는 시간 범위 집계다. 객체 그래프도 지연 로딩도 변경 감지도 쓰지 않는다. 반면 `@GeneratedValue(IDENTITY)` 가 배치 삽입을 무력화하는 등 마찰은 그대로 받는다.

### 손실 없는 고정소수점 저장

```java
BigDecimal.valueOf(10689, 1)   // 1068.9   정확
(double) 10689 / 10.0          // 1068.9000000000000909...
```

부호화 정수에서 배율만 지정해 `BigDecimal` 을 만든다. 나눗셈에는 `RoundingMode.UNNECESSARY` 를 걸어 반올림이 필요해지면 예외가 나게 했다 — 스케일 계산이 틀렸다는 신호다.

---

## 실행

```bash
docker compose up -d
```

```bash
./gradlew bootRun
```

PostgreSQL 컨테이너가 먼저 떠 있어야 한다. 스키마는 기동 시 `schema.sql` 로 적용된다.

---

## 테스트

```bash
./gradlew test
```

| 대상 | 검증 |
|---|---|
| CRC | 표준 검사 벡터 |
| 프레임 복원 | 1옥텟씩 분할 투입, 잔여 바이트 이어받기, 한 번에 여러 프레임 |
| 재동기화 | 쓰레기 전치, CRC 손상, LEN 초과, 손상 뒤의 정상 프레임 |
| 계수기 | 오류 분류, 일련번호 결손, 65535 경계 |
| 페이로드 | 시험 벡터 복호화, 스케일링, 필드 정렬 교차검증 |
| 전방 호환 | 미정의 TYPE 무해 처리 |
| 영속화 | 무손실 저장, 중복 방지, 시각 전개 |
| 전 구간 | 바이트 스트림 → DB 행 |

코덱 계층은 스프링과 DB 없이 돌고, 나머지는 PostgreSQL 컨테이너를 요구한다.

---

## 진행 상황

| | |
|---|---|
| 프레임 복원 · 재동기화 · 통계 | 완료 |
| 페이로드 파서 · TYPE 디스패치 | 완료 |
| 기동 세션 · 영속화 | 완료 |
| 조회 API | 예정 |
| 시리얼 입력 | 예정 |
| 운영 (헬스체크 · 통합시험) | 예정 |

---

## 기술 스택

Java 21 · Spring Boot 4 · PostgreSQL 17 · Gradle · Docker Compose

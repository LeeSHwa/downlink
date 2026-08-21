# 아키텍처

## 계층

```mermaid
flowchart TB
    subgraph L1["물리 · 전송"]
        UART["UART 115200 8N1<br/>단방향"]
        SR["SerialReader<br/>(예정)"]
    end

    subgraph L2["codec"]
        FD["FrameDecoder<br/>동기 탐색 · CRC · 재동기화"]
        ST["DecoderStats<br/>오류 계수기"]
    end

    subgraph L3["codec.payload"]
        DISP{"FrameDispatcher"}
        TM["Telemetry"]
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

    UART --> SR --> FD
    FD -.-> ST
    FD --> DISP
    DISP -->|"0x01"| TM
    DISP -->|"0x02"| EV
    DISP -->|"0x04"| DI
    DISP -->|"그 외"| UNK
    TM --> IS
    EV --> IS
    DI --> BSM
    IS --> BSM
    IS --> REPO --> DB

    classDef done fill:#1f6f43,stroke:#3ddc84,color:#fff
    classDef todo fill:#3a3a3a,stroke:#888,color:#ccc
    class FD,ST,DISP,TM,EV,DI,UNK,BSM,IS,REPO,DB done
    class UART,SR todo
```

계층마다 아는 범위가 다르고, **아래층은 위층을 모른다.**

| 계층 | 아는 것 | 모르는 것 |
|---|---|---|
| `codec` | 프레임 경계, CRC | TYPE이 무엇인지 · 스프링 · DB |
| `codec.payload` | 페이로드의 의미 | DB · HTTP |
| `ingest` · `store` | 적재와 배선 | 바이트 |

패키지 분리로 의존 방향을 강제한다. `codec`에는 스프링 애너테이션이 하나도 없다.

---

## 프레임 형식

```
 0      1      2      3      4    5      6    7     8 ...        8+LEN
+------+------+------+------+-----------+-----------+-----+-----+------+
| 0xAA | 0x55 | VER  | TYPE |    SEQ    |    LEN    |  PAYLOAD  | CRC16|
+------+------+------+------+-----------+-----------+-----+-----+------+
                              u16 LE      u16 LE      LEN 옥텟   u16 LE
```

전부 리틀 엔디안. CRC-16/CCITT-FALSE를 오프셋 `0`부터 `8+LEN-1`까지 적용한다 — 동기 패턴을 포함하고 CRC 필드만 제외한다.

| TYPE | 내용 | 주기 | LEN |
|---|---|---|---|
| `0x01` | 센서 표본 묶음 | 2초 | 126 |
| `0x02` | 이상 판정 결과 | 2초 | 40 |
| `0x04` | 장비·모델 정보 | 기동 시 1회 | 16 |

---

## 디코더 상태기계

```mermaid
flowchart LR
    HUNT["HUNT<br/>동기 패턴 탐색"]
    HEADER["HEADER"]
    PAYLOAD["PAYLOAD"]
    VERIFY["VERIFY"]
    RESYNC["RESYNC"]

    HUNT -->|"AA 55 발견"| HEADER
    HEADER -->|"헤더 유효"| PAYLOAD
    PAYLOAD -->|"전체 수신"| VERIFY
    VERIFY -->|"CRC 일치<br/>프레임 인도"| HUNT

    HEADER -->|"VER 불일치<br/>LEN 초과"| RESYNC
    VERIFY -->|"CRC 불일치"| RESYNC
    RESYNC -->|"1옥텟 전진<br/>계수기 증가"| HUNT

    classDef ok fill:#1f6f43,stroke:#3ddc84,color:#fff
    classDef err fill:#6f2b2b,stroke:#e06c6c,color:#fff
    class HUNT,HEADER,PAYLOAD,VERIFY ok
    class RESYNC err
```

**대기와 오류를 구분하는 것**이 핵심이다.

| 상황 | 처리 |
|---|---|
| 동기 패턴 불일치 | 1옥텟 전진, 계수 없음 |
| 헤더가 8옥텟 미만 | **대기** — 상태 보존하고 다음 입력에서 재개 |
| 프레임이 아직 미완 | **대기** |
| VER 불일치 · LEN 초과 · CRC 불일치 | 재동기화, 계수기 증가 |

옥텟이 아직 안 온 것은 오류가 아니다. 이걸 오류로 처리하면 조각나서 들어오는 스트림에서 프레임을 하나도 못 만든다.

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
        timestamptz t0 "추론 — 기동 추정 시각"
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

### 시각 컬럼이 셋인 이유

| 컬럼 | 정체 |
|---|---|
| `ts_ms` | 송신기가 준 원본 (기동 후 경과 밀리초) |
| `received_at` | 관측된 사실 (서버 벽시계) |
| `ts` | 계산값 = `t0 + ts_ms` |

`t0`는 추론값이라 틀릴 수 있다. `received_at`이 남아 있으면 나중에 `t0`를 고쳐 `ts`를 재계산할 수 있다.

### 중복 처리

`(boot_session_id, ts_ms)`에 유니크 제약을 두고 삽입은 `ON CONFLICT DO NOTHING`으로 흘린다. 재전송이 없는 링크에서 중복은 적재 버그를 뜻하므로, 배치 전체를 터뜨리지 않으면서 막는다.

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

    rect rgb(60, 45, 45)
    Note over B,DB: 기동 직후 — 고정 시험 프레임
    B->>D: seq 0 · 미정의 TYPE
    D->>P: Frame
    P-->>P: unknown_type++ 후 폐기

    B->>D: seq 1 · 텔레메트리 (시각 1503 — 가짜)
    D->>P: Frame
    P->>S: Telemetry
    S->>DB: 세션 생성 (t0 = NULL)
    S-->>P: 빈 값 — 기준으로 삼지 않음
    end

    B->>D: seq 4 · 장비 정보
    D->>P: Frame
    P->>S: DeviceInfo
    S->>DB: 세션에 모델 정보 반영

    rect rgb(40, 60, 50)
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
    end
```

손상 프레임이 섞이면 `FrameDecoder` 안에서 처리된다. 위로 올라오지 않고 계수기만 오른다.

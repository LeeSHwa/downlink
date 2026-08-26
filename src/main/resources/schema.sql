-- 기동 세션.
-- 보드에 비휘발성 저장장치가 없어 재부팅하면 ts_ms 도 event_id 도 0 으로 돌아간다.
-- 모든 시각과 이벤트 번호는 이 세션 안에서만 의미가 있다.
CREATE TABLE IF NOT EXISTS boot_session (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- 이 세션의 첫 프레임을 받은 서버 시간
    first_seen_at   TIMESTAMPTZ NOT NULL DEFAULT now(),

    -- 보드가 기동한 것으로 추정되는 절대시각. 관측이 아니라 추론값이다.
    -- 첫 실데이터 프레임에서 t0 = 수신시각 - ts_ms 로 구한다.
    -- 부팅 직후의 고정 시험 프레임은 ts_ms 가 가짜라 기준으로 쓰면 안 되므로,
    -- 장비 정보 프레임 이후의 첫 텔레메트리가 올 때까지 NULL 로 둔다.
    t0              TIMESTAMPTZ,

    -- 장비 정보 프레임의 내용. 송출이 권고 사항이라 없을 수 있다.
    fw_ver          INTEGER,
    model_params    BIGINT,
    model_cksum     DOUBLE PRECISION,
    n_channels      SMALLINT,
    window_len      SMALLINT,

    closed_at       TIMESTAMPTZ
);


-- 텔레메트리 표본. 한 프레임이 4행으로 펼쳐진다.
CREATE TABLE IF NOT EXISTS tm_sample (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    boot_session_id BIGINT      NOT NULL REFERENCES boot_session(id),

    ts              TIMESTAMPTZ NOT NULL,   -- t0 + ts_ms. 계산된 측정 시각
    ts_ms           BIGINT      NOT NULL,   -- 기동 후 경과 밀리초 (원본)
    seq             INTEGER     NOT NULL,   -- 실어온 프레임의 SEQ

    -- 프레임을 받은 서버 시각. ts 는 t0 에서 파생되므로 t0 추정이 틀리면 같이 틀린다.
    -- 이 값이 있으면 나중에 t0 를 고쳐 ts 를 재계산할 수 있다.
    received_at     TIMESTAMPTZ NOT NULL DEFAULT now(),

    -- 전압 (mV). 채널 색인은 전원 레일에 고정 대응한다.
    v_vddreg        NUMERIC(6,1) NOT NULL,
    v_vdda25        NUMERIC(6,1) NOT NULL,
    v_vdd25         NUMERIC(6,1) NOT NULL,
    v_vdda_reg      NUMERIC(6,1) NOT NULL,

    -- 전류 (mA)
    i_vddreg        NUMERIC(6,1) NOT NULL,
    i_vdda25        NUMERIC(6,1) NOT NULL,
    i_vdd25         NUMERIC(6,1) NOT NULL,
    i_vdda_reg      NUMERIC(6,1) NOT NULL,

    temp_c          NUMERIC(7,4) NOT NULL,  -- 1/16 단위라 소수 4자리
    acc_n           INTEGER      NOT NULL,
    p1_acc_mean     NUMERIC(12,2) NOT NULL,

    -- 코어별 작업 카운터 증분
    hart2           INTEGER NOT NULL,
    hart3           INTEGER NOT NULL,
    hart4           INTEGER NOT NULL,

    -- 재전송이 없으므로 같은 표본이 두 번 들어올 이유가 없다.
    -- 중복은 적재 버그를 뜻하므로 제약으로 막고, 삽입은 ON CONFLICT DO NOTHING 으로 흘린다.
    CONSTRAINT uq_tm_sample UNIQUE (boot_session_id, ts_ms)
);

CREATE INDEX IF NOT EXISTS ix_tm_sample_ts
    ON tm_sample (boot_session_id, ts DESC);


-- 이상 판정 결과. 정상일 때도 주기적으로 들어온다.
CREATE TABLE IF NOT EXISTS evt_event (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    boot_session_id BIGINT      NOT NULL REFERENCES boot_session(id),

    ts              TIMESTAMPTZ NOT NULL,
    ts_ms           BIGINT      NOT NULL,
    seq             INTEGER     NOT NULL,
    received_at     TIMESTAMPTZ NOT NULL DEFAULT now(),

    mse             REAL     NOT NULL,
    z_max           REAL     NOT NULL,
    worst_ch        SMALLINT NOT NULL,

    -- 비트 0 지속경보(mse) · 1 지속경보(z) · 2 순간초과(mse) · 3 순간초과(z)
    --      4 이벤트 개시 · 5 이벤트 종료
    alarm_flags     SMALLINT NOT NULL,

    -- 0 = 정상 구간, n = 이 세션의 n번째 이벤트.
    -- 개시부터 종료 프레임까지 같은 값이 유지되므로 GROUP BY 로 구간을 낸다.
    event_id        INTEGER  NOT NULL,

    err_ch_0        REAL NOT NULL,
    err_ch_1        REAL NOT NULL,
    err_ch_2        REAL NOT NULL,
    err_ch_3        REAL NOT NULL,
    err_ch_4        REAL NOT NULL,
    err_ch_5        REAL NOT NULL,

    CONSTRAINT uq_evt_event UNIQUE (boot_session_id, ts_ms)
);

CREATE INDEX IF NOT EXISTS ix_evt_event_ts
    ON evt_event (boot_session_id, ts DESC);

-- 이벤트 구간 집계용. 정상 구간(0)이 대부분이므로 부분 인덱스로 줄인다.
CREATE INDEX IF NOT EXISTS ix_evt_event_event
    ON evt_event (boot_session_id, event_id)
    WHERE event_id > 0;


-- 디코더 계수기 스냅샷.
CREATE TABLE IF NOT EXISTS decoder_stat (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    boot_session_id   BIGINT REFERENCES boot_session(id),

    reader_started_at TIMESTAMPTZ NOT NULL,
    captured_at       TIMESTAMPTZ NOT NULL,

    err_version       BIGINT NOT NULL,
    err_length        BIGINT NOT NULL,
    err_crc           BIGINT NOT NULL,
    lost_frames       BIGINT NOT NULL,
    unknown_type      BIGINT NOT NULL,

    -- 링크 생사 판정용. 마지막 유효 프레임 수신 시각.
    last_frame_at     TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS ix_decoder_stat_at
    ON decoder_stat (captured_at DESC);

"""보드 흉내. 2Hz 로 표본을 모아 2초마다 TM 1개와 판정 1개를 낸다.

정상 범위와 이상 거동은 실제 보드가 남긴 tm_sample · evt_event 의 분포에서 잡았다.
"""

import random

import frames

FRAME_PERIOD_MS = 2000
SAMPLE_INTERVAL_MS = 500
SAMPLES_PER_FRAME = FRAME_PERIOD_MS // SAMPLE_INTERVAL_MS

MSE_TH = 0.05
Z_TH = 20.0
ALARM_AFTER = 5             # 연속 초과 5회째에 지속 경보. 실데이터가 이렇다

SIM_FW_VER = 99             # 실보드는 3. boot_session 에서 생성기 데이터를 가려낸다

MODE_NORMAL, MODE_RATIO, MODE_ALL = "normal", "ratio", "all"
MEAN_EPISODE_FRAMES = 15    # 간헐 모드의 이상 구간 평균 길이. 30초

_NORMAL_ERR = (0.0077, 0.0052, 0.0052, 0.0044, 0.0023, 0.0060)


class Board:

    def __init__(self):
        self.mode = MODE_NORMAL
        self.ratio = 0.10
        self.reboot()

    def reboot(self):
        self.tick = 0
        self.anomalous = False
        self.severity = 0.0
        self.worst = 4
        self.mse_run = 0
        self.z_run = 0
        self.event_id = 0
        self.in_event = False
        self.last_flags = 0
        self.last_mse = 0.0

    def boot_frames(self):
        return [(frames.TYPE_INFO, frames.device_info(SIM_FW_VER, 36886, 86.98017888286176, 6, 64))]

    def step(self):
        """2초 한 주기. 보낼 (TYPE, 페이로드) 목록을 돌려준다."""
        self.tick += 1
        now_ms = self.tick * FRAME_PERIOD_MS
        self._advance_anomaly()

        samples = [self._sample(i) for i in range(SAMPLES_PER_FRAME)]
        tm = frames.telemetry(now_ms - FRAME_PERIOD_MS, SAMPLE_INTERVAL_MS, samples)
        return [(frames.TYPE_TM, tm), (frames.TYPE_EVT, self._judge(now_ms))]

    def _advance_anomaly(self):
        was = self.anomalous

        if self.mode == MODE_ALL:
            self.anomalous = True
        elif self.mode == MODE_NORMAL:
            self.anomalous = False
        else:
            # 2상태 마르코프. 이상 구간 비율의 기댓값이 ratio 가 된다
            p_end = 1 / MEAN_EPISODE_FRAMES
            p_start = self.ratio * p_end / (1 - self.ratio)
            self.anomalous = random.random() >= p_end if was else random.random() < p_start

        if self.anomalous and not was:
            self.worst = random.choice((4, 4, 5, 0))

        if self.anomalous:
            self.severity = min(1.0, self.severity + 0.05)
        else:
            self.severity *= 0.3

    def _sample(self, i):
        s = self.severity
        i_vddreg = random.gauss(1139.6, 43.1) + 350 * s
        return frames.sample(
            v_mv=[random.gauss(1073.4, 1.5) - 8 * s,
                  random.gauss(2399.0, 0.8),
                  random.gauss(2398.3, 0.8),
                  random.gauss(1043.8, 0.8)],
            i_ma=[i_vddreg,
                  random.gauss(37.2, 0.47),
                  random.gauss(18.0, 0.48),
                  random.gauss(93.9, 0.48)],
            temp_c=random.gauss(30.7, 0.3) + 6 * s,
            acc_n=random.choice((3, 4, 4, 4)),
            p1_mean=1024391 * i_vddreg / 1139.6,
            hart=[0 if i == 0 else random.randint(10, 11),
                  random.choice((0, 0, random.randint(8, 11))),
                  random.choice((0, 0, 0, random.randint(5, 9)))])

    def _judge(self, now_ms):
        s2 = self.severity ** 2

        err = [abs(random.gauss(b, b * 0.4)) for b in _NORMAL_ERR]
        err[self.worst] += 90 * s2
        err[(self.worst + 1) % 6] += 35 * s2
        mse = sum(err) / len(err)

        z = abs(random.gauss(1.5, 1.0)) + 27000 * s2
        if random.random() < 0.01:
            z += random.uniform(25, 300)        # 경보까지 가지 않는 순간 튐

        over_mse, over_z = mse > MSE_TH, z > Z_TH
        self.mse_run = self.mse_run + 1 if over_mse else 0
        self.z_run = self.z_run + 1 if over_z else 0
        alarm_mse, alarm_z = self.mse_run >= ALARM_AFTER, self.z_run >= ALARM_AFTER

        flags = (alarm_mse * frames.ALARM_MSE | alarm_z * frames.ALARM_Z
                 | over_mse * frames.OVER_MSE | over_z * frames.OVER_Z)

        active = alarm_mse or alarm_z
        if active and not self.in_event:
            self.event_id = self.event_id % 0xFFFF + 1
            flags |= frames.EDGE_UP
        elif not active and self.in_event:
            flags |= frames.EDGE_DOWN            # 종료 프레임까지 event_id 를 유지한다
        event_id = self.event_id if active or self.in_event else 0
        self.in_event = active

        self.last_flags, self.last_mse = flags, mse
        worst = max(range(len(err)), key=err.__getitem__)
        return frames.event(now_ms, mse, z, worst, flags, event_id, err)

"""프레임 부호화. 수신 측 codec 패키지의 거울상이다. 전부 리틀 엔디안."""

import struct

SYNC = b"\xAA\x55"
VER_1 = 0x01

TYPE_TM = 0x01
TYPE_EVT = 0x02
TYPE_INFO = 0x04

ALARM_MSE = 1 << 0
ALARM_Z = 1 << 1
OVER_MSE = 1 << 2
OVER_Z = 1 << 3
EDGE_UP = 1 << 4
EDGE_DOWN = 1 << 5

_SAMPLE = struct.Struct("<4H4HhHI3H")      # 30
_TM_PREFIX = struct.Struct("<IBB")          # 6
_EVT = struct.Struct("<IffBBH6f")           # 40
_INFO = struct.Struct("<HIdBB")             # 16


def crc16_ccitt_false(data: bytes) -> int:
    crc = 0xFFFF
    for b in data:
        crc ^= b << 8
        for _ in range(8):
            crc = ((crc << 1) ^ 0x1021) if crc & 0x8000 else (crc << 1)
            crc &= 0xFFFF
    return crc


def encode(frame_type: int, seq: int, payload: bytes) -> bytes:
    head = SYNC + struct.pack("<BBHH", VER_1, frame_type, seq & 0xFFFF, len(payload))
    body = head + payload
    return body + struct.pack("<H", crc16_ccitt_false(body))


def sample(v_mv, i_ma, temp_c, acc_n, p1_mean, hart) -> bytes:
    """물리량을 받아 고정소수점으로 부호화한다. 전압·전류 0.1, 온도 1/16, 전력 1/4."""
    return _SAMPLE.pack(
        *(_u16(round(x * 10)) for x in v_mv),
        *(_u16(round(x * 10)) for x in i_ma),
        max(-32768, min(32767, round(temp_c * 16))),
        _u16(acc_n),
        max(0, min(0xFFFFFFFF, round(p1_mean * 4))),
        *(_u16(h) for h in hart))


def telemetry(base_ts_ms: int, interval_ms: int, samples: list[bytes]) -> bytes:
    return _TM_PREFIX.pack(base_ts_ms, len(samples), interval_ms // 10) + b"".join(samples)


def event(ts_ms, mse, z_max, worst_ch, flags, event_id, err_ch) -> bytes:
    return _EVT.pack(ts_ms, mse, z_max, worst_ch, flags, event_id, *err_ch)


def device_info(fw_ver, model_params, model_cksum, n_channels, window_len) -> bytes:
    return _INFO.pack(fw_ver, model_params, model_cksum, n_channels, window_len)


def _u16(x: int) -> int:
    return max(0, min(0xFFFF, x))

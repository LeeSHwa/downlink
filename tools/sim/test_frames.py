"""수신 측 TestVectors 와 같은 바이트가 나오는지 본다. python -m unittest -v"""

import struct
import unittest

import frames

# src/test/java/dev/lsh/downlink/codec/TestVectors.java 에서 옮겨왔다
_TM_SAMPLE = "C1 29 B6 5D B6 5D C8 28 F6 29 70 01 B9 00 AC 03 B8 01 04 00 20 B7 39 00 00 00 00 00 00 00 "
TM_FRAME = bytes.fromhex(
    "AA 55 01 01 01 00 7E 00 DF 05 00 00 04 32 " + _TM_SAMPLE * 4 + "78 8B")
EVENT_FRAME = bytes.fromhex(
    "AA 55 01 02 02 00 28 00 D0 07 00 00 F4 37 A1 3A "
    "CD CC EC 3F 03 01 00 00 52 49 9D 3A 89 D2 5E 3B "
    "27 A0 09 3B EC 51 38 3D E0 2D 90 3A FA ED 6B 3A "
    "1E 47")
UNKNOWN_TYPE_FRAME = bytes.fromhex("AA 55 01 7F 00 00 00 00 44 88")


def payload_of(frame: bytes) -> bytes:
    return frame[8:-2]


class FramesTest(unittest.TestCase):

    def test_crc_표준_점검값(self):
        self.assertEqual(frames.crc16_ccitt_false(b"123456789"), 0x29B1)

    def test_빈_페이로드_프레임(self):
        self.assertEqual(frames.encode(0x7F, 0, b""), UNKNOWN_TYPE_FRAME)

    def test_물리량에서_TM_프레임까지(self):
        s = frames.sample(
            v_mv=[1068.9, 2399.0, 2399.0, 1044.0],
            i_ma=[1074.2, 36.8, 18.5, 94.0],
            temp_c=27.5, acc_n=4, p1_mean=945608.0, hart=[0, 0, 0])
        payload = frames.telemetry(1503, 500, [s] * 4)

        self.assertEqual(frames.encode(frames.TYPE_TM, 1, payload), TM_FRAME)

    def test_EVT_프레임(self):
        f = struct.unpack("<IffBBH6f", payload_of(EVENT_FRAME))
        payload = frames.event(*f[:6], f[6:])

        self.assertEqual(frames.encode(frames.TYPE_EVT, 2, payload), EVENT_FRAME)

    def test_장비정보_길이(self):
        self.assertEqual(len(frames.device_info(3, 36886, 86.98, 6, 64)), 16)


if __name__ == "__main__":
    unittest.main()

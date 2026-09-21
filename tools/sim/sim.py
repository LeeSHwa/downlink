"""보드 대신 프레임을 루프백 UDP 로 쏘는 생성기. 수신 측은 --spring.profiles.active=sim 으로 띄운다.

    python sim.py [--port 50001]
"""

import argparse
import random
import socket
import threading
import time
import tkinter as tk
from tkinter import ttk

import frames
from board import FRAME_PERIOD_MS, MODE_ALL, MODE_NORMAL, MODE_RATIO, Board


class Downlink:
    """SEQ 를 매기고 링크 고장을 주입한다. 보드가 아니라 전송로의 일이다."""

    def __init__(self, host, port):
        self.addr = (host, port)
        self.sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        self.seq = 0
        self.sent = self.dropped = self.failed = 0
        self.drop_next = False
        self.corrupt_next = False

    def send(self, frame_type, payload):
        frame = bytearray(frames.encode(frame_type, self.seq, payload))
        self.seq = (self.seq + 1) & 0xFFFF

        if self.drop_next:
            self.drop_next = False
            self.dropped += 1
            return
        if self.corrupt_next:
            self.corrupt_next = False
            frame[random.randrange(8, len(frame) - 2)] ^= 0x01    # 페이로드만. CRC 가 잡는다

        try:
            self.sock.sendto(frame, self.addr)
            self.sent += 1
        except OSError:
            self.failed += 1


class Runner:
    """전원이 켜져 있는 동안 2초마다 한 주기를 송신한다. 켤 때마다 기동부터 시작한다."""

    def __init__(self, board, link):
        self.board = board
        self.link = link
        self.thread = None
        self.stop_event = threading.Event()

    @property
    def on(self):
        return self.thread is not None and self.thread.is_alive()

    def power_on(self):
        if self.on:
            return
        self.stop_event.clear()
        self.thread = threading.Thread(target=self._run, name="sim-tx", daemon=True)
        self.thread.start()

    def power_off(self):
        self.stop_event.set()
        if self.thread:
            self.thread.join()

    def _run(self):
        self.board.reboot()
        self.link.seq = 0
        for t, p in self.board.boot_frames():
            self.link.send(t, p)

        # sleep 을 반복하면 처리 시간만큼 밀리므로 시작 시각 기준으로 잰다
        start = time.monotonic()
        n = 0
        while True:
            n += 1
            delay = start + n * FRAME_PERIOD_MS / 1000 - time.monotonic()
            if self.stop_event.wait(max(0.0, delay)):
                return
            for t, p in self.board.step():
                self.link.send(t, p)


class App:

    def __init__(self, root, runner):
        self.root = root
        self.runner = runner
        self.board = runner.board
        self.link = runner.link

        root.title(f"downlink sim → udp {self.link.addr[0]}:{self.link.addr[1]}")
        root.resizable(False, False)
        pad = {"padx": 8, "pady": 4}

        power = ttk.Frame(root)
        power.pack(fill="x", **pad)
        self.power_btn = ttk.Button(power, text="전원 켜기", command=self._toggle_power)
        self.power_btn.pack(side="left")
        ttk.Button(power, text="재부팅", command=self._reboot).pack(side="left", padx=4)

        mode = ttk.LabelFrame(root, text="이상 모드")
        mode.pack(fill="x", **pad)
        self.mode = tk.StringVar(value=MODE_NORMAL)
        for text, value in (("정상", MODE_NORMAL), ("간헐 이상", MODE_RATIO), ("전부 이상", MODE_ALL)):
            ttk.Radiobutton(mode, text=text, value=value, variable=self.mode,
                            command=self._apply_mode).pack(side="left", padx=4)

        self.ratio = tk.IntVar(value=10)
        self.ratio_label = ttk.Label(mode, width=5)
        self.ratio_label.pack(side="right", padx=4)
        self.ratio_scale = ttk.Scale(mode, from_=1, to=90, variable=self.ratio,
                                     command=lambda _: self._apply_mode())
        self.ratio_scale.pack(side="right")

        fault = ttk.LabelFrame(root, text="링크 고장 주입 (다음 프레임 1개)")
        fault.pack(fill="x", **pad)
        ttk.Button(fault, text="유실",
                   command=lambda: setattr(self.link, "drop_next", True)).pack(side="left", padx=4)
        ttk.Button(fault, text="비트 반전",
                   command=lambda: setattr(self.link, "corrupt_next", True)).pack(side="left", padx=4)

        self.status = ttk.Label(root, font=("Consolas", 10), justify="left")
        self.status.pack(fill="x", **pad)

        self._apply_mode()
        self._refresh()

    def _toggle_power(self):
        if self.runner.on:
            self.runner.power_off()
        else:
            self.runner.power_on()

    def _reboot(self):
        self.runner.power_off()
        self.runner.power_on()

    def _apply_mode(self):
        ratio = round(self.ratio.get())
        self.board.mode = self.mode.get()
        self.board.ratio = ratio / 100
        self.ratio_label.config(text=f"{ratio}%")
        self.ratio_scale.state(["!disabled"] if self.board.mode == MODE_RATIO else ["disabled"])

    def _refresh(self):
        b, l = self.board, self.link
        self.power_btn.config(text="전원 끄기" if self.runner.on else "전원 켜기")
        self.status.config(text=(
            f"seq {l.seq:5d}   ts_ms {b.tick * FRAME_PERIOD_MS:9d}\n"
            f"송신 {l.sent}   유실 {l.dropped}   실패 {l.failed}\n"
            f"이상 {'예' if b.anomalous else '아니오'}   강도 {b.severity:.2f}   mse {b.last_mse:.3f}\n"
            f"flags 0x{b.last_flags:02X}   event_id {b.event_id if b.in_event else 0}"))
        self.root.after(500, self._refresh)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=50001)
    args = ap.parse_args()

    runner = Runner(Board(), Downlink(args.host, args.port))
    root = tk.Tk()
    App(root, runner)
    root.protocol("WM_DELETE_WINDOW", lambda: (runner.power_off(), root.destroy()))
    root.mainloop()


if __name__ == "__main__":
    main()

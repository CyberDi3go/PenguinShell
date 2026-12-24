# SPDX-License-Identifier: GPL-3.0-or-later
"""Tell the app that Debian receives the controllers. See "Probar el mando"."""
import os
import select
import struct
import time

TEST = 0x7F03
END = time.monotonic() + 120  # Without any controller. With one, the app decides.


def say(pad, value):
    os.write(pad, struct.pack("<qqHHi", 0, 0, TEST, 0, value))


pads = {}
while pads or time.monotonic() < END:
    for number in range(4):
        path = f"/dev/input/event{number}"
        if path in pads.values() or not os.path.exists(path):
            continue
        try:
            pad = os.open(path, os.O_RDWR | os.O_NONBLOCK)
            pads[pad] = path
            say(pad, 0)
        except OSError:
            continue
    for pad in select.select(list(pads), [], [], 0.5)[0]:
        try:
            if os.read(pad, 4096):
                say(pad, 1)
                continue
        except BlockingIOError:
            continue
        except OSError:
            pass
        os.close(pad)
        if os.path.exists(pads.pop(pad)):
            raise SystemExit  # The test is over. Otherwise it was the controller.

# SPDX-License-Identifier: GPL-3.0-or-later
"""Arrange the open windows of the current workspace in a grid, or keep the
active one above the Android keyboard.

Uses the standard EWMH messages through the X library that Xfce already loads.
Nothing extra to install, and no window contents are read.
"""
import ctypes
import sys
import time


def cells(count, area):
    """Split an area into count cells, close to the shape of a terminal."""
    x, y, width, height = area
    best = None
    for columns in range(1, count + 1):
        rows = (count + columns - 1) // columns
        shape = (width / columns) / (height / rows)
        cost = max(shape / 1.5, 1.5 / shape) + 0.35 * (rows * columns - count)
        if best is None or cost < best[0]:
            best = (cost, columns, rows)
    _, columns, rows = best
    result = []
    for row in range(rows):
        # A short last row shares its whole width instead of leaving a hole.
        used = min(columns, count - row * columns)
        top, bottom = y + height * row // rows, y + height * (row + 1) // rows
        for column in range(used):
            left, right = x + width * column // used, x + width * (column + 1) // used
            result.append((left, top, right - left, bottom - top))
    return result


KEPT = "_PENGUIN_BEFORE_KEYBOARD"


def inside(frame, area):
    """The same window moved, and shrunk if needed, to fit the area."""
    x, y, width, height = frame
    width, height = min(width, area[2]), min(height, area[3])
    return (max(area[0], min(x, area[0] + area[2] - width)),
            max(area[1], min(y, area[1] + area[3] - height)), width, height)


class Event(ctypes.Structure):
    _fields_ = [("type", ctypes.c_int), ("serial", ctypes.c_ulong), ("send_event", ctypes.c_int),
                ("display", ctypes.c_void_p), ("window", ctypes.c_ulong), ("message", ctypes.c_ulong),
                ("format", ctypes.c_int), ("data", ctypes.c_long * 5), ("pad", ctypes.c_long * 24)]


class Desktop:
    def __init__(self):
        self.x = x = ctypes.CDLL("libX11.so.6")
        x.XOpenDisplay.restype = ctypes.c_void_p
        x.XDefaultRootWindow.restype = ctypes.c_ulong
        x.XDefaultRootWindow.argtypes = [ctypes.c_void_p]
        x.XInternAtom.restype = ctypes.c_ulong
        x.XInternAtom.argtypes = [ctypes.c_void_p, ctypes.c_char_p, ctypes.c_int]
        x.XGetWindowProperty.argtypes = [
            ctypes.c_void_p, ctypes.c_ulong, ctypes.c_ulong, ctypes.c_long, ctypes.c_long, ctypes.c_int,
            ctypes.c_ulong, ctypes.POINTER(ctypes.c_ulong), ctypes.POINTER(ctypes.c_int),
            ctypes.POINTER(ctypes.c_ulong), ctypes.POINTER(ctypes.c_ulong), ctypes.POINTER(ctypes.c_void_p)]
        x.XFree.argtypes = [ctypes.c_void_p]
        whole, place = ctypes.POINTER(ctypes.c_uint), ctypes.POINTER(ctypes.c_int)
        x.XGetGeometry.argtypes = [ctypes.c_void_p, ctypes.c_ulong, ctypes.POINTER(ctypes.c_ulong),
                                   place, place, whole, whole, whole, whole]
        x.XTranslateCoordinates.argtypes = [ctypes.c_void_p, ctypes.c_ulong, ctypes.c_ulong, ctypes.c_int,
                                            ctypes.c_int, place, place, ctypes.POINTER(ctypes.c_ulong)]
        x.XChangeProperty.argtypes = [ctypes.c_void_p, ctypes.c_ulong, ctypes.c_ulong, ctypes.c_ulong,
                                      ctypes.c_int, ctypes.c_int, ctypes.c_void_p, ctypes.c_int]
        x.XDeleteProperty.argtypes = [ctypes.c_void_p, ctypes.c_ulong, ctypes.c_ulong]
        x.XSendEvent.argtypes = [ctypes.c_void_p, ctypes.c_ulong, ctypes.c_int, ctypes.c_long, ctypes.c_void_p]
        x.XSync.argtypes = [ctypes.c_void_p, ctypes.c_int]
        # A window can close between the list and the message. Ignore it.
        self.handler = ctypes.CFUNCTYPE(ctypes.c_int, ctypes.c_void_p, ctypes.c_void_p)(lambda *_: 0)
        x.XSetErrorHandler(self.handler)
        self.display = x.XOpenDisplay(None)
        if not self.display:
            raise SystemExit(1)
        self.root = x.XDefaultRootWindow(self.display)

    def atom(self, name):
        return self.x.XInternAtom(self.display, name.encode(), 0)

    def numbers(self, window, name):
        kind, size = ctypes.c_ulong(), ctypes.c_int()
        count, rest, data = ctypes.c_ulong(), ctypes.c_ulong(), ctypes.c_void_p()
        if self.x.XGetWindowProperty(self.display, window, self.atom(name), 0, 1024, 0, 0, kind, size,
                                     count, rest, data) or not data:
            return []
        try:
            if size.value != 32:
                return []
            return list(ctypes.cast(data, ctypes.POINTER(ctypes.c_ulong))[:count.value])
        finally:
            self.x.XFree(data)

    def send(self, window, name, *values):
        event = Event(type=33, send_event=1, display=self.display, window=window,
                      message=self.atom(name), format=32)
        for index, value in enumerate(values):
            event.data[index] = value
        self.x.XSendEvent(self.display, self.root, 0, 0x180000, ctypes.byref(event))

    def windows(self):
        current = (self.numbers(self.root, "_NET_CURRENT_DESKTOP") or [0])[0]
        skip = {self.atom("_NET_WM_WINDOW_TYPE_" + t) for t in
                ("DOCK", "DESKTOP", "DIALOG", "SPLASH", "UTILITY", "TOOLBAR", "MENU", "NOTIFICATION")}
        hidden = {self.atom("_NET_WM_STATE_" + s) for s in ("HIDDEN", "SKIP_TASKBAR", "FULLSCREEN")}
        return [w for w in self.numbers(self.root, "_NET_CLIENT_LIST")
                if self.numbers(w, "_NET_WM_DESKTOP")[:1] == [current]
                and not skip & set(self.numbers(w, "_NET_WM_WINDOW_TYPE"))
                and not hidden & set(self.numbers(w, "_NET_WM_STATE"))]

    def area(self):
        current = (self.numbers(self.root, "_NET_CURRENT_DESKTOP") or [0])[0]
        areas = self.numbers(self.root, "_NET_WORKAREA")
        return areas[4 * current:4 * current + 4] or areas[:4]

    def size(self, window):
        """Width and height, or None when the window is gone."""
        unused = ctypes.c_ulong()
        x, y = ctypes.c_int(), ctypes.c_int()
        width, height, border, depth = (ctypes.c_uint() for _ in range(4))
        if not self.x.XGetGeometry(self.display, window, unused, x, y, width, height, border, depth):
            return None
        return width.value, height.value

    def frame(self, window):
        """The window on the screen with its borders."""
        size, borders = self.size(window), self.borders(window)
        if size is None:
            return None
        x, y, child = ctypes.c_int(), ctypes.c_int(), ctypes.c_ulong()
        self.x.XTranslateCoordinates(self.display, window, self.root, 0, 0, x, y, child)
        left, right, top, bottom = borders
        return x.value - left, y.value - top, size[0] + left + right, size[1] + top + bottom

    def borders(self, window):
        return (self.numbers(window, "_NET_FRAME_EXTENTS") + [0] * 4)[:4]

    def place(self, window, frame):
        x, y, width, height = frame
        left, right, top, bottom = self.borders(window)
        # Source 2 is the user. Flags ask for a new position and size.
        self.send(window, "_NET_MOVERESIZE_WINDOW", 1 | 0xF << 8 | 2 << 12, x, y,
                  max(1, width - left - right), max(1, height - top - bottom))

    def settled(self):
        """The usable area, once the panel and the window manager know the new screen."""
        limit = time.monotonic() + 1
        while True:
            area, screen = self.area(), self.size(self.root)
            if len(area) == 4 and area[0] + area[2] <= screen[0] and area[1] + area[3] <= screen[1]:
                return area
            if time.monotonic() > limit:
                return None
            time.sleep(.05)

    def above_keyboard(self):
        area = self.settled()
        active = (self.numbers(self.root, "_NET_ACTIVE_WINDOW") or [0])[0]
        if area is None or active not in self.windows():
            return
        full = {self.atom("_NET_WM_STATE_MAXIMIZED_" + s) for s in ("HORZ", "VERT")}
        now = self.frame(active)
        # The window manager already adapts maximised windows.
        if now is None or full & set(self.numbers(active, "_NET_WM_STATE")):
            return
        new = inside(now, area)
        if new == now:
            return
        # The first size counts when the keyboard changes height while open.
        before = self.numbers(active, KEPT)[:4] or [v & 0xFFFFFFFF for v in now]
        note = (ctypes.c_ulong * 6)(*before, *new[2:])
        self.x.XChangeProperty(self.display, active, self.atom(KEPT), 6, 32, 0, note, 6)
        self.place(active, new)
        self.x.XSync(self.display, 0)

    def without_keyboard(self):
        changed = [w for w in self.numbers(self.root, "_NET_CLIENT_LIST") if self.numbers(w, KEPT)]
        if not changed or self.settled() is None:
            return
        for window in changed:
            note, now = self.numbers(window, KEPT), self.frame(window)
            self.x.XDeleteProperty(self.display, window, self.atom(KEPT))
            # Leave it alone if the user gave it another size meanwhile.
            # Terminals round their size down to whole letters.
            if len(note) == 6 and now and all(0 <= a - b < 40 for a, b in zip(note[4:], now[2:])):
                x, y = (v - (1 << 32) if v >> 31 else v for v in note[:2])
                self.place(window, (x, y, note[2], note[3]))
        self.x.XSync(self.display, 0)

    def arrange(self):
        windows, area = self.windows()[-9:], self.area()
        if not windows or len(area) != 4:
            return
        wide, tall = self.atom("_NET_WM_STATE_MAXIMIZED_HORZ"), self.atom("_NET_WM_STATE_MAXIMIZED_VERT")
        for window in windows:
            self.send(window, "_NET_WM_STATE", 0, wide, tall, 2)
        self.x.XSync(self.display, 0)
        for window, cell in zip(windows, cells(len(windows), area)):
            self.place(window, cell)
        self.x.XSync(self.display, 0)


def main():
    argument = sys.argv[1] if len(sys.argv) > 1 else "0"
    desktop = Desktop()
    if argument == "keys-on":
        return desktop.above_keyboard()
    if argument == "keys-off":
        return desktop.without_keyboard()
    extra = int(argument)
    if extra:
        # Started next to the program that opens them. Never wait for long.
        goal, limit = len(desktop.windows()) + extra, time.monotonic() + 12
        print("ready", flush=True)
        while len(desktop.windows()) < goal and time.monotonic() < limit:
            time.sleep(.1)
        time.sleep(.15)
    desktop.arrange()


if __name__ == "__main__":
    main()

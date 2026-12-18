# SPDX-License-Identifier: GPL-3.0-or-later
"""One local X11 window. All Xlib and Cairo calls stay on the UI thread."""
from __future__ import annotations

import ctypes as C
import locale
import os
import re
import select
import time

I, U, L, XID = C.c_int, C.c_uint, C.c_long, C.c_ulong
P, S = C.c_void_p, C.c_char_p
ref = C.byref


# XEvent is a 24-long union. These fields use the native Xlib ABI, not the
# 32-byte protocol representation. Only the relevant union members are read.
class _Base(C.Structure):
    _fields_ = [('type', I), ('serial', XID), ('sent', I), ('display', P), ('window', XID)]


class _Input(_Base):
    _fields_ = [('root', XID), ('sub', XID), ('time', XID), ('x', I), ('y', I),
                ('root_x', I), ('root_y', I), ('state', U), ('code', U), ('same_screen', I)]


class _Configure(_Base):
    _fields_ = [('target', XID), ('x', I), ('y', I), ('width', I), ('height', I),
                ('border', I), ('above', XID), ('override', I)]


class _Client(_Base):
    _fields_ = [('message_type', XID), ('format', I), ('data', L * 5)]


class _Selection(_Base):
    _fields_ = [('selection', XID), ('target', XID), ('property', XID), ('time', XID)]


class _Event(C.Union):
    _fields_ = [('base', _Base), ('input', _Input), ('size', _Configure),
                ('client', _Client), ('selection', _Selection), ('pad', L * 24)]


class _Hints(C.Structure):
    _fields_ = [('flags', L), ('x', I), ('y', I), ('w', I), ('h', I),
                ('min_w', I), ('min_h', I), ('rest', I * 11)]


class _Class(C.Structure):
    _fields_ = [('name', S), ('resource_class', S)]


def _libraries():
    if C.sizeof(L) != 8 or C.sizeof(P) != 8 or C.sizeof(_Event) != 192:
        raise RuntimeError('El escritorio requiere una plataforma de 64 bits.')
    try:
        x = C.CDLL('libX11.so.6')
        c = C.CDLL('libcairo.so.2')
    except OSError as exc:
        raise RuntimeError('Faltan las bibliotecas de X11 o Cairo.') from exc

    def bind(lib, name, result, *args):
        f = getattr(lib, name)
        f.restype, f.argtypes = result, args

    bind(x, 'XOpenDisplay', P, S)
    for name in ('XCloseDisplay', 'XDefaultScreen', 'XConnectionNumber', 'XFlush', 'XPending'):
        bind(x, name, I, P)
    for name in ('XDisplayWidth', 'XDisplayHeight'):
        bind(x, name, I, P, I)
    bind(x, 'XRootWindow', XID, P, I)
    bind(x, 'XDefaultVisual', P, P, I)
    bind(x, 'XCreateSimpleWindow', XID, P, XID, I, I, U, U, U, XID, XID)
    bind(x, 'XMoveResizeWindow', I, P, XID, I, I, U, U)
    bind(x, 'XSetWMNormalHints', None, P, XID, P)
    bind(x, 'XSetClassHint', I, P, XID, P)
    bind(x, 'XStoreName', I, P, XID, S)
    bind(x, 'XInternAtom', XID, P, S, I)
    bind(x, 'XSetWMProtocols', I, P, XID, P, I)
    bind(x, 'XChangeProperty', I, P, XID, XID, XID, I, I, P, I)
    bind(x, 'XConvertSelection', I, P, XID, XID, XID, XID, XID)
    bind(x, 'XGetWindowProperty', I, P, XID, XID, L, L, I, XID, P, P, P, P, P)
    bind(x, 'XDeleteProperty', I, P, XID, XID)
    bind(x, 'XFree', I, P)
    bind(x, 'XSelectInput', I, P, XID, L)
    bind(x, 'XMapWindow', I, P, XID)
    bind(x, 'XNextEvent', I, P, P)
    bind(x, 'XFilterEvent', I, P, XID)
    bind(x, 'XSetLocaleModifiers', S, S)
    bind(x, 'XOpenIM', P, P, P, S, S)
    bind(x, 'XCloseIM', I, P)
    bind(x, 'XCreateIC', P, P)  # fixed argument of the variadic call
    for name in ('XDestroyIC', 'XSetICFocus', 'XUnsetICFocus'):
        bind(x, name, None, P)
    bind(x, 'XKeysymToString', S, XID)
    bind(x, 'XLookupString', I, P, P, I, P, P)
    bind(x, 'Xutf8LookupString', I, P, P, P, I, P, P)

    bind(c, 'cairo_xlib_surface_create', P, P, XID, P, I, I)
    bind(c, 'cairo_xlib_surface_set_size', None, P, I, I)
    bind(c, 'cairo_surface_create_similar', P, P, I, I, I)
    bind(c, 'cairo_create', P, P)
    bind(c, 'cairo_set_source_surface', None, P, P, C.c_double, C.c_double)
    for name in ('cairo_status', 'cairo_surface_status'):
        bind(c, name, I, P)
    for name in ('cairo_destroy', 'cairo_paint', 'cairo_surface_flush', 'cairo_surface_destroy'):
        bind(c, name, None, P)
    return x, c


def _display(value):
    if not re.fullmatch(r':[0-9]{1,5}(?:\.[0-9]{1,2})?', value):
        raise RuntimeError('Abre Penguin Archivos en tu escritorio local de Xfce.')
    return ('unix/' + value).encode('ascii')


def _geometry(sw, sh):
    w = min(930, max(340, sw - 36))
    h = min(1100 if sh > sw else 690, max(320, sh - 116))
    return max(0, (sw - w) // 2), max(0, (sh - h) // 2), w, h


def _paste_string(raw):
    if not raw or len(raw) > 800:
        return ''
    try:
        text = raw.decode('utf-8')
    except UnicodeError:
        return ''
    if len(text) > 200:
        return ''
    return ''.join(ch if ch.isprintable() else ' ' for ch in text)


def _key(x, ic, event):
    buf, sym = C.create_string_buffer(128), XID()
    if ic:
        status = I()
        n = x.Xutf8LookupString(ic, ref(event), buf, len(buf), ref(sym), ref(status))
        if status.value not in (2, 3, 4):
            return None
        text = buf.raw[:n].decode('utf-8', 'ignore') if 0 < n <= len(buf) else ''
    else:
        n = x.XLookupString(ref(event), buf, len(buf), ref(sym), None)
        text = buf.raw[:n].decode('latin-1') if 0 < n <= len(buf) else ''
    name = (x.XKeysymToString(sym) or b'').decode('ascii', 'ignore')
    ctrl, shift = bool(event.state & 4), bool(event.state & 1)
    if ctrl or event.state & (8 | 64) or not text.isprintable():
        text = ''
    return name, text, ctrl, shift


class _Surface:
    """Keep one back buffer. A plain Expose can reuse the previous frame."""

    def __init__(self, c, display, window, visual, w, h):
        self.c, self.w, self.h = c, w, h
        self.front = c.cairo_xlib_surface_create(display, window, visual, w, h)
        self.back = None

    def resize(self, w, h):
        if (w, h) == (self.w, self.h) or w <= 0 or h <= 0:
            return False
        self.w, self.h = w, h
        if self.back:
            self.c.cairo_surface_destroy(self.back)
            self.back = None
        self.c.cairo_xlib_surface_set_size(self.front, w, h)
        return True

    def paint(self, app, dirty):
        c = self.c
        if not self.front or c.cairo_surface_status(self.front):
            raise RuntimeError('No se pudo dibujar la ventana.')
        if not self.back and self.w * self.h <= 6_000_000:
            # CAIRO_CONTENT_COLOR. Avoid allocating a large second surface on 4K.
            self.back = c.cairo_surface_create_similar(self.front, 0x1000, self.w, self.h)
            if self.back and c.cairo_surface_status(self.back):
                c.cairo_surface_destroy(self.back)
                self.back = None
            dirty = True
        if dirty or not self.back:
            cr = c.cairo_create(self.back or self.front)
            try:
                app.draw(cr, self.w, self.h)
                if c.cairo_status(cr):
                    raise RuntimeError('Error de dibujo en el escritorio.')
            finally:
                c.cairo_destroy(cr)
        if self.back:
            cr = c.cairo_create(self.front)
            try:
                c.cairo_set_source_surface(cr, self.back, 0., 0.)
                c.cairo_paint(cr)
            finally:
                c.cairo_destroy(cr)
        c.cairo_surface_flush(self.front)

    def close(self):
        for surface in (self.back, self.front):
            if surface:
                self.c.cairo_surface_destroy(surface)
        self.front = self.back = None


class _Window:
    def __init__(self, app, x, c, display):
        self.app, self.x, self.c, self.d = app, x, c, display
        self.ic = self.im = self.surface = None
        self.root = self.screen = None
        self.pending = None
        self.cover_key = self.cover_release = None
        self.dirty = True
        self.exposed = False
        self.visible = False

    def _atom(self, name):
        return self.x.XInternAtom(self.d, name, 0)

    def setup(self):
        x, d = self.x, self.d
        s = x.XDefaultScreen(d)
        self.screen = x.XDisplayWidth(d, s), x.XDisplayHeight(d, s)
        self.root = x.XRootWindow(d, s)
        x.XSelectInput(d, self.root, 131072)  # StructureNotify, for rotation in Xvnc
        left, top, w, h = _geometry(*self.screen)
        self.win = win = x.XCreateSimpleWindow(d, self.root, left, top, w, h, 0, 0, 0x101827)
        if not win:
            raise RuntimeError('No se pudo crear la ventana de Xfce.')
        hints = _Hints(4 | 8 | 16, left, top, w, h, 340, 320)
        x.XSetWMNormalHints(d, win, ref(hints))
        x.XSetClassHint(d, win, ref(_Class(b'ps-archivos', b'PenguinArchivos')))
        self.protocols = self._atom(b'WM_PROTOCOLS')
        self.delete = self._atom(b'WM_DELETE_WINDOW')
        x.XSetWMProtocols(d, win, ref(XID(self.delete)), 1)
        self.clipboard = self._atom(b'CLIPBOARD')
        self.utf8 = self._atom(b'UTF8_STRING')
        self.clipprop = self._atom(b'_PENGUIN_ARCHIVOS_PASTE')
        title = 'Penguin · Archivos'
        x.XStoreName(d, win, title.encode('latin-1'))
        t = title.encode()
        x.XChangeProperty(d, win, self._atom(b'_NET_WM_NAME'), self.utf8, 8, 0, t, len(t))
        # Local compose sequences without a connection to an external input server.
        x.XSetLocaleModifiers(b'@im=none')
        self.im = x.XOpenIM(d, None, None, None)
        if self.im:
            self.ic = x.XCreateIC(self.im, S(b'inputStyle'), XID(0x408),
                                  S(b'clientWindow'), XID(win), S(b'focusWindow'), XID(win), P())
        # Key press/release, buttons, pointer motion, exposures, structure and focus.
        x.XSelectInput(d, win, 1 | 2 | 4 | 8 | 64 | 32768 | 131072 | 2097152)
        self.surface = _Surface(self.c, d, win, x.XDefaultVisual(d, s), w, h)
        x.XMapWindow(d, win)
        x.XFlush(d)

    def selection(self, e):
        if not self.pending or e.time != self.pending[0] or e.selection != self.clipboard or e.target != self.utf8:
            return
        deadline = self.pending[1]
        self.pending = None
        if e.property != self.clipprop or time.monotonic() > deadline:
            return
        data, kind, fmt, n, remaining = P(), XID(), I(), XID(), XID()
        try:
            result = self.x.XGetWindowProperty(self.d, self.win, self.clipprop, 0, 200, 1, self.utf8,
                                               ref(kind), ref(fmt), ref(n), ref(remaining), ref(data))
            if (not result and kind.value == self.utf8 and fmt.value == 8 and
                    remaining.value == 0 and data and 0 < n.value <= 800):
                text = _paste_string(C.string_at(data, n.value))
                if text:
                    self.app.paste(text)
        finally:
            if data:
                self.x.XFree(data)
            self.x.XDeleteProperty(self.d, self.win, self.clipprop)

    def handle(self, e):
        tag = e.base.type
        if tag == 22 and e.base.window == self.root and e.size.target == self.root and not e.base.sent:
            size = e.size.width, e.size.height
            if min(size) > 0 and size != self.screen:
                previous = _geometry(*self.screen)[2:]
                self.screen = size
                current = self.surface.w, self.surface.h
                # Preserve a user's smaller custom window. Adapt the default
                # window or a window that no longer fits after a rotation.
                if current == previous or current[0] > size[0] - 8 or current[1] > size[1] - 80:
                    self.x.XMoveResizeWindow(self.d, self.win, *_geometry(*size))
                    self.x.XFlush(self.d)
            return True
        if e.base.window != self.win:
            return True
        if tag == 17:  # DestroyNotify
            return False
        if tag == 33:  # ClientMessage
            return not (e.client.message_type == self.protocols and e.client.format == 32
                        and e.client.data[0] == self.delete)
        if tag == 22 and e.size.target == self.win:
            if self.surface.resize(e.size.width, e.size.height):
                self.dirty = True
        elif tag in (12, 19):  # Expose or MapNotify
            self.visible = self.exposed = True
        elif tag == 18:  # UnmapNotify
            self.visible = False
        elif tag == 9 and self.ic:
            self.x.XSetICFocus(self.ic)
        elif tag == 10:
            self.pending = None
            self.cover_key = self.cover_release = None
            if self.ic:
                self.x.XUnsetICFocus(self.ic)
        elif tag == 3 and e.input.code == self.cover_key:
            self.cover_release = e.input.time
        elif tag == 2:
            self.pending = None
            info = _key(self.x, self.ic, e.input)
            if info:
                name, text, ctrl, shift = info
                if name == "F8":
                    # X11 repeats either omit KeyRelease or use an immediate
                    # release/press pair with matching server timestamps.
                    repeat = self.cover_key == e.input.code and self.cover_release in (None, e.input.time)
                    self.cover_key, self.cover_release = e.input.code, None
                    if repeat:
                        return True
                if ctrl and name.lower() == 'v' and callable(getattr(self.app, 'paste', None)):
                    if not e.base.sent and self.app.can_paste():
                        stamp = e.input.time
                        self.pending = (stamp, time.monotonic() + 1.5)
                        self.x.XDeleteProperty(self.d, self.win, self.clipprop)
                        self.x.XConvertSelection(self.d, self.clipboard, self.utf8, self.clipprop, self.win, stamp)
                else:
                    self.app.key(name, text, ctrl, shift)
        elif tag == 31:  # SelectionNotify
            self.selection(e.selection)
        elif tag in (4, 5, 6):
            if tag == 4:
                self.pending = None
                op = {1:'down', 3:'right', 4:'wheel_up', 5:'wheel_down'}.get(e.input.code)
            elif tag == 6:
                op = 'move'
            else:
                op = 'up' if e.input.code == 1 else None
            if op:
                self.app.pointer(op, e.input.x, e.input.y)
        return True

    def loop(self):
        event, x, d = _Event(), self.x, self.d
        poll = select.poll()
        poll.register(x.XConnectionNumber(d), select.POLLIN)
        while not self.app.closed:
            # Bound a burst of motion events to leave time for worker results.
            for _ in range(64):
                if not x.XPending(d):
                    break
                x.XNextEvent(d, ref(event))
                if x.XFilterEvent(ref(event), 0):
                    continue
                if not self.handle(event) or self.app.closed:
                    return
            self.dirty = self.app.tick() or self.dirty
            if self.app.closed:
                return
            if self.visible and (self.dirty or self.exposed):
                self.surface.paint(self.app, self.dirty)
                x.XFlush(d)
                self.dirty = self.exposed = False
            if not x.XPending(d):
                # No periodic wakeups while the window has nothing to do.
                for _, flags in poll.poll(self.app.wait_ms()):
                    if flags & (select.POLLERR | select.POLLHUP | select.POLLNVAL):
                        raise RuntimeError('La sesión de escritorio ha terminado.')

    def close(self):
        if self.surface:
            self.surface.close()
        if self.ic:
            self.x.XDestroyIC(self.ic)
        if self.im:
            self.x.XCloseIM(self.im)
        # XCloseDisplay releases the connection's windows, including our toplevel.
        self.x.XCloseDisplay(self.d)


def run(app):
    """Call app.tick() on idle and input; app.close() runs on every exit path."""
    window = None
    try:
        target = _display(os.environ.get('DISPLAY', ''))
        try:
            locale.setlocale(locale.LC_CTYPE, '')
        except locale.Error:
            locale.setlocale(locale.LC_CTYPE, 'C.UTF-8')
        x, c = _libraries()
        display = x.XOpenDisplay(target)
        if not display:
            raise RuntimeError('No se pudo conectar al escritorio local de Xfce.')
        window = _Window(app, x, c, display)
        window.setup()
        window.loop()
    finally:
        try:
            app.close()
        finally:
            if window is not None:
                window.close()

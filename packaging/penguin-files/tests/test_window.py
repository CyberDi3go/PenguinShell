# SPDX-License-Identifier: GPL-3.0-or-later
"""Headless tests. No X server, clipboard, keyboard or X authority is touched."""
import ctypes as C
import os
import unittest
from unittest.mock import Mock, patch

import window as w


def event(kind, target=12):
    ev = w._Event()
    ev.base.type = kind
    ev.base.window = target
    return ev


def press(code, x=31, y=27, tag=4):
    ev = event(tag)
    ev.input.code, ev.input.x, ev.input.y = code, x, y
    return ev


class WindowTests(unittest.TestCase):
    def setUp(self):
        self.x, self.app = Mock(), Mock()
        self.win = w._Window(self.app, self.x, Mock(), 1)
        self.win.win = 12
        self.win.protocols, self.win.delete = 23, 24
        self.win.clipboard, self.win.utf8, self.win.clipprop = 30, 31, 32
        self.win.surface = Mock()

    def test_lp64_native_xlib_layouts(self):
        self.assertEqual(C.sizeof(w._Event), 192)
        self.assertEqual(C.sizeof(w._Input), 96)
        self.assertEqual(C.sizeof(w._Configure), 88)
        self.assertEqual(C.sizeof(w._Client), 96)
        self.assertEqual(C.sizeof(w._Selection), 72)
        self.assertEqual(C.sizeof(w._Hints), 80)
        self.assertEqual(w._Base.window.offset, 32)
        self.assertEqual(w._Input.x.offset, 64)
        self.assertEqual(w._Input.code.offset, 84)
        self.assertEqual(w._Configure.width.offset, 56)
        self.assertEqual(w._Client.data.offset, 56)
        self.assertEqual(w._Selection.property.offset, 56)
        self.assertEqual(w._Hints.min_w.offset, 24)

    def test_display_allows_only_unix_without_a_hostname(self):
        self.assertEqual(w._display(':27'), b'unix/:27')
        self.assertEqual(w._display(':105.0'), b'unix/:105.0')
        for bad in ('', ':', 'host:1', 'localhost:0', 'tcp/:0', ' :1', ':27\n', ':0 .1', ':2.0:0'):
            with self.assertRaises(RuntimeError):
                w._display(bad)
        with patch.dict(os.environ, {'DISPLAY':'not-local:0'}), patch.object(w, '_libraries') as libraries:
            with self.assertRaises(RuntimeError):
                w.run(self.app)
            libraries.assert_not_called()
            self.app.close.assert_called_once()

    def test_display_not_ready_releases_application(self):
        self.x.XOpenDisplay.return_value = None
        with patch.dict(os.environ, {'DISPLAY':':27'}), patch.object(w, '_libraries', return_value=(self.x, None)):
            with self.assertRaises(RuntimeError):
                w.run(self.app)
        self.x.XOpenDisplay.assert_called_once_with(b'unix/:27')
        self.app.close.assert_called_once()

    def test_geometry_avoids_edges_except_at_minimum_size(self):
        self.assertEqual(w._geometry(1920, 1080), (495, 195, 930, 690))
        self.assertEqual(w._geometry(768, 1152), (18, 58, 732, 1036))
        self.assertEqual(w._geometry(768, 1600), (18, 250, 732, 1100))
        self.assertEqual(w._geometry(340, 320), (0, 0, 340, 320))
        for sw, sh in [(768,1152), (450,800), (1280,720), (430,380)]:
            x,y,width,height = w._geometry(sw, sh)
            self.assertTrue(width >= 340 and height >= 320)
            self.assertLessEqual(x + width, sw)
            self.assertLessEqual(y + height, sh)

    def test_pointer_and_scroll_do_not_trigger_spurious_releases(self):
        for event_type, button, action in ((4,1,'down'), (6,0,'move'), (5,1,'up'),
                                             (4,3,'right'), (4,4,'wheel_up'), (4,5,'wheel_down')):
            self.win.handle(press(button, -10, 455, event_type))
            self.app.pointer.assert_called_once_with(action, -10, 455)
            self.app.pointer.reset_mock()
        for button in (2,3,4,5):
            self.win.handle(press(button, tag=5))
        self.app.pointer.assert_not_called()

    def test_delete_requires_protocol_matching_the_current_window(self):
        ev = event(33)
        ev.client.format, ev.client.data[0] = 32, self.win.delete
        self.assertTrue(self.win.handle(ev))
        ev.client.message_type = self.win.protocols
        ev.base.window = 99
        self.assertTrue(self.win.handle(ev))
        ev.base.window = self.win.win
        self.assertFalse(self.win.handle(ev))
        self.assertFalse(self.win.handle(event(17)))

    def test_map_resize_unmap(self):
        self.win.handle(event(19))
        self.assertTrue(self.win.visible)
        self.win.dirty = False
        ev = event(22)
        ev.size.width, ev.size.height, ev.size.target = 1070, 615, self.win.win
        self.win.handle(ev)
        self.assertTrue(self.win.dirty)
        self.win.surface.resize.assert_called_once_with(1070, 615)
        self.win.handle(event(18))
        self.assertFalse(self.win.visible)

    def test_rotation_resizes_default_once_and_preserves_a_small_window(self):
        self.win.root = 13
        self.win.screen = 768, 1152
        self.win.surface.w, self.win.surface.h = 732, 1036
        e = event(22, 13)
        e.size.target, e.size.width, e.size.height = 13, 1152, 768
        self.win.handle(e)
        self.win.handle(e)
        self.x.XMoveResizeWindow.assert_called_once_with(1, 12, *w._geometry(1152, 768))
        self.win.surface.w, self.win.surface.h = 400, 490
        e.size.width, e.size.height = 768, 1152
        self.win.handle(e)
        self.assertEqual(self.x.XMoveResizeWindow.call_count, 1)

    def test_composed_input_and_ctrl_shortcuts(self):
        raw = 'ñ'.encode()
        def lookup(ic, key, buf, size, sym, status):
            C.memmove(buf, raw, len(raw))
            C.cast(sym, C.POINTER(w.XID))[0] = 0xf1
            C.cast(status, C.POINTER(w.I))[0] = 4
            return len(raw)
        self.x.Xutf8LookupString.side_effect = lookup
        self.x.XKeysymToString.return_value = b'ntilde'
        self.win.ic = 81
        self.win.handle(event(2))
        self.app.key.assert_called_once_with('ntilde', 'ñ', False, False)
        self.x.XKeysymToString.return_value = b'f'
        e = event(2)
        e.input.state = 4
        self.win.handle(e)
        self.app.key.assert_called_with('f', '', True, False)

    def test_no_paste_without_explicit_ctrl_v_and_matching_reply(self):
        self.win.handle(event(31))
        self.app.paste.assert_not_called()
        key = event(2)
        key.input.time = 144
        with patch.object(w, '_key', return_value=('v','',True,False)):
            key.base.sent = 1
            self.win.handle(key)
            self.x.XConvertSelection.assert_not_called()
            key.base.sent = 0
            self.win.handle(key)
            self.x.XConvertSelection.assert_called_once_with(1, 30, 31, 32, 12, 144)
        reply = event(31)
        reply.selection.selection = 30
        reply.selection.target = 31
        reply.selection.property = 32
        reply.selection.time = 199
        self.win.handle(reply)
        self.x.XGetWindowProperty.assert_not_called()
        self.win.handle(event(10))  # user changed focus
        reply.selection.time = 144
        self.win.handle(reply)
        self.x.XGetWindowProperty.assert_not_called()

    def test_paste_is_a_single_bounded_non_executable_string(self):
        self.assertEqual(w._paste_string('uno\r\ndos\tá'.encode()), 'uno  dos á')
        self.assertEqual(w._paste_string('á'.encode()*200), 'á'*200)
        for raw in (b'a'*201, b'a'*805, b'\xff', b''):
            self.assertEqual(w._paste_string(raw), '')
        self.assertEqual(w._paste_string('a\u202eb\x1b'.encode()), 'a b ')

    def test_completed_paste_is_consumed_once_and_the_buffer_freed(self):
        ev = event(31)
        ev.selection.selection = 30
        ev.selection.target = 31
        ev.selection.property = 32
        ev.selection.time = 144
        buf = C.create_string_buffer('ori\ngen'.encode())
        def property_data(d, win, atom, offset, limit, delete, utf8, kind, fmt, n, remaining, data):
            self.assertEqual((win, atom, offset, limit, delete, utf8), (12, 32, 0, 200, 1, 31))
            C.cast(kind, C.POINTER(w.XID))[0] = 31
            C.cast(fmt, C.POINTER(w.I))[0] = 8
            C.cast(n, C.POINTER(w.XID))[0] = len(buf.value)
            C.cast(remaining, C.POINTER(w.XID))[0] = 0
            C.cast(data, C.POINTER(w.P))[0] = C.addressof(buf)
            return 0
        self.x.XGetWindowProperty.side_effect = property_data
        self.win.pending = 144, w.time.monotonic() + 1
        self.win.handle(ev)
        self.win.handle(ev)
        self.x.XFree.assert_called_once()
        self.app.paste.assert_called_once_with('ori gen')
        self.app.key.assert_not_called()

    def test_tick_trigger_is_consumed_once_before_the_draw(self):
        self.app.closed = False
        self.app.tick.side_effect = [True, False]
        self.app.wait_ms.return_value = 90
        self.win.visible = True
        self.win.dirty = False
        self.x.XPending.side_effect = [0, 0, 0, 0]
        poll = Mock()
        def stop(delay):
            if poll.poll.call_count == 2:
                self.app.closed = True
            self.assertLessEqual(delay, 180)
            return []
        poll.poll.side_effect = stop
        with patch.object(w.select, 'poll', return_value=poll):
            self.win.loop()
        self.win.surface.paint.assert_called_once_with(self.app, True)
        self.assertEqual(self.app.tick.call_count, 2)

    def test_cairo_offscreen_back_buffer_expose_resize_and_cleanup(self):
        # Exercise the actual cairo_t paint path with only the X destination
        # replaced by a Cairo image. No XOpenDisplay or Xlib surface is used.
        x, c = w._libraries()
        self.assertIs(x.XOpenDisplay.restype, C.c_void_p)
        self.assertIs(x.XKeysymToString.restype, C.c_char_p)
        c.cairo_image_surface_create.restype = C.c_void_p
        c.cairo_image_surface_create.argtypes = [C.c_int]*3
        target = c.cairo_image_surface_create(1, 460, 360)
        try:
            with patch.object(c, 'cairo_xlib_surface_create', return_value=target), \
                 patch.object(c, 'cairo_xlib_surface_set_size') as resize:
                surface = w._Surface(c, None, 1, None, 460, 360)
                try:
                    surface.paint(self.app, True)
                    surface.paint(self.app, False)
                    self.assertEqual(self.app.draw.call_count, 1)
                    self.assertFalse(surface.resize(460,360))
                    self.assertTrue(surface.resize(350,330))
                    resize.assert_called_once_with(target,350,330)
                    surface.paint(self.app, True)
                    self.assertEqual(self.app.draw.call_count, 2)
                    self.assertEqual(self.app.draw.call_args.args[1:], (350,330))
                    self.assertEqual(c.cairo_surface_status(target), 0)
                finally:
                    surface.close()
                    target = None
        finally:
            if target:
                c.cairo_surface_destroy(target)


if __name__ == '__main__':
    unittest.main()

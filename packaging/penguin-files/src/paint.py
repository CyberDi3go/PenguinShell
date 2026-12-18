# SPDX-License-Identifier: GPL-3.0-or-later
"""Cairo and Pango text rendering on the existing Xfce display."""
from ctypes import CDLL, c_void_p as P, c_int as I, c_char_p as S, c_double as D, byref
import math

cairo = CDLL("libcairo.so.2")
pango = CDLL("libpango-1.0.so.0")
pc = CDLL("libpangocairo-1.0.so.0")
obj = CDLL("libgobject-2.0.so.0")


def fn(lib, name, returns, *args):
    f = getattr(lib, name)
    f.restype, f.argtypes = returns, args
    return f


rgb = fn(cairo, "cairo_set_source_rgb", None, P, D, D, D)
rect = fn(cairo, "cairo_rectangle", None, P, D, D, D, D)
arc = fn(cairo, "cairo_arc", None, P, D, D, D, D, D)
start = fn(cairo, "cairo_new_path", None, P)
end = fn(cairo, "cairo_close_path", None, P)
fill = fn(cairo, "cairo_fill", None, P)
stroke = fn(cairo, "cairo_stroke", None, P)
line_width = fn(cairo, "cairo_set_line_width", None, P, D)
cap = fn(cairo, "cairo_set_line_cap", None, P, I)
join = fn(cairo, "cairo_set_line_join", None, P, I)
move = fn(cairo, "cairo_move_to", None, P, D, D)
line = fn(cairo, "cairo_line_to", None, P, D, D)
save = fn(cairo, "cairo_save", None, P)
restore = fn(cairo, "cairo_restore", None, P)
clip = fn(cairo, "cairo_clip", None, P)
scale = fn(cairo, "cairo_scale", None, P, D, D)
create_layout = fn(pc, "pango_cairo_create_layout", P, P)
show = fn(pc, "pango_cairo_show_layout", None, P, P)
unref = fn(obj, "g_object_unref", None, P)
font = fn(pango, "pango_font_description_new", P)
family = fn(pango, "pango_font_description_set_family", None, P, S)
size = fn(pango, "pango_font_description_set_absolute_size", None, P, D)
weight = fn(pango, "pango_font_description_set_weight", None, P, I)
free = fn(pango, "pango_font_description_free", None, P)
layout_font = fn(pango, "pango_layout_set_font_description", None, P, P)
layout_width = fn(pango, "pango_layout_set_width", None, P, I)
layout_ellipsize = fn(pango, "pango_layout_set_ellipsize", None, P, I)
layout_text = fn(pango, "pango_layout_set_text", None, P, S, I)
layout_single = fn(pango, "pango_layout_set_single_paragraph_mode", None, P, I)
layout_size = fn(pango, "pango_layout_get_pixel_size", None, P, P, P)
layout_auto = fn(pango, "pango_layout_set_auto_dir", None, P, I)


class Canvas:
    def __init__(self, cr, zoom=1):
        self.cr = cr
        save(cr)
        scale(cr, zoom, zoom)
        cap(cr, 1)
        join(cr, 1)
        self.layout = create_layout(cr)
        self.font = font()
        layout_single(self.layout, 1)
        layout_auto(self.layout, 0)
        self.last = None

    def close(self):
        unref(self.layout)
        free(self.font)
        restore(self.cr)

    def color(self, color):
        if self.last != color:
            rgb(self.cr, (color >> 16) / 255, ((color >> 8) & 255) / 255, (color & 255) / 255)
            self.last = color

    def box(self, x, y, w, h, color, radius=0, border=0):
        if w < 1 or h < 1:
            return
        c = self.cr
        self.color(color)
        start(c)
        r = min(radius, w/2, h/2)
        if r:
            a = math.pi/2
            for i, (cx, cy) in enumerate(((x+w-r,y+r),(x+w-r,y+h-r),(x+r,y+h-r),(x+r,y+r))):
                arc(c, cx, cy, r, (i-1)*a, i*a)
            end(c)
        else:
            rect(c, x,y,w,h)
        if border:
            line_width(c, border)
            stroke(c)
        else:
            fill(c)

    def path(self, points, color, width=2):
        c = self.cr
        self.color(color)
        start(c)
        move(c, *points[0])
        for pair in points[1:]:
            line(c, *pair)
        if width:
            line_width(c, width)
            stroke(c)
        else:
            end(c)
            fill(c)

    def ring(self, x, y, r, color, width=2, begin=0, finish=math.tau):
        self.color(color)
        start(self.cr)
        arc(self.cr, x,y,r,begin,finish)
        if width:
            line_width(self.cr, width)
            stroke(self.cr)
        else:
            fill(self.cr)

    def crop(self,x,y,w,h):
        save(self.cr)
        rect(self.cr,x,y,max(0,w),max(0,h))
        clip(self.cr)

    def uncrop(self):
        restore(self.cr)
        self.last = None

    def text(self, value, x, y, width, color, px=15, bold=False, align=0, mono=False, tail=False):
        if width < 3 or not value:
            return 0
        self.color(color)
        f,l = self.font,self.layout
        family(f, b"DejaVu Sans Mono" if mono else b"Cantarell, DejaVu Sans")
        size(f, px * 1024)
        weight(f, 700 if bold else 400)
        layout_font(l,f)
        layout_width(l, int(width*1024))
        layout_ellipsize(l, 1 if tail else 3)
        layout_text(l, value.encode("utf-8","replace"), -1)
        w,h = I(),I()
        layout_size(l,byref(w),byref(h))
        move(self.cr, round(x+(width-w.value)*align),round(y-h.value/2))
        show(self.cr,l)
        return w.value

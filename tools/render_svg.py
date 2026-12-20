#!/usr/bin/env python3
"""usage: render_svg.py in.svg size out.png [size out.png ...]  (librsvg through GObject)"""
import sys

import cairo
import gi

gi.require_version("Rsvg", "2.0")
from gi.repository import Rsvg

handle = Rsvg.Handle.new_from_file(sys.argv[1])
for size, out in zip(sys.argv[2::2], sys.argv[3::2]):
    size = int(size)
    surface = cairo.ImageSurface(cairo.FORMAT_ARGB32, size, size)
    viewport = Rsvg.Rectangle()
    viewport.x, viewport.y, viewport.width, viewport.height = 0, 0, size, size
    handle.render_document(cairo.Context(surface), viewport)
    surface.write_to_png(out)

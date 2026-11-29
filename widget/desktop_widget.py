#!/usr/bin/env python3
"""GTK4 Layer Shell host for the Java-rendered Photo Carousel."""

from pathlib import Path
import os
import sys
from ctypes import CDLL

# gtk4-layer-shell must be loaded before GTK initializes Wayland.
CDLL("libgtk4-layer-shell.so")

import gi
gi.require_version("Gtk", "4.0")
gi.require_version("Gtk4LayerShell", "1.0")
from gi.repository import Gtk, GLib, Gdk
from gi.repository import Gtk4LayerShell as LayerShell

PROJECT_DIR = Path(__file__).resolve().parent.parent
IMAGE_FILE = Path(os.environ.get(
    "CAROUSEL_IMAGE",
    PROJECT_DIR / "runtime" / "carousel.png"
))
WIDGET_WIDTH = 360 + 2 * 12  # Java Polaroid width
WIDGET_HEIGHT = 260 + 12 + 34
RIGHT_MARGIN = int(os.environ.get("CAROUSEL_MARGIN_RIGHT", "40"))
BOTTOM_MARGIN = int(os.environ.get("CAROUSEL_MARGIN_BOTTOM", "40"))


class CarouselWindow(Gtk.ApplicationWindow):
    def __init__(self, application):
        super().__init__(application=application)
        self.set_title("Photo Carousel Desktop Widget")
        self.set_decorated(False)
        self.set_resizable(False)
        self.set_default_size(WIDGET_WIDTH, WIDGET_HEIGHT)
        self.set_size_request(WIDGET_WIDTH, WIDGET_HEIGHT)

        # Register this GTK window as a Wayland layer-shell surface before mapping.
        LayerShell.init_for_window(self)
        LayerShell.set_namespace(self, "photo-carousel")
        LayerShell.set_layer(self, LayerShell.Layer.BACKGROUND)
        LayerShell.set_anchor(self, LayerShell.Edge.RIGHT, True)
        LayerShell.set_anchor(self, LayerShell.Edge.BOTTOM, True)
        LayerShell.set_margin(self, LayerShell.Edge.RIGHT, RIGHT_MARGIN)
        LayerShell.set_margin(self, LayerShell.Edge.BOTTOM, BOTTOM_MARGIN)
        LayerShell.set_exclusive_zone(self, -1)
        LayerShell.set_keyboard_mode(self, LayerShell.KeyboardMode.NONE)

        self.picture = Gtk.Picture()
        self.picture.set_content_fit(Gtk.ContentFit.CONTAIN)
        self.picture.set_can_shrink(False)
        self.picture.set_size_request(WIDGET_WIDTH, WIDGET_HEIGHT)
        self.picture.add_css_class("carousel-picture")
        self.set_child(self.picture)

        self.set_css_classes(["carousel-window"])
        self.last_mtime_ns = None
        self.refresh_image()
        GLib.timeout_add(500, self.refresh_image)

    def refresh_image(self):
        try:
            stat = IMAGE_FILE.stat()
            if stat.st_size > 0 and stat.st_mtime_ns != self.last_mtime_ns:
                texture = Gdk.Texture.new_from_filename(str(IMAGE_FILE))
                self.picture.set_paintable(texture)
                self.last_mtime_ns = stat.st_mtime_ns
        except FileNotFoundError:
            pass
        except Exception as error:
            print(f"Could not load {IMAGE_FILE}: {error}", file=sys.stderr)
        return GLib.SOURCE_CONTINUE


class CarouselApplication(Gtk.Application):
    def __init__(self):
        super().__init__(application_id="ie.skynet.jay13.PhotoCarousel")
        self.window = None

    def do_activate(self):
        if self.window is None:
            self.window = CarouselWindow(self)
        self.window.present()


def main():
    if os.environ.get("XDG_SESSION_TYPE") == "x11":
        print("Warning: this widget requires a Wayland session with layer-shell support.", file=sys.stderr)

    if not LayerShell.is_supported():
        print(
            "GTK Layer Shell is not available on this session/compositor. "
            "The widget cannot be placed on the desktop layer.",
            file=sys.stderr,
        )
        return 2

    app = CarouselApplication()
    return app.run(sys.argv)


if __name__ == "__main__":
    raise SystemExit(main())

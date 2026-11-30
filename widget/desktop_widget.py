#!/usr/bin/env python3
"""GTK4 Layer Shell host for the Java-rendered Photo Carousel."""

from pathlib import Path
import hashlib
import os
import sys
import time
from ctypes import CDLL

# Load GTK Layer Shell before GTK initializes Wayland.
CDLL("libgtk4-layer-shell.so")

import gi

gi.require_version("Gtk", "4.0")
gi.require_version("Gtk4LayerShell", "1.0")

from gi.repository import Gtk, GLib, Gdk
from gi.repository import Gtk4LayerShell as LayerShell


PROJECT_DIR = Path(__file__).resolve().parent.parent

IMAGE_FILE = Path(
    os.environ.get(
        "CAROUSEL_RENDER_FILE",
        PROJECT_DIR / "runtime" / "carousel.png"
    )
).expanduser().resolve()

WIDGET_WIDTH = 384
WIDGET_HEIGHT = 306

RIGHT_MARGIN = int(
    os.environ.get("CAROUSEL_MARGIN_RIGHT", "40")
)

BOTTOM_MARGIN = int(
    os.environ.get("CAROUSEL_MARGIN_BOTTOM", "40")
)

REFRESH_INTERVAL = 500


class CarouselWindow(Gtk.ApplicationWindow):

    def __init__(self, application):

        super().__init__(application=application)

        self.set_title("Photo Carousel Desktop Widget")
        self.set_decorated(False)
        self.set_resizable(False)

        self.set_default_size(
            WIDGET_WIDTH,
            WIDGET_HEIGHT
        )

        self.set_size_request(
            WIDGET_WIDTH,
            WIDGET_HEIGHT
        )

        # Configure Wayland desktop layer.
        LayerShell.init_for_window(self)

        LayerShell.set_namespace(
            self,
            "photo-carousel"
        )

        LayerShell.set_layer(
            self,
            LayerShell.Layer.BACKGROUND
        )

        LayerShell.set_anchor(
            self,
            LayerShell.Edge.RIGHT,
            True
        )

        LayerShell.set_anchor(
            self,
            LayerShell.Edge.BOTTOM,
            True
        )

        LayerShell.set_margin(
            self,
            LayerShell.Edge.RIGHT,
            RIGHT_MARGIN
        )

        LayerShell.set_margin(
            self,
            LayerShell.Edge.BOTTOM,
            BOTTOM_MARGIN
        )

        LayerShell.set_exclusive_zone(
            self,
            -1
        )

        LayerShell.set_keyboard_mode(
            self,
            LayerShell.KeyboardMode.NONE
        )

        # Photograph display.
        self.picture = Gtk.Picture()

        self.picture.set_content_fit(
            Gtk.ContentFit.CONTAIN
        )

        self.picture.set_can_shrink(True)
        self.picture.set_keep_aspect_ratio(True)

        self.picture.set_hexpand(True)
        self.picture.set_vexpand(True)

        self.picture.set_size_request(
            WIDGET_WIDTH,
            WIDGET_HEIGHT
        )

        self.set_child(self.picture)

        # Track the actual image contents, not just file metadata.
        self.last_hash = None
        self.last_error = None

        print("Photo Carousel GTK widget started.")
        print(f"Project directory: {PROJECT_DIR}")
        print(f"Image file: {IMAGE_FILE}")

        # Load the initial photograph.
        self.refresh_image()

        # Watch for Java updating the image.
        GLib.timeout_add(
            REFRESH_INTERVAL,
            self.refresh_image
        )

    def refresh_image(self):

        try:

            if not IMAGE_FILE.exists():

                if self.last_error != "missing":
                    print(
                        f"Waiting for rendered image: {IMAGE_FILE}",
                        file=sys.stderr
                    )

                    self.last_error = "missing"

                return GLib.SOURCE_CONTINUE

            # Read the actual PNG bytes.
            image_data = IMAGE_FILE.read_bytes()

            if not image_data:

                return GLib.SOURCE_CONTINUE

            # Detect changes using the actual file contents.
            image_hash = hashlib.sha256(
                image_data
            ).hexdigest()

            # Nothing changed.
            if image_hash == self.last_hash:

                return GLib.SOURCE_CONTINUE

            # Construct a completely new GTK texture.
            texture = Gdk.Texture.new_from_bytes(
                GLib.Bytes.new(image_data)
            )

            # Update the displayed photograph.
            self.picture.set_paintable(texture)

            # Remember the successfully loaded image.
            self.last_hash = image_hash
            self.last_error = None

            print(
                f"Updated widget image: {IMAGE_FILE.name} "
                f"({texture.get_width()}x{texture.get_height()})"
            )

        except Exception as error:

            error_message = str(error)

            if error_message != self.last_error:

                print(
                    f"Could not refresh widget image: {error}",
                    file=sys.stderr
                )

                self.last_error = error_message

        return GLib.SOURCE_CONTINUE

class CarouselApplication(Gtk.Application):

    def __init__(self):

        super().__init__(
            application_id="ie.skynet.jay13.PhotoCarousel"
        )

        self.window = None

    def do_activate(self):

        if self.window is None:

            self.window = CarouselWindow(self)

        self.window.present()

def main():

    print("Starting Photo Carousel Desktop Widget...")
    print(f"Using image: {IMAGE_FILE}")

    if os.environ.get("XDG_SESSION_TYPE") == "x11":

        print(
            "Warning: This widget requires Wayland.",
            file=sys.stderr
        )

    if not LayerShell.is_supported():

        print(
            "GTK Layer Shell is unavailable on this compositor.",
            file=sys.stderr
        )

        return 2

    application = CarouselApplication()

    return application.run(sys.argv)


if __name__ == "__main__":

    raise SystemExit(main())

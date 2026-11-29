# Photo Carousel — Java + GTK4 Layer Shell

Java remains responsible for finding photographs, choosing the current image,
rendering the Polaroid frame and advancing the slideshow. Python is only the
Wayland desktop-surface host.

## Run on NixOS / COSMIC

From this directory:

```bash
nix develop
./run-widget.sh
```

Put `.jpg`, `.jpeg`, `.png`, `.gif`, `.bmp` or `.wbmp` files in `images/`.
The Java renderer advances every 30 seconds.

## Important implementation notes

- The GTK host uses the Wayland layer-shell `BACKGROUND` layer, anchored to
  the bottom and right edges. It requests no keyboard focus and no exclusive
  screen space.
- Layer-shell is not a standard GTK feature: the compositor must support the
  `wlr-layer-shell` protocol. If COSMIC reports that it is unsupported, the
  host exits with a clear error rather than silently pretending to be a widget.
- `LD_LIBRARY_PATH` is set only by `run-widget.sh` for the Python/GTK process.
  It is not injected into the Java renderer, avoiding the GTK library conflict
  encountered when GTK4 paths were exported globally.
- The Java renderer writes to a temporary file and atomically replaces
  `runtime/carousel.png`, so the GTK host does not read a partially-written PNG.

## Adjusting placement

The defaults are 40 px from the right and bottom edges. Override them when
launching:

```bash
CAROUSEL_MARGIN_RIGHT=24 CAROUSEL_MARGIN_BOTTOM=32 ./run-widget.sh
```

## Files

- `src/Main.java` — Java image discovery, slideshow timer and Polaroid rendering.
- `widget/desktop_widget.py` — GTK4 Layer Shell surface and PNG refresh.
- `run-widget.sh` — starts both processes and cleans up the Java process.
- `flake.nix` — Nix development environment.

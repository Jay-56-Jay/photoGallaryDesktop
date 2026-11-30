# Photo Carousel Desktop Widget

A Java photo renderer displayed as a desktop-layer widget using GTK4 Layer Shell.
Designed for NixOS / COSMIC on Wayland.

## Photograph location

The project does **not** contain an `images/` directory and does not store source
photographs inside the project.

By default, photographs are read from:

```text
~/Desktop/PhotoCarouselImages/
```

Put your JPG, JPEG, PNG, GIF, BMP or WBMP photographs in that folder. The launcher
uses your configured Desktop location through `xdg-user-dir`, so it also works if
your Desktop directory has a different name or location.

The program scans that folder and its subfolders, and rescans every 30 seconds.
Add or remove photographs while it is running.

## Run

From the project directory:

```bash
nix develop
chmod +x run-widget.sh
./run-widget.sh
```

## Choose a different Desktop photo folder

```bash
CAROUSEL_IMAGE_DIR="$HOME/Desktop/MyPhotos" ./run-widget.sh
```

## Adjust placement

Defaults to 40 px from the right and bottom edges:

```bash
CAROUSEL_MARGIN_RIGHT=24 CAROUSEL_MARGIN_BOTTOM=32 ./run-widget.sh
```

## Project files

- `src/Main.java` — scans the Desktop photo folder, advances the slideshow and renders the Polaroid PNG.
- `widget/desktop_widget.py` — displays the rendered PNG as a GTK4 Layer Shell desktop surface.
- `run-widget.sh` — starts the renderer and desktop widget.
- `flake.nix` — Nix development environment.

`runtime/carousel.png` is generated output, not a source-photo folder.

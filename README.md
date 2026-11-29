# Photo Carousel
## Run on NixOS / COSMIC

From your IDE:

```bash
nix develop
./run-widget.sh
```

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

## Keeping it running in the background when your IDE is closed
If you want this to stay running after you close your IDE, run the following commands:
```
systemd-run --user \
  --unit=photo-carousel \
  --description="Photo Carousel Desktop Widget" \
  --working-directory="$PWD" \
  nix develop --command ./run-widget.sh
```

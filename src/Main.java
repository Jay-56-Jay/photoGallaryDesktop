
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class Main {

    // Photograph dimensions.
    private static final int IMAGE_WIDTH = 360;
    private static final int IMAGE_HEIGHT = 260;

    // Polaroid frame dimensions.
    private static final int FRAME_PADDING = 12;
    private static final int BOTTOM_PADDING = 34;

    // Change photograph every 30 seconds.
    private static final long SLIDESHOW_INTERVAL_MS = 30_000;

    // Supported photograph formats.
    private static final String[] EXTENSIONS = {
            ".jpg",
            ".jpeg",
            ".png",
            ".gif",
            ".bmp",
            ".wbmp"
    };

    private final Path imageDirectory;
    private final Path outputFile;

    /*
     * IMPORTANT:
     * This is deliberately a non-daemon thread.
     * It keeps Java running after main() finishes.
     */
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(
                        r,
                        "photo-carousel-renderer"
                );

                thread.setDaemon(false);

                return thread;
            });

    private final List<Photo> images = new ArrayList<>();

    private int currentIndex = 0;
    private volatile boolean running = true;

    private static class Photo {

        private final Path path;
        private final BufferedImage image;

        private Photo(Path path, BufferedImage image) {
            this.path = path;
            this.image = image;
        }
    }

    private Main(Path imageDirectory, Path outputFile)
            throws IOException {

        this.imageDirectory = imageDirectory
                .toAbsolutePath()
                .normalize();

        this.outputFile = outputFile
                .toAbsolutePath()
                .normalize();

        Files.createDirectories(this.imageDirectory);

        Path parent = this.outputFile.getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        reloadImages();
    }

    public static void main(String[] args) throws Exception {

        System.setProperty("java.awt.headless", "true");

        // Determine photograph directory.
        Path imageDir;

        if (args.length > 0) {

            imageDir = Path.of(args[0]);

        } else if (System.getenv("CAROUSEL_IMAGE_DIR") != null) {

            imageDir = Path.of(
                    System.getenv("CAROUSEL_IMAGE_DIR")
            );

        } else {

            imageDir = Path.of(
                    System.getProperty("user.home"),
                    "Desktop",
                    "PhotoCarouselImages"
            );
        }

        // Determine rendered image location.
        Path output;

        if (args.length > 1) {

            output = Path.of(args[1]);

        } else if (System.getenv("CAROUSEL_RENDER_FILE") != null) {

            output = Path.of(
                    System.getenv("CAROUSEL_RENDER_FILE")
            );

        } else {

            output = Path.of(
                    System.getProperty("user.dir"),
                    "runtime",
                    "carousel.png"
            );
        }

        Main carousel = new Main(imageDir, output);

        // Ensure the scheduler stops when Java shuts down.
        Runtime.getRuntime().addShutdownHook(
                new Thread(carousel::stop)
        );

        System.out.println();
        System.out.println("======================================");
        System.out.println(" Photo Carousel Renderer");
        System.out.println("======================================");
        System.out.println("Photograph directory: " + carousel.imageDirectory);
        System.out.println("Output image:         " + carousel.outputFile);
        System.out.println("Slideshow interval:   "
                + SLIDESHOW_INTERVAL_MS / 1000 + " seconds");
        System.out.println("Loaded photographs:   " + carousel.images.size());
        System.out.println("======================================");
        System.out.println();

        // Render the first photograph immediately.
        carousel.renderCurrent();

        // Start the slideshow.
        carousel.scheduler.scheduleAtFixedRate(
                carousel::advanceAndRenderSafely,
                SLIDESHOW_INTERVAL_MS,
                SLIDESHOW_INTERVAL_MS,
                TimeUnit.MILLISECONDS
        );

        System.out.println("Slideshow scheduler started.");
        System.out.println("Java renderer is running in the background.");
        System.out.println("Press Ctrl+C to stop.");
    }

    /*
     * Reload photographs from the image directory.
     * Newly added and removed photographs are detected.
     */
    private synchronized void reloadImages() {

        Path previousImage = images.isEmpty()
                ? null
                : images.get(currentIndex).path;

        List<Photo> loaded = new ArrayList<>();

        try (var files = Files.walk(imageDirectory)) {

            List<Path> paths = files
                    .filter(Files::isRegularFile)
                    .filter(this::isSupportedImage)
                    .sorted(Comparator.comparing(
                            path -> path.toString().toLowerCase(Locale.ROOT)
                    ))
                    .toList();

            for (Path path : paths) {

                try {

                    BufferedImage image = ImageIO.read(path.toFile());

                    if (image != null) {

                        loaded.add(new Photo(path, image));

                        System.out.println(
                                "Loaded: " + path.getFileName()
                                        + " (" + image.getWidth()
                                        + "x" + image.getHeight() + ")"
                        );

                    } else {

                        System.err.println(
                                "Unsupported image format: " + path
                        );
                    }

                } catch (IOException | RuntimeException exception) {

                    System.err.println(
                            "Failed to load " + path + ": "
                                    + exception.getMessage()
                    );
                }
            }

        } catch (IOException exception) {

            System.err.println(
                    "Could not scan image directory: "
                            + exception.getMessage()
            );
        }

        images.clear();
        images.addAll(loaded);

        if (images.isEmpty()) {

            currentIndex = 0;

            System.err.println(
                    "No readable photographs found in: "
                            + imageDirectory
            );

            return;
        }

        // Preserve the currently displayed photograph if possible.
        currentIndex = 0;

        if (previousImage != null) {

            for (int i = 0; i < images.size(); i++) {

                if (images.get(i).path.equals(previousImage)) {

                    currentIndex = i;
                    break;
                }
            }
        }

        System.out.println(
                "Successfully loaded " + images.size()
                        + " photograph(s)."
        );
    }

    private boolean isSupportedImage(Path path) {

        String name = path.getFileName()
                .toString()
                .toLowerCase(Locale.ROOT);

        return Arrays.stream(EXTENSIONS)
                .anyMatch(name::endsWith);
    }

    /*
     * Called automatically every slideshow interval.
     */
    private void advanceAndRenderSafely() {

        if (!running) {
            return;
        }

        try {

            advanceAndRender();

        } catch (Exception exception) {

            // Prevent one failed render from stopping the scheduler.
            System.err.println(
                    "Slideshow update failed: "
                            + exception.getMessage()
            );

            exception.printStackTrace();
        }
    }

    private synchronized void advanceAndRender() {

        if (!running) {
            return;
        }

        // Detect added or removed photographs.
        reloadImages();

        if (images.isEmpty()) {

            renderCurrent();
            return;
        }

        // Move to the next photograph.
        currentIndex = (currentIndex + 1) % images.size();

        System.out.println();
        System.out.println(
                "Advancing to photograph "
                        + (currentIndex + 1)
                        + " of "
                        + images.size()
        );

        renderCurrent();
    }

    private synchronized void renderCurrent() {

        int width = IMAGE_WIDTH + FRAME_PADDING * 2;

        int height = IMAGE_HEIGHT
                + FRAME_PADDING
                + BOTTOM_PADDING;

        BufferedImage canvas = new BufferedImage(
                width,
                height,
                BufferedImage.TYPE_INT_ARGB
        );

        Graphics2D g = canvas.createGraphics();

        try {

            g.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON
            );

            g.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC
            );

            g.setRenderingHint(
                    RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY
            );

            // White Polaroid background.
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);

            int x = FRAME_PADDING;
            int y = FRAME_PADDING;

            // Photograph background.
            g.setColor(new Color(238, 238, 238));

            g.fillRect(
                    x,
                    y,
                    IMAGE_WIDTH,
                    IMAGE_HEIGHT
            );

            if (!images.isEmpty()) {

                Photo photo = images.get(currentIndex);

                BufferedImage image = photo.image;

                // Scale without cropping.
                double scale = Math.min(
                        (double) IMAGE_WIDTH / image.getWidth(),
                        (double) IMAGE_HEIGHT / image.getHeight()
                );

                int scaledWidth = Math.max(
                        1,
                        (int) Math.round(image.getWidth() * scale)
                );

                int scaledHeight = Math.max(
                        1,
                        (int) Math.round(image.getHeight() * scale)
                );

                int drawX = x + (IMAGE_WIDTH - scaledWidth) / 2;

                int drawY = y + (IMAGE_HEIGHT - scaledHeight) / 2;

                g.drawImage(
                        image,
                        drawX,
                        drawY,
                        scaledWidth,
                        scaledHeight,
                        null
                );

                System.out.println(
                        "Now showing: " + photo.path.getFileName()
                );

            } else {

                g.setColor(new Color(65, 65, 65));

                String message = "No photographs found";

                FontMetrics metrics = g.getFontMetrics();

                g.drawString(
                        message,
                        (width - metrics.stringWidth(message)) / 2,
                        y + IMAGE_HEIGHT / 2
                );
            }

        } finally {

            g.dispose();
        }

        // Save the completed image.
        saveImage(canvas);
    }

    private void saveImage(BufferedImage canvas) {

        Path temporary = outputFile.resolveSibling(
                outputFile.getFileName() + ".tmp"
        );

        try {

            try (OutputStream stream = Files.newOutputStream(
                    temporary,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE
            )) {

                boolean written = ImageIO.write(
                        canvas,
                        "png",
                        stream
                );

                if (!written) {

                    throw new IOException(
                            "No PNG image writer is available."
                    );
                }
            }

            try {

                Files.move(
                        temporary,
                        outputFile,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                );

            } catch (AtomicMoveNotSupportedException exception) {

                Files.move(
                        temporary,
                        outputFile,
                        StandardCopyOption.REPLACE_EXISTING
                );
            }

            System.out.println(
                    "Successfully rendered: " + outputFile
            );

        } catch (IOException exception) {

            System.err.println(
                    "Could not save carousel image: "
                            + exception.getMessage()
            );

            try {
                Files.deleteIfExists(temporary);
            } catch (IOException ignored) {
                // Nothing else to do.
            }
        }
    }

    private void stop() {

        if (!running) {
            return;
        }

        running = false;

        System.out.println();
        System.out.println("Stopping Photo Carousel Renderer...");

        scheduler.shutdownNow();
    }
}

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;

public class Main {

    private static final int IMAGE_WIDTH = 360;
    private static final int IMAGE_HEIGHT = 260;
    private static final int FRAME_PADDING = 12;
    private static final int BOTTOM_PADDING = 34;

    private static final long SLIDESHOW_INTERVAL_MS = 30_000;

    private final Path imageDirectory;
    private final Path outputFile;

    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "photo-carousel-renderer");
                thread.setDaemon(true);
                return thread;
            });

    private List<Photo> images = new ArrayList<>();
    private int currentIndex = 0;

    private static class Photo {
        final Path path;
        final BufferedImage image;

        Photo(Path path, BufferedImage image) {
            this.path = path;
            this.image = image;
        }
    }

    private Main(Path imageDirectory, Path outputFile) throws IOException {

        this.imageDirectory = imageDirectory.toAbsolutePath().normalize();
        this.outputFile = outputFile.toAbsolutePath().normalize();

        Files.createDirectories(this.imageDirectory);

        Path parent = this.outputFile.getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        reloadImages();
    }

    public static void main(String[] args) throws Exception {

        System.setProperty("java.awt.headless", "true");

        Path imageDir;

        if (args.length > 0) {
            imageDir = Path.of(args[0]);
        } else if (System.getenv("CAROUSEL_IMAGE_DIR") != null) {
            imageDir = Path.of(System.getenv("CAROUSEL_IMAGE_DIR"));
        } else {
            imageDir = Path.of(
                    System.getProperty("user.home"),
                    "Desktop",
                    "PhotoCarouselImages"
            );
        }

        Path output = args.length > 1
                ? Path.of(args[1])
                : Path.of("runtime", "carousel.png");

        Main carousel = new Main(imageDir, output);

        Runtime.getRuntime().addShutdownHook(
                new Thread(carousel::stop)
        );

        carousel.renderCurrent();

        carousel.scheduler.scheduleAtFixedRate(
                carousel::advanceAndRender,
                SLIDESHOW_INTERVAL_MS,
                SLIDESHOW_INTERVAL_MS,
                TimeUnit.MILLISECONDS
        );

        System.out.println("Photo carousel renderer running.");
        System.out.println("Reading photographs from: " + carousel.imageDirectory);
        System.out.println("Rendered widget image: " + carousel.outputFile);
    }

    // Load each photograph ONCE and retain its decoded image.
    private synchronized void reloadImages() {

        String[] extensions = {
                ".jpg", ".jpeg", ".png",
                ".gif", ".bmp", ".wbmp"
        };

        Path previousImage = images.isEmpty()
                ? null
                : images.get(currentIndex).path;

        List<Photo> loaded = new ArrayList<>();

        try (var files = Files.walk(imageDirectory)) {

            List<Path> paths = files
                    .filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName()
                                .toString()
                                .toLowerCase(Locale.ROOT);

                        return Arrays.stream(extensions)
                                .anyMatch(name::endsWith);
                    })
                    .sorted(Comparator.comparing(
                            path -> path.getFileName()
                                    .toString()
                                    .toLowerCase(Locale.ROOT)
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

        images = loaded;

        if (images.isEmpty()) {

            currentIndex = 0;

            System.err.println(
                    "No readable photographs found in: "
                            + imageDirectory
            );

        } else {

            currentIndex = 0;

            // Keep displaying the previous photograph after rescanning.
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
    }

    private synchronized void advanceAndRender() {

        reloadImages();

        if (!images.isEmpty()) {
            currentIndex = (currentIndex + 1) % images.size();
        }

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

                // Calculate scaling without cropping.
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

                // Draw the actual decoded photograph.
                boolean drawn = g.drawImage(
                        image,
                        drawX,
                        drawY,
                        scaledWidth,
                        scaledHeight,
                        null
                );

                if (drawn) {

                    System.out.println(
                            "Now showing: " + photo.path.getFileName()
                    );

                } else {

                    System.err.println(
                            "Failed to draw: " + photo.path
                    );
                }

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
        Path temporary = outputFile.resolveSibling(
                outputFile.getFileName() + ".tmp"
        );

        try {

            boolean written;

            try (OutputStream stream = Files.newOutputStream(
                    temporary,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING
            )) {

                written = ImageIO.write(
                        canvas,
                        "png",
                        stream
                );
            }

            if (!written) {
                throw new IOException(
                        "No PNG image writer is available."
                );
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
        }
    }

    private void stop() {
        scheduler.shutdownNow();
    }
}

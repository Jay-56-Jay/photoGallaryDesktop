import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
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
    private final List<File> images;
    private int currentIndex = 0;
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "photo-carousel-renderer");
                thread.setDaemon(false);
                return thread;
            });

    private Main(Path imageDirectory, Path outputFile) throws IOException {
        this.imageDirectory = imageDirectory;
        this.outputFile = outputFile;
        Files.createDirectories(imageDirectory);
        Files.createDirectories(outputFile.toAbsolutePath().getParent());
        this.images = loadImages();
    }

    public static void main(String[] args) throws Exception {
        Path imageDir = args.length > 0
                ? Path.of(args[0]).toAbsolutePath().normalize()
                : Path.of("images").toAbsolutePath().normalize();
        Path output = args.length > 1
                ? Path.of(args[1]).toAbsolutePath().normalize()
                : Path.of("runtime", "carousel.png").toAbsolutePath().normalize();

        Main carousel = new Main(imageDir, output);
        Runtime.getRuntime().addShutdownHook(new Thread(carousel::stop));
        carousel.renderCurrent();
        carousel.scheduler.scheduleAtFixedRate(
                carousel::nextImage,
                SLIDESHOW_INTERVAL_MS,
                SLIDESHOW_INTERVAL_MS,
                TimeUnit.MILLISECONDS
        );
        System.out.println("Java carousel renderer running.");
        System.out.println("Images: " + imageDir);
        System.out.println("Rendered image: " + output);
    }

    private List<File> loadImages() throws IOException {
        String[] extensions = {".jpg", ".jpeg", ".png", ".gif", ".bmp", ".wbmp"};
        try (var files = Files.list(imageDirectory)) {
            return files.filter(Files::isRegularFile)
                    .filter(path -> {
                        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                        return Arrays.stream(extensions).anyMatch(name::endsWith);
                    })
                    .sorted(Comparator.comparing(path ->
                            path.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .map(Path::toFile)
                    .filter(file -> {
                        try {
                            return ImageIO.read(file) != null;
                        } catch (IOException exception) {
                            System.err.println("Skipping unreadable image " + file + ": " + exception.getMessage());
                            return false;
                        }
                    })
                    .toList();
        }
    }

    private synchronized void nextImage() {
        if (!images.isEmpty()) {
            currentIndex = (currentIndex + 1) % images.size();
        }
        renderCurrent();
    }

    private synchronized void renderCurrent() {
        int width = IMAGE_WIDTH + FRAME_PADDING * 2;
        int height = IMAGE_HEIGHT + FRAME_PADDING + BOTTOM_PADDING;
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();

        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        // Keep the existing plain white Polaroid frame and light image backing.
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, width, height);

        int x = FRAME_PADDING;
        int y = FRAME_PADDING;
        g.setColor(new Color(235, 235, 235));
        g.fillRect(x, y, IMAGE_WIDTH, IMAGE_HEIGHT);

        BufferedImage image = null;
        if (!images.isEmpty()) {
            try {
                image = ImageIO.read(images.get(currentIndex));
            } catch (IOException exception) {
                System.err.println("Could not read current image: " + exception.getMessage());
            }
        }

        if (image != null) {
            double scale = Math.min(
                    (double) IMAGE_WIDTH / image.getWidth(),
                    (double) IMAGE_HEIGHT / image.getHeight()
            );
            int scaledWidth = (int) (image.getWidth() * scale);
            int scaledHeight = (int) (image.getHeight() * scale);
            int drawX = x + (IMAGE_WIDTH - scaledWidth) / 2;
            int drawY = y + (IMAGE_HEIGHT - scaledHeight) / 2;
            g.drawImage(image, drawX, drawY, scaledWidth, scaledHeight, null);
        } else {
            g.setColor(Color.DARK_GRAY);
            String message = "No photographs found";
            FontMetrics metrics = g.getFontMetrics();
            g.drawString(message, (width - metrics.stringWidth(message)) / 2,
                    y + IMAGE_HEIGHT / 2);
        }

        g.dispose();

        Path temporary = outputFile.resolveSibling(outputFile.getFileName() + ".tmp");
        try {
            ImageIO.write(canvas, "png", temporary.toFile());
            try {
                Files.move(temporary, outputFile,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, outputFile, StandardCopyOption.REPLACE_EXISTING);
            }
            if (!images.isEmpty()) {
                System.out.println("Now showing: " + images.get(currentIndex).getName());
            }
        } catch (IOException exception) {
            System.err.println("Could not update carousel image: " + exception.getMessage());
        }
    }

    private void stop() {
        scheduler.shutdownNow();
    }
}

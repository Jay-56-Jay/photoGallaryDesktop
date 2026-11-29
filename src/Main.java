import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

public class Main {

    private static final Logger LOGGER =
            Logger.getLogger(Main.class.getName());

    private static final Path IMAGE_DIRECTORY =
            Path.of("images").toAbsolutePath().normalize();

    private static final int SLIDESHOW_INTERVAL = 30_000;

    private static final int IMAGE_WIDTH = 360;
    private static final int IMAGE_HEIGHT = 260;

    private static final int FRAME_PADDING = 12;
    private static final int BOTTOM_PADDING = 34;

    private static final int MARGIN_RIGHT = 40;
    private static final int MARGIN_BOTTOM = 40;

    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {
            PhotoCarousel carousel = new PhotoCarousel();
            carousel.show();
        });
    }

    static class PhotoCarousel {

        private final JFrame window;
        private final PhotoPanel photoPanel;
        private final List<File> images;

        private int currentIndex = 0;
        private BufferedImage currentImage;

        PhotoCarousel() {

            images = loadImages();

            window = new JFrame("DesktopCarousel");

            window.setUndecorated(true);

            window.setDefaultCloseOperation(
                    JFrame.EXIT_ON_CLOSE
            );

            window.setResizable(false);

            photoPanel = new PhotoPanel();

            window.setContentPane(photoPanel);

            window.pack();

            positionWindow();

            loadCurrentImage();

            // Start the automatic slideshow.
            Timer slideshowTimer = new Timer(
                    SLIDESHOW_INTERVAL,
                    event -> nextImage()
            );

            slideshowTimer.start();
        }

        private List<File> loadImages() {

            LOGGER.info(
                    "Looking for photographs in: "
                            + IMAGE_DIRECTORY
            );

            try {

                Files.createDirectories(IMAGE_DIRECTORY);

            } catch (IOException exception) {

                LOGGER.log(
                        Level.SEVERE,
                        "Could not create image directory",
                        exception
                );

                return new ArrayList<>();
            }

            File[] files = IMAGE_DIRECTORY.toFile().listFiles(file -> {

                if (!file.isFile()) {
                    return false;
                }

                String name = file.getName().toLowerCase(Locale.ROOT);

                return name.endsWith(".jpg")
                        || name.endsWith(".jpeg")
                        || name.endsWith(".png")
                        || name.endsWith(".gif")
                        || name.endsWith(".bmp")
                        || name.endsWith(".wbmp");
            });

            if (files == null) {

                LOGGER.warning(
                        "Could not read the image directory."
                );

                return new ArrayList<>();
            }

            // Sort photographs alphabetically.
            Arrays.sort(
                    files,
                    Comparator.comparing(File::getName)
            );

            List<File> validImages = new ArrayList<>();

            // Check that each photograph can actually be opened.
            for (File file : files) {

                try {

                    BufferedImage image = ImageIO.read(file);

                    if (image != null) {

                        validImages.add(file);

                        LOGGER.info(
                                "Found photograph: " + file.getName()
                        );

                    } else {

                        LOGGER.warning(
                                "Unsupported image: " + file.getName()
                        );
                    }

                } catch (IOException exception) {

                    LOGGER.log(
                            Level.WARNING,
                            "Could not read image: " + file.getName(),
                            exception
                    );
                }
            }

            LOGGER.info(
                    "Total photographs found: "
                            + validImages.size()
            );

            return validImages;
        }

        private void positionWindow() {

            GraphicsConfiguration configuration =
                    window.getGraphicsConfiguration();

            Rectangle bounds = configuration.getBounds();

            int x = bounds.x
                    + bounds.width
                    - window.getWidth()
                    - MARGIN_RIGHT;

            int y = bounds.y
                    + bounds.height
                    - window.getHeight()
                    - MARGIN_BOTTOM;

            window.setLocation(x, y);
        }

        private void loadCurrentImage() {

            if (images.isEmpty()) {

                currentImage = null;
                photoPanel.repaint();

                return;
            }

            File imageFile = images.get(currentIndex);

            try {

                currentImage = ImageIO.read(imageFile);

                LOGGER.info(
                        "Displaying photograph: "
                                + imageFile.getName()
                );

            } catch (IOException exception) {

                currentImage = null;

                LOGGER.log(
                        Level.WARNING,
                        "Could not display image: "
                                + imageFile.getName(),
                        exception
                );
            }

            photoPanel.repaint();
        }

        private void nextImage() {

            if (images.isEmpty()) {
                return;
            }

            currentIndex++;

            // Return to the first photograph.
            // when the final photograph is reached.
            if (currentIndex >= images.size()) {
                currentIndex = 0;
            }

            loadCurrentImage();
        }

        void show() {

            window.setVisible(true);

            LOGGER.info(
                    "DesktopCarousel started."
            );
        }

        class PhotoPanel extends JPanel {

            PhotoPanel() {

                setPreferredSize(new Dimension(
                        IMAGE_WIDTH + FRAME_PADDING * 2,
                        IMAGE_HEIGHT + FRAME_PADDING
                                + BOTTOM_PADDING
                ));

                setBackground(Color.WHITE);

                setOpaque(true);
            }

            @Override
            protected void paintComponent(Graphics graphics) {

                super.paintComponent(graphics);

                Graphics2D g2 = (Graphics2D) graphics.create();

                // Improve image rendering quality.
                g2.setRenderingHint(
                        RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON
                );

                g2.setRenderingHint(
                        RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BICUBIC
                );

                g2.setRenderingHint(
                        RenderingHints.KEY_RENDERING,
                        RenderingHints.VALUE_RENDER_QUALITY
                );

                int imageX = FRAME_PADDING;
                int imageY = FRAME_PADDING;

                int imageW = IMAGE_WIDTH;
                int imageH = IMAGE_HEIGHT;

                g2.setColor(Color.WHITE);

                g2.fillRect(
                        0,
                        0,
                        getWidth(),
                        getHeight()
                );

                if (currentImage != null) {

                    drawImage(
                            g2,
                            imageX,
                            imageY,
                            imageW,
                            imageH
                    );

                } else {

                    drawPlaceholder(
                            g2,
                            imageX,
                            imageY,
                            imageW,
                            imageH
                    );
                }

                g2.dispose();
            }

            private void drawImage(
                    Graphics2D g2,
                    int x,
                    int y,
                    int width,
                    int height
            ) {

                // Calculate scaling without cropping.
                double scale = Math.min(
                        (double) width / currentImage.getWidth(),
                        (double) height / currentImage.getHeight()
                );

                int scaledWidth = (int) (
                        currentImage.getWidth() * scale
                );

                int scaledHeight = (int) (
                        currentImage.getHeight() * scale
                );

                // Centre the photograph.
                int drawX = x + (width - scaledWidth) / 2;

                int drawY = y + (height - scaledHeight) / 2;

                // Background behind the photograph.
                g2.setColor(new Color(235, 235, 235));

                g2.fillRect(
                        x,
                        y,
                        width,
                        height
                );

                // Draw the photograph.
                g2.drawImage(
                        currentImage,
                        drawX,
                        drawY,
                        scaledWidth,
                        scaledHeight,
                        null
                );
            }

            private void drawPlaceholder(
                    Graphics2D g2,
                    int x,
                    int y,
                    int width,
                    int height
            ) {

                g2.setColor(new Color(235, 235, 235));

                g2.fillRect(
                        x,
                        y,
                        width,
                        height
                );

                g2.setColor(Color.DARK_GRAY);

                String message = "No photographs found";

                FontMetrics metrics = g2.getFontMetrics();

                int textX = (
                        getWidth()
                                - metrics.stringWidth(message)
                ) / 2;

                int textY = y + height / 2;

                g2.drawString(
                        message,
                        textX,
                        textY
                );
            }
        }
    }
}

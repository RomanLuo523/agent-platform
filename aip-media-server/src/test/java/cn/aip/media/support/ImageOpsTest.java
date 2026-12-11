package cn.aip.media.support;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 本地图像处理自检：缩放/旋转/裁剪（不依赖厂商 CV API）。
 */
class ImageOpsTest {

    private BufferedImage image(int width, int height) {
        return new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    }

    @Test
    void resizeChangesDimensions() {
        BufferedImage resized = ImageOps.resize(image(100, 50), 40, 20);
        assertThat(resized.getWidth()).isEqualTo(40);
        assertThat(resized.getHeight()).isEqualTo(20);
    }

    @Test
    void rotateNinetyDegreesSwapsDimensions() {
        BufferedImage rotated = ImageOps.rotate(image(100, 50), 90);
        assertThat(rotated.getWidth()).isEqualTo(50);
        assertThat(rotated.getHeight()).isEqualTo(100);
    }

    @Test
    void cropExtractsSubRegion() {
        BufferedImage cropped = ImageOps.crop(image(100, 80), 10, 20, 50, 40);
        assertThat(cropped.getWidth()).isEqualTo(50);
        assertThat(cropped.getHeight()).isEqualTo(40);
    }

    @Test
    void composeOverlaysTextLinesOnBase() {
        BufferedImage base = image(200, 100);
        List<ImageOps.TextLine> lines = List.of(
                new ImageOps.TextLine("标题文字", 10, 10, 24),
                new ImageOps.TextLine("副文字", 10, 60, 16));
        BufferedImage composed = ImageOps.compose(base, lines, java.awt.Color.WHITE);
        assertThat(composed.getWidth()).isEqualTo(200);
        assertThat(composed.getHeight()).isEqualTo(100);
    }

    @Test
    void rejectsInvalidArguments() {
        assertThatThrownBy(() -> ImageOps.resize(image(10, 10), 0, 5))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ImageOps.crop(image(10, 10), 5, 5, 20, 5))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

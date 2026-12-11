package cn.aip.media.support;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.util.List;
import java.awt.image.BufferedImage;

/**
 * 本地图像处理（JDK 原生，无第三方依赖）：缩放 / 旋转 / 裁剪。
 *
 * <p>预置"图像处理"插件的执行后端；抠图/画质提升/风格迁移等依赖
 * 厂商 CV API 的能力不在此实现（可经 HTTP 请求节点或插件导入接入）。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
public final class ImageOps {

    private ImageOps() {
    }

    /** 画板合成用文字行（内容/坐标/字号）。 */
    public record TextLine(String text, int x, int y, int size) {
    }

    /** 底图 + 文字叠加合成（画板轻量替代：底图+文字叠加）。 */
    public static BufferedImage compose(BufferedImage base, List<TextLine> lines, java.awt.Color color) {
        BufferedImage target = new BufferedImage(
                base.getWidth(), base.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        graphics.drawImage(base, 0, 0, null);
        graphics.setRenderingHint(
                RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if (color != null) {
            graphics.setColor(color);
        }
        if (lines != null) {
            for (TextLine line : lines) {
                if (line.text() == null || line.text().isBlank()) {
                    continue;
                }
                graphics.setFont(new java.awt.Font("SansSerif", java.awt.Font.PLAIN,
                        Math.max(8, line.size() <= 0 ? 16 : line.size())));
                graphics.drawString(line.text(), Math.max(0, line.x()), Math.max(line.size(), line.y()));
            }
        }
        graphics.dispose();
        return target;
    }

    /** 等比关闭的双线性缩放。 */
    public static BufferedImage resize(BufferedImage src, int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("缩放尺寸必须为正数");
        }
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(src, 0, 0, width, height, null);
        graphics.dispose();
        return target;
    }

    /** 顺时针旋转任意角度（画布自动扩到包容尺寸，背景黑色）。 */
    public static BufferedImage rotate(BufferedImage src, double degrees) {
        double radians = Math.toRadians(degrees);
        int width = src.getWidth();
        int height = src.getHeight();
        double sin = Math.abs(Math.sin(radians));
        double cos = Math.abs(Math.cos(radians));
        int targetWidth = (int) Math.floor(width * cos + height * sin);
        int targetHeight = (int) Math.floor(width * sin + height * cos);
        BufferedImage target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        AffineTransform transform = new AffineTransform();
        transform.translate(targetWidth / 2.0, targetHeight / 2.0);
        transform.rotate(radians);
        transform.translate(-width / 2.0, -height / 2.0);
        graphics.drawImage(src, transform, null);
        graphics.dispose();
        return target;
    }

    /** 区域裁剪，越界即非法。 */
    public static BufferedImage crop(BufferedImage src, int x, int y, int width, int height) {
        if (x < 0 || y < 0 || width <= 0 || height <= 0
                || x + width > src.getWidth() || y + height > src.getHeight()) {
            throw new IllegalArgumentException("裁剪区域越界");
        }
        return src.getSubimage(x, y, width, height);
    }
}

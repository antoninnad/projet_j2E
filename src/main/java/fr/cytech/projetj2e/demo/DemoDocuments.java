package fr.cytech.projetj2e.demo;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * Contenus des documents de démonstration (T46) : textes, tableur CSV, image PNG et PDF générés,
 * pour montrer l'aperçu texte, image et PDF, l'édition, et le téléchargement d'un format non prévisualisé (SVG).
 * Tout est fictif.
 */
final class DemoDocuments {

    private DemoDocuments() {
    }

    static byte[] text(String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }

    /** Logo PNG simple, dessiné à la volée (le serveur tourne en mode headless). */
    static byte[] logo(String label, Color background) {
        BufferedImage image = new BufferedImage(320, 160, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(background);
            graphics.fillRect(0, 0, 320, 160);
            graphics.setColor(Color.WHITE);
            graphics.fillOval(24, 40, 80, 80);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 40));
            graphics.drawString(label, 124, 96);
        } finally {
            graphics.dispose();
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** PDF d'une page avec quelques lignes de texte (table des références calculée, lisible par tout lecteur). */
    static byte[] pdf(String... lines) {
        StringBuilder stream = new StringBuilder("BT /F1 16 Tf 56 780 Td 22 TL\n");
        for (String line : lines) {
            stream.append('(').append(line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")).append(") '\n");
        }
        stream.append("ET");
        List<String> objects = List.of(
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R"
                        + " /Resources << /Font << /F1 5 0 R >> >> >>",
                "<< /Length " + stream.length() + " >>\nstream\n" + stream + "\nendstream",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");
        StringBuilder pdf = new StringBuilder("%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(pdf.toString().getBytes(StandardCharsets.ISO_8859_1).length);
            pdf.append(i + 1).append(" 0 obj\n").append(objects.get(i)).append("\nendobj\n");
        }
        int xref = pdf.toString().getBytes(StandardCharsets.ISO_8859_1).length;
        pdf.append("xref\n0 ").append(objects.size() + 1).append("\n0000000000 65535 f \n");
        for (int offset : offsets) {
            pdf.append(String.format("%010d 00000 n \n", offset));
        }
        pdf.append("trailer\n<< /Size ").append(objects.size() + 1).append(" /Root 1 0 R >>\nstartxref\n")
                .append(xref).append("\n%%EOF\n");
        return pdf.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    static byte[] palette() {
        return text("""
                <svg xmlns="http://www.w3.org/2000/svg" width="300" height="60">
                  <rect width="100" height="60" fill="#1f3a5f"/>
                  <rect x="100" width="100" height="60" fill="#2f6fde"/>
                  <rect x="200" width="100" height="60" fill="#e8eef7"/>
                </svg>
                """);
    }
}

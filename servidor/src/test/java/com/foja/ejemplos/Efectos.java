package com.foja.ejemplos;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.util.Arrays;
import java.util.Random;

// Convierte una hoja limpia en algo parecido a una foto de celular
final class Efectos {

	private Efectos() {
	}

	static BufferedImage aplicar(String efecto, BufferedImage hoja, Random azar) {
		return switch (efecto) {
			case "borroso" -> ruido(contraste(desenfocar(hoja, 3 + azar.nextInt(2)), 0.72f, 44), 14, azar);
			case "girado" -> ruido(girar(hoja, (azar.nextBoolean() ? 1 : -1) * (4 + azar.nextInt(9)), azar), 6, azar);
			case "de lado" -> ruido(cuarto(hoja), 6, azar);
			case "en ángulo" -> ruido(perspectiva(hoja, azar), 6, azar);
			case "foto" -> ruido(contraste(desenfocar(girar(hoja, 2, azar), 2), 0.9f, 12), 7, azar);
			default -> throw new IllegalArgumentException(efecto);
		};
	}

	private static BufferedImage desenfocar(BufferedImage hoja, int radio) {
		float[] pesos = new float[radio * radio];
		Arrays.fill(pesos, 1f / pesos.length);
		BufferedImage actual = hoja;
		for (int i = 0; i < 2; i++) {
			actual = new ConvolveOp(new Kernel(radio, radio, pesos), ConvolveOp.EDGE_NO_OP, null).filter(actual, null);
		}
		return actual;
	}

	private static BufferedImage contraste(BufferedImage hoja, float factor, int suma) {
		return porPunto(hoja, v -> (int) (v * factor + suma));
	}

	private static BufferedImage ruido(BufferedImage hoja, int fuerza, Random azar) {
		BufferedImage salida = copia(hoja.getWidth(), hoja.getHeight());
		for (int y = 0; y < hoja.getHeight(); y++) {
			for (int x = 0; x < hoja.getWidth(); x++) {
				int n = (int) (azar.nextGaussian() * fuerza);
				int c = hoja.getRGB(x, y);
				salida.setRGB(x, y, rgb((c >> 16 & 255) + n, (c >> 8 & 255) + n, (c & 255) + n));
			}
		}
		return salida;
	}

	private static BufferedImage cuarto(BufferedImage hoja) {
		BufferedImage salida = copia(hoja.getHeight(), hoja.getWidth());
		var g = salida.createGraphics();
		g.drawImage(hoja, new AffineTransform(0, 1, -1, 0, hoja.getHeight(), 0), null);
		g.dispose();
		return salida;
	}

	private static BufferedImage girar(BufferedImage hoja, double grados, Random azar) {
		int w = (int) (hoja.getWidth() * 1.18);
		int h = (int) (hoja.getHeight() * 1.12);
		BufferedImage salida = mesa(w, h, azar);
		var g = salida.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.rotate(Math.toRadians(grados), w / 2.0, h / 2.0);
		g.drawImage(hoja, (w - hoja.getWidth()) / 2, (h - hoja.getHeight()) / 2, null);
		g.dispose();
		return salida;
	}

	// Proyecta la hoja como si se fotografiara desde un lado
	private static BufferedImage perspectiva(BufferedImage hoja, Random azar) {
		int w = (int) (hoja.getWidth() * 1.1);
		int h = (int) (hoja.getHeight() * 1.05);
		BufferedImage salida = mesa(w, h, azar);
		double angosto = 0.72 + azar.nextDouble() * 0.12;
		double corrimiento = (azar.nextDouble() - 0.5) * 0.12;
		double arriba = h * 0.05;
		double abajo = h * 0.96;
		for (int y = (int) arriba; y < abajo; y++) {
			double t = (y - arriba) / (abajo - arriba);
			// La parte lejana se comprime más que la cercana
			double v = t * angosto / (1 - t * (1 - angosto));
			double medio = w / 2.0 + corrimiento * w * (1 - t);
			double mitad = hoja.getWidth() / 2.0 * (angosto + (1 - angosto) * t);
			int fila = (int) (Math.min(0.9999, Math.max(0, v)) * hoja.getHeight());
			for (int x = (int) Math.max(0, medio - mitad); x < Math.min(w, medio + mitad); x++) {
				double u = (x - (medio - mitad)) / (2 * mitad);
				salida.setRGB(x, y, hoja.getRGB((int) (Math.min(0.9999, Math.max(0, u)) * hoja.getWidth()), fila));
			}
		}
		return desenfocar(salida, 2);
	}

	private static BufferedImage mesa(int w, int h, Random azar) {
		BufferedImage salida = copia(w, h);
		var g = salida.createGraphics();
		int tono = 70 + azar.nextInt(60);
		g.setPaint(new GradientPaint(0, 0, new Color(tono + 30, tono + 12, tono), w, h, new Color(tono, tono - 14, tono - 30)));
		g.fillRect(0, 0, w, h);
		g.dispose();
		return salida;
	}

	private static BufferedImage porPunto(BufferedImage hoja, java.util.function.IntUnaryOperator cambio) {
		BufferedImage salida = copia(hoja.getWidth(), hoja.getHeight());
		for (int y = 0; y < hoja.getHeight(); y++) {
			for (int x = 0; x < hoja.getWidth(); x++) {
				int c = hoja.getRGB(x, y);
				salida.setRGB(x, y, rgb(cambio.applyAsInt(c >> 16 & 255), cambio.applyAsInt(c >> 8 & 255),
						cambio.applyAsInt(c & 255)));
			}
		}
		return salida;
	}

	private static BufferedImage copia(int w, int h) {
		return new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
	}

	private static int rgb(int r, int g, int b) {
		return limite(r) << 16 | limite(g) << 8 | limite(b);
	}

	private static int limite(int v) {
		return Math.min(255, Math.max(0, v));
	}
}

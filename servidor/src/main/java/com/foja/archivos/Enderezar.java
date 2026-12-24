package com.foja.archivos;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

// Busca el giro que deja los renglones horizontales. Solo corrige inclinaciones, no hojas de lado
public final class Enderezar {

	private static final int CHICO = 500;
	private static final double LIMITE = 15;

	private Enderezar() {
	}

	public static BufferedImage aplicar(BufferedImage imagen) {
		double grados = -inclinacion(imagen);
		return Math.abs(grados) < 0.4 ? imagen : girar(imagen, grados);
	}

	// Con el texto derecho hay filas muy oscuras y filas vacías: se busca el mayor contraste entre filas
	static double inclinacion(BufferedImage imagen) {
		boolean[][] tinta = tinta(imagen);
		double mejor = 0;
		double puntaje = contraste(tinta, 0) * 1.02;
		for (double paso = 1; paso >= 0.25; paso /= 4) {
			double centro = mejor;
			double alcance = paso == 1 ? LIMITE : 1;
			for (double g = centro - alcance; g <= centro + alcance; g += paso) {
				double p = contraste(tinta, g);
				if (p > puntaje) {
					puntaje = p;
					mejor = g;
				}
			}
		}
		return mejor;
	}

	private static double contraste(boolean[][] tinta, double grados) {
		double pendiente = Math.tan(Math.toRadians(grados));
		int alto = tinta.length;
		int ancho = tinta[0].length;
		int[] filas = new int[alto * 2 + ancho];
		for (int y = 0; y < alto; y++) {
			for (int x = 0; x < ancho; x++) {
				if (tinta[y][x]) {
					filas[(int) Math.round(y - x * pendiente) + ancho / 2]++;
				}
			}
		}
		double suma = 0;
		for (int i = 1; i < filas.length; i++) {
			double d = filas[i] - filas[i - 1];
			suma += d * d;
		}
		return suma;
	}

	// Es tinta lo que es más oscuro que lo que tiene alrededor: así no cuentan la mesa ni las bandas de color
	private static boolean[][] tinta(BufferedImage imagen) {
		double escala = (double) CHICO / Math.max(imagen.getWidth(), imagen.getHeight());
		int w = Math.max(3, (int) (imagen.getWidth() * escala));
		int h = Math.max(3, (int) (imagen.getHeight() * escala));
		BufferedImage chica = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
		var g = chica.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.drawImage(imagen, 0, 0, w, h, null);
		g.dispose();
		long[][] suma = new long[h + 1][w + 1];
		int[][] gris = new int[h][w];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				gris[y][x] = chica.getRaster().getSample(x, y, 0);
				suma[y + 1][x + 1] = gris[y][x] + suma[y][x + 1] + suma[y + 1][x] - suma[y][x];
			}
		}
		boolean[][] tinta = new boolean[h][w];
		int r = 7;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int y1 = Math.max(0, y - r), y2 = Math.min(h, y + r + 1), x1 = Math.max(0, x - r), x2 = Math.min(w, x + r + 1);
				long media = (suma[y2][x2] - suma[y1][x2] - suma[y2][x1] + suma[y1][x1]) / ((long) (y2 - y1) * (x2 - x1));
				tinta[y][x] = gris[y][x] < media - 18 && media > 150;
			}
		}
		return tinta;
	}

	private static BufferedImage girar(BufferedImage imagen, double grados) {
		double rad = Math.toRadians(grados);
		int w = (int) (imagen.getWidth() * Math.abs(Math.cos(rad)) + imagen.getHeight() * Math.abs(Math.sin(rad)));
		int h = (int) (imagen.getHeight() * Math.abs(Math.cos(rad)) + imagen.getWidth() * Math.abs(Math.sin(rad)));
		BufferedImage salida = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		var g = salida.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, w, h);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.translate((w - imagen.getWidth()) / 2.0, (h - imagen.getHeight()) / 2.0);
		g.rotate(rad, imagen.getWidth() / 2.0, imagen.getHeight() / 2.0);
		g.drawImage(imagen, 0, 0, null);
		g.dispose();
		return salida;
	}
}

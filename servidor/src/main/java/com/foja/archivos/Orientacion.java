package com.foja.archivos;

import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

// Endereza las fotos: el celular guarda el giro aparte y Java lo ignora
final class Orientacion {

	private Orientacion() {
	}

	static int leer(byte[] jpg) {
		int i = 2;
		while (i + 4 < jpg.length && (jpg[i] & 0xFF) == 0xFF) {
			int marca = jpg[i + 1] & 0xFF;
			int largo = corto(jpg, i + 2, false);
			if (marca == 0xE1 && i + 10 < jpg.length && jpg[i + 4] == 'E' && jpg[i + 5] == 'x') {
				return enExif(jpg, i + 10, Math.min(jpg.length, i + 2 + largo));
			}
			if (marca == 0xDA || largo < 2) {
				return 1;
			}
			i += 2 + largo;
		}
		return 1;
	}

	private static int enExif(byte[] b, int base, int fin) {
		if (base + 8 > fin) {
			return 1;
		}
		boolean alReves = b[base] == 'I';
		int uno = corto(b, base + 4, alReves);
		int dos = corto(b, base + 6, alReves);
		int tabla = base + (alReves ? dos << 16 | uno : uno << 16 | dos);
		if (tabla < base || tabla + 2 > fin) {
			return 1;
		}
		int entradas = corto(b, tabla, alReves);
		for (int n = 0; n < entradas; n++) {
			int e = tabla + 2 + n * 12;
			if (e + 12 > fin) {
				return 1;
			}
			if (corto(b, e, alReves) == 0x0112) {
				int valor = corto(b, e + 8, alReves);
				return valor >= 1 && valor <= 8 ? valor : 1;
			}
		}
		return 1;
	}

	static BufferedImage enderezar(BufferedImage imagen, int orientacion) {
		if (orientacion == 1) {
			return imagen;
		}
		int w = imagen.getWidth();
		int h = imagen.getHeight();
		AffineTransform t = switch (orientacion) {
			case 2 -> new AffineTransform(-1, 0, 0, 1, w, 0);
			case 3 -> new AffineTransform(-1, 0, 0, -1, w, h);
			case 4 -> new AffineTransform(1, 0, 0, -1, 0, h);
			case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
			case 6 -> new AffineTransform(0, 1, -1, 0, h, 0);
			case 7 -> new AffineTransform(0, -1, -1, 0, h, w);
			default -> new AffineTransform(0, -1, 1, 0, 0, w);
		};
		boolean cambia = orientacion >= 5;
		BufferedImage salida = new BufferedImage(cambia ? h : w, cambia ? w : h, BufferedImage.TYPE_INT_RGB);
		var g = salida.createGraphics();
		g.drawImage(imagen, t, null);
		g.dispose();
		return salida;
	}

	private static int corto(byte[] b, int i, boolean alReves) {
		int uno = b[i] & 0xFF;
		int dos = b[i + 1] & 0xFF;
		return alReves ? dos << 8 | uno : uno << 8 | dos;
	}
}

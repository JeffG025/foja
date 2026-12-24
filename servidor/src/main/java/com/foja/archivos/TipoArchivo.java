package com.foja.archivos;

import com.foja.error.Falla;

public enum TipoArchivo {

	XML, PDF, JPG, PNG;

	// Decide por el contenido: la extensión la puede cambiar cualquiera
	public static TipoArchivo detectar(byte[] b) {
		if (empieza(b, 0, '%', 'P', 'D', 'F', '-')) {
			return PDF;
		}
		if (empieza(b, 0, 0xFF, 0xD8, 0xFF)) {
			return JPG;
		}
		if (empieza(b, 0, 0x89, 'P', 'N', 'G')) {
			return PNG;
		}
		if (empieza(b, 4, 'f', 't', 'y', 'p', 'h', 'e') || empieza(b, 4, 'f', 't', 'y', 'p', 'm', 'i', 'f')) {
			throw new Falla("archivo-heic");
		}
		int i = empieza(b, 0, 0xEF, 0xBB, 0xBF) ? 3 : 0;
		while (i < b.length && Character.isWhitespace(b[i])) {
			i++;
		}
		if (empieza(b, i, '<')) {
			return XML;
		}
		throw new Falla("archivo-tipo");
	}

	public String codigo() {
		return name().toLowerCase();
	}

	private static boolean empieza(byte[] b, int desde, int... esperado) {
		if (b.length < desde + esperado.length) {
			return false;
		}
		for (int i = 0; i < esperado.length; i++) {
			if ((b[desde + i] & 0xFF) != esperado[i]) {
				return false;
			}
		}
		return true;
	}
}

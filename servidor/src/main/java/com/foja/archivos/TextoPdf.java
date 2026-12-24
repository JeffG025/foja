package com.foja.archivos;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import com.foja.modelo.Palabra;

// Saca cada palabra del PDF con su lugar en la página
final class TextoPdf extends PDFTextStripper {

	private static final int MAXIMO = 20_000;

	private final List<Palabra> palabras = new ArrayList<>();

	private TextoPdf() throws IOException {
		setSortByPosition(true);
	}

	static List<Palabra> palabras(PDDocument pdf) throws IOException {
		TextoPdf lector = new TextoPdf();
		lector.getText(pdf);
		return List.copyOf(lector.palabras);
	}

	@Override
	protected void writeString(String texto, List<TextPosition> letras) {
		List<TextPosition> actual = new ArrayList<>();
		for (TextPosition letra : letras) {
			if (letra.getUnicode() == null || letra.getUnicode().isBlank()) {
				cerrar(actual);
			} else {
				actual.add(letra);
			}
		}
		cerrar(actual);
	}

	private void cerrar(List<TextPosition> letras) {
		if (letras.isEmpty() || palabras.size() >= MAXIMO) {
			letras.clear();
			return;
		}
		StringBuilder texto = new StringBuilder();
		float izquierda = Float.MAX_VALUE;
		float derecha = 0;
		float arriba = Float.MAX_VALUE;
		float abajo = 0;
		for (TextPosition l : letras) {
			texto.append(l.getUnicode());
			izquierda = Math.min(izquierda, l.getXDirAdj());
			derecha = Math.max(derecha, l.getXDirAdj() + l.getWidthDirAdj());
			arriba = Math.min(arriba, l.getYDirAdj() - l.getHeightDir());
			abajo = Math.max(abajo, l.getYDirAdj());
		}
		float w = letras.getFirst().getPageWidth();
		float h = letras.getFirst().getPageHeight();
		palabras.add(new Palabra(getCurrentPageNo() - 1, red(izquierda / w), red(arriba / h),
				red((derecha - izquierda) / w), red((abajo - arriba) / h), texto.toString()));
		letras.clear();
	}

	private static double red(float valor) {
		return Math.round(valor * 10_000) / 10_000.0;
	}
}

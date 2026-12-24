package com.foja.ejemplos;

import java.awt.Color;
import java.io.IOException;
import java.io.UncheckedIOException;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;

// Dibuja en un PDF midiendo desde arriba a la izquierda
final class Lienzo implements AutoCloseable {

	static final PDFont NORMAL = new PDType1Font(FontName.HELVETICA);
	static final PDFont NEGRITA = new PDType1Font(FontName.HELVETICA_BOLD);
	static final PDFont SERIFA = new PDType1Font(FontName.TIMES_ROMAN);
	static final PDFont SERIFA_NEGRITA = new PDType1Font(FontName.TIMES_BOLD);
	static final PDFont MAQUINA = new PDType1Font(FontName.COURIER);
	static final PDFont MAQUINA_NEGRITA = new PDType1Font(FontName.COURIER_BOLD);

	private final PDDocument pdf;
	private final float ancho;
	private final float alto;
	private PDPageContentStream tinta;

	Lienzo(PDDocument pdf, float ancho, float alto) {
		this.pdf = pdf;
		this.ancho = ancho;
		this.alto = alto;
		pagina();
	}

	void pagina() {
		try {
			if (tinta != null) {
				tinta.close();
			}
			PDPage hoja = new PDPage(new PDRectangle(ancho, alto));
			pdf.addPage(hoja);
			tinta = new PDPageContentStream(pdf, hoja);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	void texto(float x, float y, String texto, PDFont letra, float tamano, Color color) {
		if (texto == null) {
			return;
		}
		try {
			tinta.beginText();
			tinta.setNonStrokingColor(color);
			tinta.setFont(letra, tamano);
			tinta.newLineAtOffset(x, alto - y);
			tinta.showText(texto);
			tinta.endText();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	void derecha(float x, float y, String texto, PDFont letra, float tamano, Color color) {
		texto(x - medir(texto, letra, tamano), y, texto, letra, tamano, color);
	}

	void centro(float x, float y, String texto, PDFont letra, float tamano, Color color) {
		texto(x - medir(texto, letra, tamano) / 2, y, texto, letra, tamano, color);
	}

	void caja(float x, float y, float w, float h, Color color) {
		try {
			tinta.setNonStrokingColor(color);
			tinta.addRect(x, alto - y - h, w, h);
			tinta.fill();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	void linea(float x1, float y1, float x2, float y2, Color color, float grosor) {
		try {
			tinta.setStrokingColor(color);
			tinta.setLineWidth(grosor);
			tinta.moveTo(x1, alto - y1);
			tinta.lineTo(x2, alto - y2);
			tinta.stroke();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static float medir(String texto, PDFont letra, float tamano) {
		try {
			return letra.getStringWidth(texto) / 1000 * tamano;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public void close() throws IOException {
		tinta.close();
	}
}

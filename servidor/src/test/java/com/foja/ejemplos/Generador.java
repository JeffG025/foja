package com.foja.ejemplos;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import com.foja.archivos.Paginas;
import com.foja.config.Json;
import com.foja.examen.Respuesta;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Concepto;
import com.foja.modelo.DatosFactura.Parte;

// Crea los documentos ficticios y sus respuestas correctas
public final class Generador {

	public static void main(String[] args) throws IOException {
		Path raiz = Path.of(args.length > 0 ? args[0] : "../documentos");
		escribir(raiz.resolve("ajuste"), Catalogo.ajuste());
		escribir(raiz.resolve("examen"), Catalogo.examen());
		cfdi(raiz.resolve("cfdi"));
	}

	private static void escribir(Path carpeta, List<Hoja> hojas) throws IOException {
		Files.createDirectories(carpeta);
		for (Hoja h : hojas) {
			DatosFactura datos = h.datos();
			byte[] pdf = pdf(h, datos);
			byte[] archivo = h.efecto.isEmpty() ? pdf : foto(pdf, h);
			Files.write(carpeta.resolve(h.archivo), archivo);
			Respuesta respuesta = new Respuesta(h.idioma(), h.efecto, h.trampa, datos);
			String nombre = h.archivo.substring(0, h.archivo.lastIndexOf('.')) + ".json";
			Files.writeString(carpeta.resolve(nombre),
					Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(respuesta).replace("\r\n", "\n") + "\n");
		}
		System.out.println(carpeta.getFileName() + ": " + hojas.size() + " documentos");
	}

	private static byte[] pdf(Hoja h, DatosFactura datos) throws IOException {
		try (PDDocument pdf = new PDDocument()) {
			pdf.setDocumentId((long) h.archivo.hashCode());
			float[] medidas = Plantillas.medidas(h.plantilla, datos);
			try (Lienzo lienzo = new Lienzo(pdf, medidas[0], medidas[1])) {
				Plantillas.dibujar(h.plantilla, lienzo, datos, h.idioma(), h.trampa);
			}
			ByteArrayOutputStream salida = new ByteArrayOutputStream();
			pdf.save(salida);
			return salida.toByteArray();
		}
	}

	private static byte[] foto(byte[] pdf, Hoja h) throws IOException {
		try (PDDocument documento = Loader.loadPDF(pdf)) {
			boolean angosto = documento.getPage(0).getMediaBox().getWidth() < 300;
			BufferedImage hoja = new PDFRenderer(documento).renderImageWithDPI(0, angosto ? 200 : 140, ImageType.RGB);
			return Paginas.jpg(Efectos.aplicar(h.efecto, hoja, new Random(h.archivo.hashCode())), 0.8f);
		}
	}

	private static void cfdi(Path carpeta) throws IOException {
		Files.createDirectories(carpeta);
		// La misma factura de harina que está en PDF, para ver el aviso de duplicado
		guardar(carpeta, "harina.xml", Catalogo.ajuste().getFirst().datos(), "I", null);
		guardar(carpeta, "software-usd.xml", Hoja
				.mx("", "", "Software Colibrí, S.A.P.I. de C.V.", "SCO210308XX8", "SC-812", "2026-12-01")
				.con("1", "Módulo de inventario, mensual", "18.50").con("3", "Usuario adicional", "3.00").moneda("USD")
				.impuesto("IVA", "16").uuid("2D7E90B4-C513-4F6A-8E29-B1706DA3C58F").datos(), "I", new BigDecimal("18.2350"));
		guardar(carpeta, "honorarios.xml", Hoja
				.mx("", "", "Marina Olvera Tapia", "OETM880904XX7", "331", "2026-11-30").con("1", "Asesoría contable, noviembre", "3500.00")
				.impuesto("IVA", "16").retencion("ISR", "1.25").retencion("IVA", "10.6667")
				.uuid("94A6E1C3-70FD-4B28-A5B9-D82F3E617C04").datos(), "I", null);
		guardar(carpeta, "nota-de-credito.xml", Hoja
				.mx("", "", "Empaques del Pacífico, S. de R.L.", "EPA180611XX4", "NC-188", "2026-11-04").con("20", "Caja para pastel 26 cm, devolución", "11.80")
				.impuesto("IVA", "16").uuid("B83C5F27-1E60-49DA-97C2-6A0D4E9F15B8").datos(), "E", null);
		DatosFactura pago = new DatosFactura("pago", new Parte("Empaques del Pacífico, S. de R.L.", "EPA180611XX4"),
				Hoja.NEGOCIO, "P-77", "0F4A8D61-B952-4C37-86E0-7D13C5B2FA98", java.time.LocalDate.parse("2026-11-15"), null, "XXX", null,
				BigDecimal.ZERO, null, null, BigDecimal.ZERO,
				List.of(new Concepto("Pago", BigDecimal.ONE, null, BigDecimal.ZERO, BigDecimal.ZERO, null)), List.of());
		guardar(carpeta, "pago.xml", pago, "P", null);
		System.out.println("cfdi: 5 documentos");
	}

	private static void guardar(Path carpeta, String nombre, DatosFactura datos, String tipo, BigDecimal cambio) throws IOException {
		Files.writeString(carpeta.resolve(nombre), EscritorCfdi.escribir(datos, tipo, cambio));
	}
}

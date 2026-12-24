package com.foja.archivos;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import com.foja.error.Falla;
import com.foja.modelo.Palabra;

// Convierte cualquier archivo en imágenes limpias: sin código, sin ubicación y con el giro correcto
public final class Paginas {

	public static final int MAXIMO = 5;
	static final int LADO = 2200;
	private static final long PIXELES = 50_000_000;

	public record Preparado(List<byte[]> paginas, List<Palabra> palabras) {
	}

	private Paginas() {
	}

	public static Preparado preparar(TipoArchivo tipo, byte[] contenido) {
		return tipo == TipoArchivo.PDF ? pdf(contenido) : new Preparado(List.of(imagen(tipo, contenido)), List.of());
	}

	// Solo el texto, sin dibujar las páginas
	public static List<Palabra> palabras(byte[] pdf) throws IOException {
		try (PDDocument documento = Loader.loadPDF(pdf)) {
			return TextoPdf.palabras(documento);
		}
	}

	private static Preparado pdf(byte[] contenido) {
		try (PDDocument pdf = Loader.loadPDF(contenido)) {
			int total = pdf.getNumberOfPages();
			if (total == 0) {
				throw new Falla("pdf-danado");
			}
			if (total > MAXIMO) {
				throw new Falla("demasiadas-paginas");
			}
			PDFRenderer dibujante = new PDFRenderer(pdf);
			List<byte[]> paginas = new ArrayList<>();
			for (int i = 0; i < total; i++) {
				var caja = pdf.getPage(i).getCropBox();
				float largo = Math.max(caja.getWidth(), caja.getHeight());
				float corto = Math.min(caja.getWidth(), caja.getHeight());
				if (corto < 10 || largo / corto > 30) {
					throw new Falla("pdf-danado");
				}
				paginas.add(jpg(dibujante.renderImage(i, LADO / largo, ImageType.RGB), 0.85f));
			}
			return new Preparado(paginas, TextoPdf.palabras(pdf));
		} catch (InvalidPasswordException e) {
			throw new Falla("pdf-con-clave");
		} catch (Falla e) {
			throw e;
		} catch (IOException | RuntimeException e) {
			throw new Falla("pdf-danado");
		}
	}

	private static byte[] imagen(TipoArchivo tipo, byte[] contenido) {
		try (var entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(contenido))) {
			ImageReader lector = ImageIO.getImageReadersByFormatName(tipo.codigo()).next();
			lector.setInput(entrada, true, true);
			// Se miran las medidas antes de abrirla: una imagen diminuta puede ocupar gigas al abrirse
			if ((long) lector.getWidth(0) * lector.getHeight(0) > PIXELES) {
				throw new Falla("imagen-enorme");
			}
			BufferedImage original = lector.read(0);
			lector.dispose();
			int giro = tipo == TipoArchivo.JPG ? Orientacion.leer(contenido) : 1;
			return jpg(Orientacion.enderezar(reducir(original), giro), 0.88f);
		} catch (Falla e) {
			throw e;
		} catch (IOException | RuntimeException e) {
			throw new Falla("imagen-danada");
		}
	}

	private static BufferedImage reducir(BufferedImage imagen) {
		double escala = Math.min(1, (double) LADO / Math.max(imagen.getWidth(), imagen.getHeight()));
		int w = Math.max(1, (int) Math.round(imagen.getWidth() * escala));
		int h = Math.max(1, (int) Math.round(imagen.getHeight() * escala));
		BufferedImage salida = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		var g = salida.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
		// Fondo blanco por si el PNG trae transparencia
		g.drawImage(imagen, 0, 0, w, h, Color.WHITE, null);
		g.dispose();
		return salida;
	}

	public static byte[] jpg(BufferedImage imagen, float calidad) {
		ImageWriter escritor = ImageIO.getImageWritersByFormatName("jpg").next();
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (var salida = ImageIO.createImageOutputStream(bytes)) {
			escritor.setOutput(salida);
			ImageWriteParam opciones = escritor.getDefaultWriteParam();
			opciones.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
			opciones.setCompressionQuality(calidad);
			escritor.write(null, new IIOImage(imagen, null, null), opciones);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		} finally {
			escritor.dispose();
		}
		return bytes.toByteArray();
	}
}

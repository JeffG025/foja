package com.foja.archivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.junit.jupiter.api.Test;

class PaginasTest {

	@Test
	void decideElTipoPorElContenido() throws IOException {
		assertThat(TipoArchivo.detectar(Files.readAllBytes(Path.of("../documentos/ajuste/01-harina.pdf")))).isEqualTo(TipoArchivo.PDF);
		assertThat(TipoArchivo.detectar(Files.readAllBytes(Path.of("../documentos/ajuste/07-super.jpg")))).isEqualTo(TipoArchivo.JPG);
		assertThat(TipoArchivo.detectar(Files.readAllBytes(Path.of("../documentos/cfdi/harina.xml")))).isEqualTo(TipoArchivo.XML);
		assertThatThrownBy(() -> TipoArchivo.detectar("MZ programa".getBytes())).hasMessage("archivo-tipo");
		assertThatThrownBy(() -> TipoArchivo.detectar(new byte[0])).hasMessage("archivo-tipo");
		assertThatThrownBy(() -> TipoArchivo.detectar("\0\0\0\u0018ftypheic".getBytes(StandardCharsets.ISO_8859_1))).hasMessage("archivo-heic");
	}

	@Test
	void convierteCadaPaginaDelPdf() throws IOException {
		var listo = Paginas.preparar(TipoArchivo.PDF, Files.readAllBytes(Path.of("../documentos/ajuste/12-insumos-dos-paginas.pdf")));
		assertThat(listo.paginas()).hasSize(2);
		BufferedImage pagina = ImageIO.read(new ByteArrayInputStream(listo.paginas().getFirst()));
		assertThat(pagina.getHeight()).isBetween(2198, 2202);
		assertThat(listo.palabras()).anyMatch(p -> p.pagina() == 1 && p.texto().equals("$13,071.69"));
	}

	@Test
	void rechazaPdfLargosDanadosOConClave() throws IOException {
		assertThatThrownBy(() -> Paginas.preparar(TipoArchivo.PDF, pdf(6, false))).hasMessage("demasiadas-paginas");
		assertThatThrownBy(() -> Paginas.preparar(TipoArchivo.PDF, pdf(1, true))).hasMessage("pdf-con-clave");
		assertThatThrownBy(() -> Paginas.preparar(TipoArchivo.PDF, "%PDF-1.7 roto".getBytes())).hasMessage("pdf-danado");
	}

	@Test
	void enderezaLaFotoYLeQuitaLaUbicacion() throws IOException {
		BufferedImage acostada = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
		var g = acostada.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, 100, 100);
		g.dispose();
		byte[] foto = conExif(Paginas.jpg(acostada, 0.95f), 6);
		assertThat(Orientacion.leer(foto)).isEqualTo(6);
		byte[] limpia = Paginas.preparar(TipoArchivo.JPG, foto).paginas().getFirst();
		BufferedImage derecha = ImageIO.read(new ByteArrayInputStream(limpia));
		assertThat(derecha.getWidth()).isEqualTo(100);
		assertThat(derecha.getHeight()).isEqualTo(200);
		// Con giro 6, lo que estaba a la izquierda queda arriba
		assertThat(new Color(derecha.getRGB(50, 20)).getRed()).isGreaterThan(200);
		assertThat(new Color(derecha.getRGB(50, 180)).getRed()).isLessThan(50);
		assertThat(new String(limpia, StandardCharsets.ISO_8859_1)).doesNotContain("Exif").doesNotContain("GPS");
	}

	@Test
	void rechazaUnaImagenEnormeSinAbrirla() throws IOException {
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "png", png);
		byte[] bomba = png.toByteArray();
		ByteBuffer.wrap(bomba).putInt(16, 60_000).putInt(20, 60_000);
		java.util.zip.CRC32 suma = new java.util.zip.CRC32();
		suma.update(bomba, 12, 17);
		ByteBuffer.wrap(bomba).putInt(29, (int) suma.getValue());
		assertThatThrownBy(() -> Paginas.preparar(TipoArchivo.PNG, bomba)).hasMessage("imagen-enorme");
	}

	@Test
	void unaImagenCortadaNoTruena() throws IOException {
		byte[] foto = Files.readAllBytes(Path.of("../documentos/ajuste/07-super.jpg"));
		assertThatThrownBy(() -> Paginas.preparar(TipoArchivo.JPG, Arrays.copyOf(foto, 40))).hasMessage("imagen-danada");
	}

	private static byte[] pdf(int paginas, boolean conClave) throws IOException {
		try (PDDocument pdf = new PDDocument()) {
			for (int i = 0; i < paginas; i++) {
				pdf.addPage(new PDPage());
			}
			if (conClave) {
				pdf.protect(new StandardProtectionPolicy("duena", "abrir", new AccessPermission()));
			}
			ByteArrayOutputStream salida = new ByteArrayOutputStream();
			pdf.save(salida);
			return salida.toByteArray();
		}
	}

	private static byte[] conExif(byte[] jpg, int giro) throws IOException {
		byte[] exif = ByteBuffer.allocate(32).put("Exif\0\0".getBytes()).put(new byte[] { 'M', 'M', 0, 42 }).putInt(8).putShort((short) 1)
				.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) giro).putShort((short) 0).array();
		ByteArrayOutputStream salida = new ByteArrayOutputStream();
		salida.write(jpg, 0, 2);
		salida.write(new byte[] { (byte) 0xFF, (byte) 0xE1, 0, (byte) (exif.length + 2) });
		salida.write(exif);
		salida.write(jpg, 2, jpg.length - 2);
		return salida.toByteArray();
	}
}

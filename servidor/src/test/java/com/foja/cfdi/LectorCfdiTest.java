package com.foja.cfdi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.foja.comprobar.Comprobador;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Impuesto;

class LectorCfdiTest {

	private static String ejemplo(String nombre) throws IOException {
		return Files.readString(Path.of("../documentos/cfdi", nombre));
	}

	private static DatosFactura leer(String xml) {
		return LectorCfdi.leer(xml.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void leeUnaFactura() throws IOException {
		DatosFactura d = leer(ejemplo("harina.xml"));
		assertThat(d.tipo()).isEqualTo("factura");
		assertThat(d.proveedor().idFiscal()).isEqualTo("HEA150203XX1");
		assertThat(d.receptor().nombre()).isEqualTo("Repostería Luna de Azúcar");
		assertThat(d.folio()).isEqualTo("A-1482");
		assertThat(d.uuid()).isEqualTo("3F2B6A10-7C41-4E8B-9D25-1A6E0C48B7F1");
		assertThat(d.fecha()).isEqualTo(LocalDate.parse("2026-11-12"));
		assertThat(d.total()).isEqualByComparingTo("3375.90");
		assertThat(d.conceptos()).hasSize(3);
	}

	@Test
	void separaLoTrasladadoDeLoRetenido() throws IOException {
		DatosFactura d = leer(ejemplo("honorarios.xml"));
		assertThat(d.impuestos()).filteredOn(Impuesto::retenido).extracting(Impuesto::nombre).containsExactly("ISR", "IVA");
		assertThat(d.impuestos().getFirst().tasa()).isEqualByComparingTo("16");
	}

	@Test
	void leeDolaresConSuTipoDeCambio() throws IOException {
		DatosFactura d = leer(ejemplo("software-usd.xml"));
		assertThat(d.moneda()).isEqualTo("USD");
		assertThat(d.tipoCambio()).isEqualByComparingTo("18.235");
	}

	@Test
	void reconoceNotasDeCreditoYPagos() throws IOException {
		assertThat(leer(ejemplo("nota-de-credito.xml")).tipo()).isEqualTo("nota_credito");
		DatosFactura pago = leer(ejemplo("pago.xml"));
		assertThat(pago.tipo()).isEqualTo("pago");
		assertThat(pago.moneda()).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = { "harina.xml", "honorarios.xml", "software-usd.xml", "nota-de-credito.xml" })
	void losEjemplosCuadran(String nombre) throws IOException {
		assertThat(Comprobador.revisar(leer(ejemplo(nombre)), LocalDate.parse("2026-12-24"))).isEmpty();
	}

	@Test
	void sumaLosImpuestosLocales() throws IOException {
		String xml = ejemplo("harina.xml").replace("<cfdi:Complemento>", "<cfdi:Complemento>"
				+ "<implocal:ImpuestosLocales xmlns:implocal=\"http://www.sat.gob.mx/implocal\" version=\"1.0\" TotaldeRetenciones=\"10.00\" TotaldeTraslados=\"30.00\">"
				+ "<implocal:TrasladosLocales ImpLocTrasladado=\"Hospedaje\" TasadeTraslado=\"3.00\" Importe=\"30.00\"/>"
				+ "<implocal:RetencionesLocales ImpLocRetenido=\"Cinco al millar\" TasadeRetencion=\"0.50\" Importe=\"10.00\"/>"
				+ "</implocal:ImpuestosLocales>");
		assertThat(leer(xml).impuestos()).contains(new Impuesto("Hospedaje", new BigDecimal("3.00"), new BigDecimal("30.00"), false),
				new Impuesto("Cinco al millar", new BigDecimal("0.50"), new BigDecimal("10.00"), true));
	}

	@Test
	void rechazaLaVersionAnterior() throws IOException {
		String xml = ejemplo("harina.xml").replace("cfd/4", "cfd/3").replace("Version=\"4.0\"", "Version=\"3.3\"");
		assertThatThrownBy(() -> leer(xml)).hasMessage("cfdi-version");
	}

	@Test
	void rechazaOtroXml() {
		assertThatThrownBy(() -> leer("<rss version=\"2.0\"/>")).hasMessage("xml-no-es-cfdi");
		assertThatThrownBy(() -> leer("<a><b></a>")).hasMessage("xml-invalido");
	}

	// Un XML con entidades podría leer archivos de la computadora
	@Test
	void noAbreArchivosAjenos() throws IOException {
		String xml = ejemplo("harina.xml").replace("?>\n", "?>\n<!DOCTYPE x [<!ENTITY robo SYSTEM \"file:///C:/Windows/win.ini\">]>\n");
		assertThatThrownBy(() -> leer(xml)).hasMessage("xml-invalido");
	}

	@Test
	void unImporteIlegibleNoTruena() throws IOException {
		String xml = ejemplo("harina.xml").replace("Total=\"3375.90\"", "Total=\"mucho\"");
		assertThatThrownBy(() -> leer(xml)).hasMessage("xml-invalido");
	}
}

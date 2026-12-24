package com.foja.ejemplos;

import java.math.BigDecimal;

import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Concepto;
import com.foja.modelo.DatosFactura.Impuesto;

// Escribe un CFDI 4.0 de ejemplo, con sello inventado
final class EscritorCfdi {

	private EscritorCfdi() {
	}

	static String escribir(DatosFactura d, String tipo, BigDecimal tipoCambio) {
		StringBuilder x = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!-- Ejemplo sin validez fiscal: empresas, RFC y sellos inventados -->\n");
		x.append("<cfdi:Comprobante xmlns:cfdi=\"http://www.sat.gob.mx/cfd/4\" xmlns:tfd=\"http://www.sat.gob.mx/TimbreFiscalDigital\" Version=\"4.0\"");
		String[] folio = d.folio().split("-", 2);
		if (folio.length == 2) {
			a(x, "Serie", folio[0]);
		}
		a(x, "Folio", folio[folio.length - 1]);
		a(x, "Fecha", d.fecha() + "T11:24:05");
		a(x, "Sello", "EJEMPLO");
		a(x, "NoCertificado", "00000000000000000000");
		a(x, "Certificado", "EJEMPLO");
		a(x, "SubTotal", d.subtotal());
		a(x, "Descuento", d.descuento());
		a(x, "Moneda", d.moneda());
		a(x, "TipoCambio", tipoCambio);
		a(x, "Total", d.total());
		a(x, "TipoDeComprobante", tipo);
		a(x, "Exportacion", "01");
		if (!tipo.equals("P")) {
			a(x, "FormaPago", "03");
			a(x, "MetodoPago", "PUE");
		}
		a(x, "LugarExpedicion", "40900");
		x.append(">\n  <cfdi:Emisor");
		a(x, "Rfc", d.proveedor().idFiscal());
		a(x, "Nombre", d.proveedor().nombre());
		a(x, "RegimenFiscal", "601");
		x.append("/>\n  <cfdi:Receptor");
		a(x, "Rfc", d.receptor().idFiscal());
		a(x, "Nombre", d.receptor().nombre());
		a(x, "DomicilioFiscalReceptor", "40900");
		a(x, "RegimenFiscalReceptor", "626");
		a(x, "UsoCFDI", tipo.equals("P") ? "CP01" : "G03");
		x.append("/>\n  <cfdi:Conceptos>\n");
		for (Concepto c : d.conceptos()) {
			x.append("    <cfdi:Concepto");
			a(x, "ClaveProdServ", "01010101");
			a(x, "Cantidad", c.cantidad());
			a(x, "ClaveUnidad", tipo.equals("P") ? "ACT" : "H87");
			a(x, "Unidad", c.unidad());
			a(x, "Descripcion", c.descripcion());
			a(x, "ValorUnitario", c.precio());
			a(x, "Importe", c.importe());
			a(x, "Descuento", c.descuento());
			a(x, "ObjetoImp", tipo.equals("P") ? "01" : "02");
			x.append("/>\n");
		}
		x.append("  </cfdi:Conceptos>\n");
		impuestos(x, d);
		x.append("  <cfdi:Complemento>\n    <tfd:TimbreFiscalDigital Version=\"1.1\"");
		a(x, "UUID", d.uuid());
		a(x, "FechaTimbrado", d.fecha() + "T11:24:39");
		a(x, "RfcProvCertif", "EJE010101XX0");
		a(x, "SelloCFD", "EJEMPLO");
		a(x, "NoCertificadoSAT", "00000000000000000000");
		a(x, "SelloSAT", "EJEMPLO");
		return x.append("/>\n  </cfdi:Complemento>\n</cfdi:Comprobante>\n").toString();
	}

	private static void impuestos(StringBuilder x, DatosFactura d) {
		if (d.impuestos().isEmpty()) {
			return;
		}
		x.append("  <cfdi:Impuestos");
		a(x, "TotalImpuestosRetenidos", suma(d, true));
		a(x, "TotalImpuestosTrasladados", suma(d, false));
		x.append(">\n");
		if (suma(d, true) != null) {
			x.append("    <cfdi:Retenciones>\n");
			for (Impuesto i : d.impuestos()) {
				if (i.retenido()) {
					x.append("      <cfdi:Retencion");
					a(x, "Impuesto", clave(i));
					a(x, "Importe", i.importe());
					x.append("/>\n");
				}
			}
			x.append("    </cfdi:Retenciones>\n");
		}
		x.append("    <cfdi:Traslados>\n");
		for (Impuesto i : d.impuestos()) {
			if (!i.retenido()) {
				x.append("      <cfdi:Traslado");
				a(x, "Base", d.subtotal());
				a(x, "Impuesto", clave(i));
				a(x, "TipoFactor", "Tasa");
				a(x, "TasaOCuota", i.tasa().movePointLeft(2).setScale(6));
				a(x, "Importe", i.importe());
				x.append("/>\n");
			}
		}
		x.append("    </cfdi:Traslados>\n  </cfdi:Impuestos>\n");
	}

	private static BigDecimal suma(DatosFactura d, boolean retenido) {
		return d.impuestos().stream().filter(i -> i.retenido() == retenido).map(Impuesto::importe)
				.reduce(BigDecimal::add).orElse(null);
	}

	private static String clave(Impuesto i) {
		return switch (i.nombre()) {
			case "ISR" -> "001";
			case "IVA" -> "002";
			default -> "003";
		};
	}

	private static void a(StringBuilder x, String nombre, Object valor) {
		if (valor != null) {
			String texto = valor instanceof BigDecimal n ? n.toPlainString() : valor.toString();
			x.append(' ').append(nombre).append("=\"").append(texto.replace("&", "&amp;").replace("\"", "&quot;")).append('"');
		}
	}
}

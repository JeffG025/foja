package com.foja.cfdi;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

import com.foja.error.Falla;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Concepto;
import com.foja.modelo.DatosFactura.Impuesto;
import com.foja.modelo.DatosFactura.Parte;

public final class LectorCfdi {

	private static final String CFDI = "http://www.sat.gob.mx/cfd/4";
	private static final String TIMBRE = "http://www.sat.gob.mx/TimbreFiscalDigital";
	private static final String LOCALES = "http://www.sat.gob.mx/implocal";

	private static final Map<String, String> TIPOS = Map.of("I", "factura", "E", "nota_credito", "P", "pago", "N",
			"nomina", "T", "traslado");
	private static final Map<String, String> IMPUESTOS = Map.of("001", "ISR", "002", "IVA", "003", "IEPS");

	private LectorCfdi() {
	}

	public static DatosFactura leer(byte[] xml) {
		Element raiz = abrir(xml);
		if (!"Comprobante".equals(raiz.getLocalName())) {
			throw new Falla("xml-no-es-cfdi");
		}
		if (!CFDI.equals(raiz.getNamespaceURI()) || !"4.0".equals(raiz.getAttribute("Version"))) {
			throw new Falla("cfdi-version");
		}
		try {
			return datos(raiz);
		} catch (RuntimeException e) {
			throw e instanceof Falla ? e : new Falla("xml-invalido");
		}
	}

	private static DatosFactura datos(Element raiz) {
		Element emisor = hijo(raiz, CFDI, "Emisor");
		Element receptor = hijo(raiz, CFDI, "Receptor");
		if (emisor == null || receptor == null) {
			throw new Falla("xml-invalido");
		}
		List<Concepto> conceptos = new ArrayList<>();
		for (Element c : hijos(hijo(raiz, CFDI, "Conceptos"), CFDI, "Concepto")) {
			conceptos.add(new Concepto(texto(c, "Descripcion"), numero(c, "Cantidad"),
					texto(c, "Unidad") != null ? texto(c, "Unidad") : texto(c, "ClaveUnidad"), numero(c, "ValorUnitario"),
					numero(c, "Importe"), numero(c, "Descuento")));
		}
		String fecha = texto(raiz, "Fecha");
		String moneda = texto(raiz, "Moneda");
		return new DatosFactura(TIPOS.getOrDefault(texto(raiz, "TipoDeComprobante"), "otro"),
				new Parte(texto(emisor, "Nombre"), texto(emisor, "Rfc")),
				new Parte(texto(receptor, "Nombre"), texto(receptor, "Rfc")), folio(raiz), uuid(raiz),
				LocalDate.parse(fecha.substring(0, 10)), fecha, "XXX".equals(moneda) ? null : moneda,
				numero(raiz, "TipoCambio"), numero(raiz, "SubTotal"), numero(raiz, "Descuento"), null,
				numero(raiz, "Total"), conceptos, impuestos(raiz));
	}

	private static List<Impuesto> impuestos(Element raiz) {
		List<Impuesto> lista = new ArrayList<>();
		Element nodo = hijo(raiz, CFDI, "Impuestos");
		for (Element t : hijos(hijo(nodo, CFDI, "Traslados"), CFDI, "Traslado")) {
			// Un concepto exento no trae importe
			if (numero(t, "Importe") != null) {
				lista.add(new Impuesto(IMPUESTOS.get(texto(t, "Impuesto")), porcentaje(t), numero(t, "Importe"), false));
			}
		}
		for (Element r : hijos(hijo(nodo, CFDI, "Retenciones"), CFDI, "Retencion")) {
			lista.add(new Impuesto(IMPUESTOS.get(texto(r, "Impuesto")), null, numero(r, "Importe"), true));
		}
		for (Element complemento : hijos(raiz, CFDI, "Complemento")) {
			Element locales = hijo(complemento, LOCALES, "ImpuestosLocales");
			for (Element t : hijos(locales, LOCALES, "TrasladosLocales")) {
				lista.add(new Impuesto(texto(t, "ImpLocTrasladado"), numero(t, "TasadeTraslado"), numero(t, "Importe"),
						false));
			}
			for (Element r : hijos(locales, LOCALES, "RetencionesLocales")) {
				lista.add(new Impuesto(texto(r, "ImpLocRetenido"), numero(r, "TasadeRetencion"), numero(r, "Importe"),
						true));
			}
		}
		return lista;
	}

	private static String folio(Element raiz) {
		String serie = texto(raiz, "Serie");
		String folio = texto(raiz, "Folio");
		return serie == null ? folio : folio == null ? serie : serie + "-" + folio;
	}

	private static String uuid(Element raiz) {
		for (Element complemento : hijos(raiz, CFDI, "Complemento")) {
			Element timbre = hijo(complemento, TIMBRE, "TimbreFiscalDigital");
			if (timbre != null) {
				return timbre.getAttribute("UUID").toUpperCase();
			}
		}
		return null;
	}

	private static BigDecimal porcentaje(Element traslado) {
		BigDecimal tasa = numero(traslado, "TasaOCuota");
		return tasa == null || !"Tasa".equals(texto(traslado, "TipoFactor")) ? null : tasa.movePointRight(2);
	}

	// Sin DOCTYPE no hay entidades externas ni expansiones que llenen la memoria
	private static Element abrir(byte[] xml) {
		try {
			DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
			fabrica.setNamespaceAware(true);
			fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
			fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
			fabrica.setXIncludeAware(false);
			fabrica.setExpandEntityReferences(false);
			var constructor = fabrica.newDocumentBuilder();
			constructor.setErrorHandler(new DefaultHandler());
			return constructor.parse(new ByteArrayInputStream(xml)).getDocumentElement();
		} catch (SAXException | IOException e) {
			throw new Falla("xml-invalido");
		} catch (ParserConfigurationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Element hijo(Element padre, String espacio, String nombre) {
		List<Element> todos = hijos(padre, espacio, nombre);
		return todos.isEmpty() ? null : todos.getFirst();
	}

	private static List<Element> hijos(Element padre, String espacio, String nombre) {
		List<Element> lista = new ArrayList<>();
		for (Node n = padre == null ? null : padre.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n instanceof Element e && nombre.equals(e.getLocalName()) && espacio.equals(e.getNamespaceURI())) {
				lista.add(e);
			}
		}
		return lista;
	}

	private static String texto(Element e, String atributo) {
		String valor = e.getAttribute(atributo).strip();
		return valor.isEmpty() ? null : valor;
	}

	private static BigDecimal numero(Element e, String atributo) {
		String valor = texto(e, atributo);
		return valor == null ? null : new BigDecimal(valor);
	}
}

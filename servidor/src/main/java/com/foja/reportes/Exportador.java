package com.foja.reportes;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class Exportador {

	record Tabla(String nombre, List<String> titulos, List<List<Object>> filas) {
	}

	// Una nota de crédito resta: así la columna se puede sumar tal cual
	private static final String SIGNO = "(CASE WHEN f.tipo = 'nota_credito' THEN -1 ELSE 1 END)";
	private static final String DE = " FROM factura f JOIN documento d ON d.id = f.documento_id ";
	private static final String CUALES = " WHERE f.revision = ANY (?) AND f.revision <> 'apartada' ";

	private static final Map<String, String> ESTADOS = Map.of("por_revisar", "Por revisar|Pending", "aprobada", "Aprobada|Approved",
			"rechazada", "Rechazada|Rejected");
	private static final Map<String, String> TIPOS = Map.of("factura", "Factura|Invoice", "ticket", "Ticket|Receipt", "nota_credito",
			"Nota de crédito|Credit note", "otro", "Otro|Other");
	private static final Map<String, String> CATEGORIAS = Map.of("ingredientes", "Ingredientes|Ingredients", "empaque", "Empaque|Packaging",
			"equipo", "Equipo|Equipment", "servicios", "Servicios|Services", "honorarios", "Honorarios|Professional fees", "publicidad",
			"Publicidad|Advertising", "transporte", "Transporte|Transport", "oficina", "Oficina|Office", "comidas", "Comidas|Meals", "otros",
			"Otros|Other");

	private final JdbcClient bd;

	Exportador(JdbcClient bd) {
		this.bd = bd;
	}

	public byte[] excel(boolean todas, boolean ingles) {
		try (XSSFWorkbook libro = new XSSFWorkbook()) {
			hoja(libro, facturas(todas, ingles));
			hoja(libro, conceptos(todas, ingles));
			hoja(libro, impuestos(todas, ingles));
			ByteArrayOutputStream salida = new ByteArrayOutputStream();
			libro.write(salida);
			return salida.toByteArray();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public byte[] csv(boolean todas, boolean ingles) {
		Tabla t = facturas(todas, ingles);
		StringBuilder salida = new StringBuilder("\uFEFF").append(linea(List.copyOf(t.titulos())));
		t.filas().forEach(f -> salida.append(linea(f)));
		return salida.toString().getBytes(StandardCharsets.UTF_8);
	}

	private Tabla facturas(boolean todas, boolean en) {
		List<String> titulos = en
				? List.of("Id", "Status", "Type", "Date", "Supplier", "Supplier tax ID", "Customer", "Number", "UUID", "Category", "Currency",
						"Subtotal", "Discount", "Other charges", "Taxes", "Withheld", "Total", "File")
				: List.of("Id", "Estado", "Tipo", "Fecha", "Proveedor", "RFC o tax ID", "Receptor", "Folio", "UUID", "Categoría", "Moneda",
						"Subtotal", "Descuento", "Otros cargos", "Impuestos", "Retenciones", "Total", "Archivo");
		String sql = "SELECT d.id, f.revision, f.tipo, f.fecha, f.proveedor, f.proveedor_fiscal, f.receptor, f.folio, f.uuid, f.categoria, f.moneda, "
				+ "f.subtotal * " + SIGNO + ", f.descuento * " + SIGNO + ", f.otros_cargos * " + SIGNO + ", "
				+ "(SELECT sum(importe) FROM impuesto i WHERE i.factura_id = f.id AND NOT retenido) * " + SIGNO + ", "
				+ "(SELECT sum(importe) FROM impuesto i WHERE i.factura_id = f.id AND retenido) * " + SIGNO + ", f.total * " + SIGNO
				+ ", d.nombre" + DE + CUALES + "ORDER BY f.fecha NULLS LAST, d.id";
		return new Tabla(en ? "Invoices" : "Facturas", titulos, traducir(filas(sql, todas, titulos.size()), en, Map.of(1, ESTADOS, 2, TIPOS, 9, CATEGORIAS)));
	}

	private Tabla conceptos(boolean todas, boolean en) {
		List<String> titulos = en
				? List.of("Id", "Date", "Supplier", "Number", "Line", "Description", "Quantity", "Unit price", "Amount", "Currency", "Category")
				: List.of("Id", "Fecha", "Proveedor", "Folio", "Renglón", "Descripción", "Cantidad", "Precio", "Importe", "Moneda", "Categoría");
		String sql = "SELECT d.id, f.fecha, f.proveedor, f.folio, c.orden + 1, c.descripcion, c.cantidad, c.precio, c.importe * " + SIGNO
				+ ", f.moneda, f.categoria" + DE + "JOIN concepto c ON c.factura_id = f.id" + CUALES + "ORDER BY f.fecha NULLS LAST, d.id, c.orden";
		return new Tabla(en ? "Line items" : "Conceptos", titulos, traducir(filas(sql, todas, titulos.size()), en, Map.of(10, CATEGORIAS)));
	}

	private Tabla impuestos(boolean todas, boolean en) {
		List<String> titulos = en ? List.of("Id", "Date", "Supplier", "Number", "Tax", "Rate %", "Withheld", "Amount", "Currency")
				: List.of("Id", "Fecha", "Proveedor", "Folio", "Impuesto", "Tasa %", "Retenido", "Importe", "Moneda");
		String sql = "SELECT d.id, f.fecha, f.proveedor, f.folio, i.nombre, i.tasa, CASE WHEN i.retenido THEN '" + (en ? "yes" : "sí")
				+ "' ELSE 'no' END, i.importe * " + SIGNO + ", f.moneda" + DE + "JOIN impuesto i ON i.factura_id = f.id" + CUALES
				+ "ORDER BY f.fecha NULLS LAST, d.id, i.orden";
		return new Tabla(en ? "Taxes" : "Impuestos", titulos, filas(sql, todas, titulos.size()));
	}

	private List<List<Object>> filas(String sql, boolean todas, int columnas) {
		String[] cuales = todas ? new String[] { "por_revisar", "aprobada", "rechazada" } : new String[] { "aprobada" };
		return bd.sql(sql).param(cuales).query((r, n) -> fila(r, columnas)).list();
	}

	// Las categorías que escribió el usuario no están en la lista y salen tal cual
	private static List<List<Object>> traducir(List<List<Object>> filas, boolean en, Map<Integer, Map<String, String>> columnas) {
		filas.forEach(f -> columnas.forEach((c, textos) -> {
			if (f.get(c) instanceof String clave && textos.containsKey(clave)) {
				f.set(c, textos.get(clave).split("\\|")[en ? 1 : 0]);
			}
		}));
		return filas;
	}

	private static List<Object> fila(ResultSet r, int columnas) throws SQLException {
		List<Object> fila = new java.util.ArrayList<>();
		for (int i = 1; i <= columnas; i++) {
			Object valor = r.getObject(i);
			fila.add(valor instanceof java.sql.Date f ? f.toLocalDate() : valor);
		}
		return fila;
	}

	private static void hoja(XSSFWorkbook libro, Tabla t) {
		XSSFSheet hoja = libro.createSheet(t.nombre());
		CellStyle titulo = libro.createCellStyle();
		XSSFFont negrita = libro.createFont();
		negrita.setBold(true);
		titulo.setFont(negrita);
		CellStyle fecha = libro.createCellStyle();
		fecha.setDataFormat(libro.createDataFormat().getFormat("yyyy-mm-dd"));
		CellStyle dinero = libro.createCellStyle();
		dinero.setDataFormat(libro.createDataFormat().getFormat("#,##0.00####"));
		Row cabeza = hoja.createRow(0);
		int[] anchos = new int[t.titulos().size()];
		for (int c = 0; c < t.titulos().size(); c++) {
			Cell celda = cabeza.createCell(c);
			celda.setCellValue(t.titulos().get(c));
			celda.setCellStyle(titulo);
			anchos[c] = t.titulos().get(c).length();
		}
		for (int n = 0; n < t.filas().size(); n++) {
			Row fila = hoja.createRow(n + 1);
			for (int c = 0; c < anchos.length; c++) {
				Object valor = t.filas().get(n).get(c);
				if (valor == null) {
					continue;
				}
				Cell celda = fila.createCell(c);
				switch (valor) {
					case BigDecimal b -> {
						celda.setCellValue(b.doubleValue());
						celda.setCellStyle(dinero);
					}
					case Number b -> celda.setCellValue(b.doubleValue());
					case LocalDate f -> {
						celda.setCellValue(f);
						celda.setCellStyle(fecha);
					}
					default -> celda.setCellValue(valor.toString());
				}
				anchos[c] = Math.max(anchos[c], valor instanceof BigDecimal ? 12 : valor.toString().length());
			}
		}
		for (int c = 0; c < anchos.length; c++) {
			hoja.setColumnWidth(c, Math.min(60, anchos[c] + 2) * 256);
		}
		hoja.createFreezePane(0, 1);
		hoja.setAutoFilter(new CellRangeAddress(0, Math.max(1, t.filas().size()), 0, anchos.length - 1));
	}

	private static String linea(List<?> valores) {
		return valores.stream().map(Exportador::celda).collect(Collectors.joining(",", "", "\r\n"));
	}

	static String celda(Object valor) {
		if (valor == null) {
			return "";
		}
		if (valor instanceof BigDecimal b) {
			BigDecimal corto = b.stripTrailingZeros();
			return (corto.scale() < 2 ? corto.setScale(2) : corto).toPlainString();
		}
		String texto = valor.toString();
		// Excel ejecuta como fórmula lo que empieza así
		if (valor instanceof String && !texto.isEmpty() && "=+-@\t\r".indexOf(texto.charAt(0)) >= 0) {
			texto = "'" + texto;
		}
		return texto.matches("(?s).*[\",\r\n].*") ? "\"" + texto.replace("\"", "\"\"") + "\"" : texto;
	}
}

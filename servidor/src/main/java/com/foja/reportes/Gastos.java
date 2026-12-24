package com.foja.reportes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

// Solo cuenta facturas aprobadas, y cada moneda por su lado
@Component
public class Gastos {

	public record Grupo(String nombre, BigDecimal total, int facturas) {
	}

	public record PorMoneda(String moneda, BigDecimal total, int facturas, List<Grupo> meses, List<Grupo> categorias, List<Grupo> proveedores) {
	}

	public record Resumen(List<PorMoneda> monedas, int porRevisar) {
	}

	private static final String TOTAL = "sum(CASE WHEN tipo = 'nota_credito' THEN -total ELSE total END) AS total, count(*) AS facturas";
	private static final String DONDE = " FROM factura WHERE revision = 'aprobada' AND moneda = :moneda AND fecha BETWEEN :desde AND :hasta ";

	private final JdbcClient bd;

	Gastos(JdbcClient bd) {
		this.bd = bd;
	}

	public Resumen resumen(LocalDate desde, LocalDate hasta) {
		LocalDate a = desde == null ? LocalDate.of(1900, 1, 1) : desde;
		LocalDate b = hasta == null ? LocalDate.of(2999, 1, 1) : hasta;
		List<PorMoneda> monedas = bd
				.sql("SELECT moneda FROM factura WHERE revision = 'aprobada' AND fecha BETWEEN ? AND ? GROUP BY moneda ORDER BY count(*) DESC, moneda")
				.param(a).param(b).query(String.class).list().stream().map(m -> porMoneda(m, a, b)).toList();
		int porRevisar = bd.sql("SELECT count(*) FROM factura WHERE revision = 'por_revisar'").query(Integer.class).single();
		return new Resumen(monedas, porRevisar);
	}

	private PorMoneda porMoneda(String moneda, LocalDate desde, LocalDate hasta) {
		Grupo todo = grupos("'todo'", "", moneda, desde, hasta).getFirst();
		return new PorMoneda(moneda, todo.total(), todo.facturas(),
				grupos("to_char(fecha, 'YYYY-MM')", "ORDER BY 1", moneda, desde, hasta),
				grupos("categoria", "ORDER BY 2 DESC", moneda, desde, hasta),
				// El mismo proveedor puede venir escrito distinto: se junta por su RFC
				grupos("max(proveedor)", "GROUP BY coalesce(proveedor_fiscal, lower(proveedor)) ORDER BY 2 DESC LIMIT 10", moneda, desde, hasta));
	}

	private List<Grupo> grupos(String que, String orden, String moneda, LocalDate desde, LocalDate hasta) {
		String agrupar = orden.startsWith("GROUP") || orden.isEmpty() ? orden : "GROUP BY 1 " + orden;
		return bd.sql("SELECT " + que + " AS nombre, " + TOTAL + DONDE + agrupar).param("moneda", moneda).param("desde", desde)
				.param("hasta", hasta).query((r, n) -> new Grupo(r.getString(1), r.getBigDecimal(2), r.getInt(3))).list();
	}
}

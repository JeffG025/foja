package com.foja.documentos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.foja.modelo.Aviso;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Concepto;
import com.foja.modelo.DatosFactura.Impuesto;
import com.foja.modelo.DatosFactura.Parte;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@NoArgsConstructor
public class Factura {

	public static final String POR_REVISAR = "por_revisar";
	public static final String APROBADA = "aprobada";
	public static final String RECHAZADA = "rechazada";
	public static final String APARTADA = "apartada";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	private Long documentoId;
	private String tipo;
	private String proveedor;
	private String proveedorFiscal;
	private String receptor;
	private String receptorFiscal;
	private String folio;
	private String uuid;
	private LocalDate fecha;
	private String fechaImpresa;
	private String moneda;
	private BigDecimal tipoCambio;
	private BigDecimal subtotal;
	private BigDecimal descuento;
	private BigDecimal otrosCargos;
	private BigDecimal total;
	@Setter
	private String revision = POR_REVISAR;
	@Setter
	private String categoria;

	@ElementCollection
	@CollectionTable(name = "concepto", joinColumns = @JoinColumn(name = "factura_id"))
	@OrderColumn(name = "orden")
	private List<Renglon> conceptos = new ArrayList<>();

	@ElementCollection
	@CollectionTable(name = "impuesto", joinColumns = @JoinColumn(name = "factura_id"))
	@OrderColumn(name = "orden")
	private List<RenglonImpuesto> impuestos = new ArrayList<>();

	@ElementCollection
	@CollectionTable(name = "aviso", joinColumns = @JoinColumn(name = "factura_id"))
	@OrderColumn(name = "orden")
	private List<RenglonAviso> avisos = new ArrayList<>();

	Factura(Long documentoId, DatosFactura datos) {
		this.documentoId = documentoId;
		poner(datos);
		if (!datos.esGasto()) {
			revision = APARTADA;
		}
	}

	void poner(DatosFactura d) {
		tipo = d.tipo();
		proveedor = d.proveedor().nombre();
		proveedorFiscal = d.proveedor().idFiscal();
		receptor = d.receptor().nombre();
		receptorFiscal = d.receptor().idFiscal();
		folio = d.folio();
		uuid = d.uuid();
		fecha = d.fecha();
		fechaImpresa = d.fechaImpresa();
		moneda = d.moneda();
		tipoCambio = d.tipoCambio();
		subtotal = d.subtotal();
		descuento = d.descuento();
		otrosCargos = d.otrosCargos();
		total = d.total();
		conceptos.clear();
		d.conceptos().forEach(c -> conceptos.add(new Renglon(c.descripcion(), c.cantidad(), c.unidad(), c.precio(), c.importe(), c.descuento())));
		impuestos.clear();
		d.impuestos().forEach(i -> impuestos.add(new RenglonImpuesto(i.nombre(), i.tasa(), i.importe(), i.retenido())));
	}

	void avisar(List<Aviso> nuevos) {
		avisos.clear();
		nuevos.forEach(a -> avisos.add(new RenglonAviso(a.codigo(), a.campo(), a.gravedad(), a.datos())));
	}

	List<Aviso> leerAvisos() {
		return avisos.stream().map(a -> new Aviso(a.codigo, a.campo, a.gravedad, a.datos)).toList();
	}

	boolean conErrores() {
		return avisos.stream().anyMatch(a -> "error".equals(a.gravedad));
	}

	public DatosFactura datos() {
		return new DatosFactura(tipo, new Parte(proveedor, proveedorFiscal), new Parte(receptor, receptorFiscal), folio, uuid,
				fecha, fechaImpresa, moneda, tipoCambio, subtotal, descuento, otrosCargos, total,
				conceptos.stream().map(c -> new Concepto(c.descripcion, c.cantidad, c.unidad, c.precio, c.importe, c.descuento)).toList(),
				impuestos.stream().map(i -> new Impuesto(i.nombre, i.tasa, i.importe, i.retenido)).toList());
	}

	@Embeddable
	@NoArgsConstructor
	@AllArgsConstructor
	static class Renglon {
		private String descripcion;
		private BigDecimal cantidad;
		private String unidad;
		private BigDecimal precio;
		private BigDecimal importe;
		private BigDecimal descuento;
	}

	@Embeddable
	@NoArgsConstructor
	@AllArgsConstructor
	static class RenglonImpuesto {
		private String nombre;
		private BigDecimal tasa;
		private BigDecimal importe;
		private boolean retenido;
	}

	@Embeddable
	@NoArgsConstructor
	@AllArgsConstructor
	static class RenglonAviso {
		private String codigo;
		private String campo;
		private String gravedad;
		@JdbcTypeCode(SqlTypes.JSON)
		private Map<String, String> datos;
	}
}

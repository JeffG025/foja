package com.foja.documentos;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.foja.ajustes.Ajustes;
import com.foja.archivos.Almacen;
import com.foja.archivos.Huella;
import com.foja.archivos.Paginas;
import com.foja.archivos.TipoArchivo;
import com.foja.cfdi.LectorCfdi;
import com.foja.config.Json;
import com.foja.error.Falla;
import com.foja.ia.LectorGemini;
import com.foja.ia.LectorIA;
import com.foja.modelo.Aviso;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.DatosFactura.Concepto;
import com.foja.modelo.DatosFactura.Impuesto;
import com.foja.modelo.DatosFactura.Parte;
import com.foja.modelo.Palabra;

@Service
public class ServicioDocumentos {

	private static final long MAXIMO_EN_ESPERA = 200;
	private static final BigDecimal TOPE = new BigDecimal("1000000000000");

	public record Recibido(String nombre, Long id, boolean repetido, String codigo) {
	}

	public record Fila(long id, String nombre, String tipo, int paginas, String estado, String motivo, Instant creado, String clase,
			String proveedor, String folio, LocalDate fecha, String moneda, BigDecimal total, String categoria, String revision,
			int errores, int dudas) {
	}

	public record Entrada(String campo, String antes, String despues, String nota, Instant creado) {
	}

	public record Origen(String origen, String modelo, String instrucciones, int tokensEntrada, int tokensSalida, int milisegundos) {
	}

	public record Detalle(long id, String nombre, String tipo, int paginas, String estado, String motivo, Instant creado,
			DatosFactura datos, String categoria, String revision, List<Aviso> avisos, List<Entrada> historial,
			Map<String, List<Palabra>> lugares, Origen lectura) {
	}

	private final RepositorioDocumentos documentos;
	private final RepositorioLecturas lecturas;
	private final RepositorioFacturas facturas;
	private final RepositorioCambios cambios;
	private final Revisor revisor;
	private final Proveedores proveedores;
	private final Almacen almacen;
	private final Ajustes ajustes;
	private final JdbcClient bd;
	private final Clock reloj;
	private final TransactionTemplate transaccion;

	ServicioDocumentos(RepositorioDocumentos documentos, RepositorioLecturas lecturas, RepositorioFacturas facturas,
			RepositorioCambios cambios, Revisor revisor, Proveedores proveedores, Almacen almacen, Ajustes ajustes, JdbcClient bd,
			Clock reloj, TransactionTemplate transaccion) {
		this.documentos = documentos;
		this.lecturas = lecturas;
		this.facturas = facturas;
		this.cambios = cambios;
		this.revisor = revisor;
		this.proveedores = proveedores;
		this.almacen = almacen;
		this.ajustes = ajustes;
		this.bd = bd;
		this.reloj = reloj;
		this.transaccion = transaccion;
	}

	// Un archivo malo no detiene a los demás: cada uno responde por separado
	public Recibido recibir(String nombre, byte[] contenido) {
		String corto = nombreLimpio(nombre);
		try {
			String huella = Huella.de(contenido);
			Optional<Documento> ya = documentos.findByHuella(huella);
			if (ya.isPresent()) {
				return new Recibido(corto, ya.get().getId(), true, null);
			}
			return new Recibido(corto, guardar(corto, huella, contenido), false, null);
		} catch (DataIntegrityViolationException e) {
			// Dos pestañas subieron lo mismo a la vez
			return documentos.findByHuella(Huella.de(contenido)).map(d -> new Recibido(corto, d.getId(), true, null)).orElseThrow(() -> e);
		} catch (Falla e) {
			return new Recibido(corto, null, false, e.codigo());
		}
	}

	private Long guardar(String nombre, String huella, byte[] contenido) {
		TipoArchivo tipo = TipoArchivo.detectar(contenido);
		Documento documento = new Documento(nombre, tipo.codigo(), huella, Instant.now(reloj));
		if (tipo == TipoArchivo.XML) {
			DatosFactura datos = LectorCfdi.leer(contenido);
			return transaccion.execute(t -> {
				documentos.save(documento);
				anotar(documento, datos, "cfdi", new LectorIA.Lectura(Json.MAPPER.writeValueAsString(datos), datos, null, 0, 0, 0));
				almacen.guardarOriginal(documento.getId(), contenido);
				return documento.getId();
			});
		}
		if (documentos.countByEstado(Documento.EN_ESPERA) >= MAXIMO_EN_ESPERA) {
			throw new Falla("cola-llena");
		}
		Paginas.Preparado listo = Paginas.preparar(tipo, contenido);
		return transaccion.execute(t -> {
			documento.setPaginas(listo.paginas().size());
			documento.setPalabras(listo.palabras().isEmpty() ? null : Json.MAPPER.writeValueAsString(listo.palabras()));
			documentos.save(documento);
			almacen.guardarPaginas(documento.getId(), listo.paginas());
			if (tipo == TipoArchivo.PDF) {
				almacen.guardarOriginal(documento.getId(), contenido);
			}
			return documento.getId();
		});
	}

	@Transactional
	public void terminar(long id, String origen, LectorIA.Lectura lectura) {
		// Pudo borrarse mientras se leía
		documentos.findById(id).ifPresent(d -> anotar(d, lectura.datos(), origen, lectura));
	}

	private void anotar(Documento d, DatosFactura datos, String origen, LectorIA.Lectura l) {
		String instrucciones = "gemini".equals(origen) ? LectorGemini.INSTRUCCIONES : null;
		lecturas.save(new Lectura(null, d.getId(), origen, l.modelo(), instrucciones, l.respuesta(), l.tokensEntrada(),
				l.tokensSalida(), l.milisegundos(), Instant.now(reloj)));
		Factura f = new Factura(d.getId(), datos);
		f.setCategoria(proveedores.categoria(datos.proveedor()));
		facturas.saveAndFlush(f);
		d.pasar(Documento.LEIDO, null);
		revisor.revisar(f);
		revisor.revisarParecidas(f);
	}

	public List<Fila> listar() {
		return bd.sql("""
				SELECT d.id, d.nombre, d.tipo, d.paginas, d.estado, d.motivo, d.creado, f.tipo AS clase, f.proveedor, f.folio, f.fecha,
				       f.moneda, f.total, f.categoria, f.revision,
				       (SELECT count(*) FROM aviso a WHERE a.factura_id = f.id AND a.gravedad = 'error') AS errores,
				       (SELECT count(*) FROM aviso a WHERE a.factura_id = f.id AND a.gravedad = 'duda') AS dudas
				FROM documento d LEFT JOIN factura f ON f.documento_id = d.id
				ORDER BY d.id DESC LIMIT 1000""").query((r, n) -> new Fila(r.getLong("id"), r.getString("nombre"), r.getString("tipo"),
				r.getInt("paginas"), r.getString("estado"), r.getString("motivo"), r.getTimestamp("creado").toInstant(),
				r.getString("clase"), r.getString("proveedor"), r.getString("folio"), r.getObject("fecha", LocalDate.class),
				r.getString("moneda"), r.getBigDecimal("total"), r.getString("categoria"), r.getString("revision"),
				r.getInt("errores"), r.getInt("dudas"))).list();
	}

	@Transactional(readOnly = true)
	public Detalle ver(long id) {
		Documento d = documentos.findById(id).orElseThrow(ServicioDocumentos::noExiste);
		Optional<Factura> f = facturas.findByDocumentoId(id);
		DatosFactura datos = f.map(Factura::datos).orElse(null);
		Origen origen = lecturas.findFirstByDocumentoIdOrderByIdDesc(id).map(l -> new Origen(l.getOrigen(), l.getModelo(),
				l.getInstrucciones(), l.getTokensEntrada(), l.getTokensSalida(), l.getMilisegundos())).orElse(null);
		return new Detalle(id, d.getNombre(), d.getTipo(), d.getPaginas(), d.getEstado(), d.getMotivo(), d.getCreado(), datos,
				f.map(Factura::getCategoria).orElse(null), f.map(Factura::getRevision).orElse(null),
				f.map(Factura::leerAvisos).orElse(List.of()),
				f.map(x -> cambios.findByFacturaIdOrderById(x.getId()).stream()
						.map(c -> new Entrada(c.getCampo(), c.getAntes(), c.getDespues(), c.getNota(), c.getCreado())).toList())
						.orElse(List.of()),
				datos == null ? Map.of() : Revisor.testigo(d).ubicar(datos), origen);
	}

	@Transactional
	public Detalle corregir(long id, DatosFactura nuevos, String categoria) {
		Factura f = editable(id);
		DatosFactura antes = f.datos();
		DatosFactura limpios = limpiar(antes, nuevos);
		for (var d : Diferencias.entre(antes, limpios)) {
			apuntar(f, d.campo(), d.antes(), d.despues(), null);
		}
		String nueva = categoria == null || categoria.isBlank() ? null : categoria;
		if (nueva != null && !ajustes.categorias().contains(nueva)) {
			throw new Falla("datos-invalidos");
		}
		if (!Objects.equals(nueva, f.getCategoria())) {
			apuntar(f, "categoria", f.getCategoria(), nueva, null);
			f.setCategoria(nueva);
		}
		f.poner(limpios);
		facturas.flush();
		revisor.revisar(f);
		revisor.revisarParecidas(f);
		facturas.flush();
		return ver(id);
	}

	@Transactional
	public Detalle decidir(long id, String decision, String nota) {
		Factura f = facturas.findByDocumentoId(id).orElseThrow(ServicioDocumentos::noExiste);
		String motivo = nota == null || nota.isBlank() ? null : cortar(nota.strip(), 500);
		if (!List.of(Factura.APROBADA, Factura.RECHAZADA, Factura.POR_REVISAR).contains(decision)
				|| Factura.APARTADA.equals(f.getRevision())) {
			throw new Falla("decision-invalida");
		}
		if (f.getRevision().equals(decision)) {
			return ver(id);
		}
		if (Factura.APROBADA.equals(decision)) {
			// Se revisa otra vez al aprobar: pudo llegar una repetida después
			revisor.revisar(f);
			if (f.conErrores() && motivo == null) {
				throw new Falla("falta-motivo", HttpStatus.CONFLICT);
			}
			if (f.getTotal() == null || f.getMoneda() == null || f.getFecha() == null) {
				throw new Falla("faltan-datos", HttpStatus.CONFLICT);
			}
			proveedores.recordar(f.datos().proveedor(), f.getCategoria());
			categorizarPendientes(f);
		}
		apuntar(f, "revision", f.getRevision(), decision, motivo);
		f.setRevision(decision);
		facturas.flush();
		revisor.revisarParecidas(f);
		facturas.flush();
		return ver(id);
	}

	// Al subir varias juntas, las que aún esperan del mismo proveedor toman su categoría
	private void categorizarPendientes(Factura aprobada) {
		String clave = Proveedores.clave(aprobada.datos().proveedor());
		if (aprobada.getCategoria() == null || clave.isEmpty()) {
			return;
		}
		facturas.findByRevisionAndCategoriaIsNull(Factura.POR_REVISAR).stream()
				.filter(f -> clave.equals(Proveedores.clave(f.datos().proveedor())))
				.forEach(f -> f.setCategoria(aprobada.getCategoria()));
	}

	@Transactional
	public Detalle releer(long id) {
		Documento d = documentos.findById(id).orElseThrow(ServicioDocumentos::noExiste);
		if ("xml".equals(d.getTipo()) || Documento.LEYENDO.equals(d.getEstado())) {
			throw new Falla("no-editable", HttpStatus.CONFLICT);
		}
		facturas.findByDocumentoId(id).ifPresent(f -> {
			if (!Factura.POR_REVISAR.equals(f.getRevision())) {
				throw new Falla("no-editable", HttpStatus.CONFLICT);
			}
			quitar(f);
		});
		d.pasar(Documento.EN_ESPERA, null);
		return ver(id);
	}

	@Transactional
	public void borrar(long id) {
		Documento d = documentos.findById(id).orElseThrow(ServicioDocumentos::noExiste);
		facturas.findByDocumentoId(id).ifPresent(this::quitar);
		documentos.delete(d);
		documentos.flush();
		almacen.borrar(id);
	}

	private void quitar(Factura f) {
		var senalan = facturas.queSenalanA(f.getDocumentoId().toString());
		facturas.delete(f);
		facturas.flush();
		facturas.findAllById(senalan).forEach(revisor::revisar);
	}

	private Factura editable(long id) {
		Factura f = facturas.findByDocumentoId(id).orElseThrow(ServicioDocumentos::noExiste);
		if (!Factura.POR_REVISAR.equals(f.getRevision())) {
			throw new Falla("no-editable", HttpStatus.CONFLICT);
		}
		return f;
	}

	private void apuntar(Factura f, String campo, String antes, String despues, String nota) {
		cambios.save(new Cambio(null, f.getId(), campo, antes, despues, nota, Instant.now(reloj)));
	}

	// La fecha impresa y el tipo de cambio no se editan: se conservan los leídos
	private static DatosFactura limpiar(DatosFactura antes, DatosFactura n) {
		if (n == null || n.conceptos().size() > 200 || n.impuestos().size() > 20) {
			throw new Falla("datos-invalidos");
		}
		String tipo = List.of("factura", "ticket", "nota_credito", "otro").contains(n.tipo()) ? n.tipo() : antes.tipo();
		String moneda = texto(n.moneda());
		if (moneda != null && !moneda.matches("[A-Z]{3}")) {
			throw new Falla("datos-invalidos");
		}
		return new DatosFactura(tipo, new Parte(texto(n.proveedor().nombre()), texto(n.proveedor().idFiscal())),
				new Parte(texto(n.receptor().nombre()), texto(n.receptor().idFiscal())), texto(n.folio()), texto(n.uuid()), n.fecha(),
				antes.fechaImpresa(), moneda, antes.tipoCambio(), numero(n.subtotal()), numero(n.descuento()), numero(n.otrosCargos()),
				numero(n.total()),
				n.conceptos().stream().map(c -> new Concepto(texto(c.descripcion()), numero(c.cantidad()), texto(c.unidad()),
						numero(c.precio()), numero(c.importe()), numero(c.descuento()))).toList(),
				n.impuestos().stream().map(i -> new Impuesto(texto(i.nombre()), numero(i.tasa()), numero(i.importe()), i.retenido())).toList());
	}

	private static String texto(String valor) {
		return valor == null || valor.isBlank() ? null : cortar(valor.replaceAll("\\p{Cntrl}", " ").strip(), 300);
	}

	private static BigDecimal numero(BigDecimal valor) {
		if (valor != null && (valor.scale() > 6 || valor.abs().compareTo(TOPE) >= 0)) {
			throw new Falla("datos-invalidos");
		}
		return valor;
	}

	private static String nombreLimpio(String nombre) {
		String corto = nombre == null ? "" : nombre.replaceAll(".*[/\\\\]", "").replaceAll("[\\p{Cntrl}\\p{Cf}]", "").strip();
		return corto.isEmpty() ? "documento" : cortar(corto, 200);
	}

	private static String cortar(String texto, int largo) {
		return texto.length() > largo ? texto.substring(0, largo) : texto;
	}

	private static Falla noExiste() {
		return new Falla("no-existe", HttpStatus.NOT_FOUND);
	}
}

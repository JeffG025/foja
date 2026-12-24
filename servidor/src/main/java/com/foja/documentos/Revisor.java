package com.foja.documentos;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.foja.ajustes.Ajustes;
import com.foja.ajustes.Ajustes.NegocioCambiado;
import com.foja.comprobar.Comprobador;
import com.foja.comprobar.Testigo;
import com.foja.config.Json;
import com.foja.modelo.Aviso;
import com.foja.modelo.DatosFactura;
import com.foja.modelo.Palabra;

import tools.jackson.core.type.TypeReference;

// Junta todos los avisos de una factura: cuentas, texto del PDF, repetidas y a nombre de quién va
@Component
class Revisor {

	private final RepositorioFacturas facturas;
	private final RepositorioDocumentos documentos;
	private final RepositorioCambios cambios;
	private final Ajustes ajustes;
	private final Clock reloj;

	Revisor(RepositorioFacturas facturas, RepositorioDocumentos documentos, RepositorioCambios cambios, Ajustes ajustes, Clock reloj) {
		this.facturas = facturas;
		this.documentos = documentos;
		this.cambios = cambios;
		this.ajustes = ajustes;
		this.reloj = reloj;
	}

	void revisar(Factura f) {
		DatosFactura datos = f.datos();
		Documento documento = documentos.findById(f.getDocumentoId()).orElseThrow();
		List<Aviso> avisos = new ArrayList<>(Comprobador.revisar(datos, LocalDate.now(reloj)));
		// Lo que corrigió una persona ya no necesita testigo
		var corregidos = cambios.findByFacturaIdOrderById(f.getId()).stream().map(Cambio::getCampo).collect(Collectors.toSet());
		testigo(documento).revisar(datos).stream().filter(a -> !corregidos.contains(a.campo())).forEach(avisos::add);
		if (datos.esGasto()) {
			repetida(f, documento, avisos);
			ajena(datos, avisos);
		}
		f.avisar(avisos);
	}

	@EventListener
	@Transactional
	void alCambiarElNegocio(NegocioCambiado aviso) {
		facturas.findByRevision(Factura.POR_REVISAR).forEach(this::revisar);
	}

	// Al cambiar o borrar una factura, las que la tenían como repetida se vuelven a revisar
	void revisarParecidas(Factura f) {
		var ids = new TreeSet<>(facturas.queSenalanA(f.getDocumentoId().toString()));
		facturas.parecidas(f.getId(), f.getUuid(), f.getFolio(), f.getTotal()).forEach(p -> ids.add(p.getId()));
		ids.remove(f.getId());
		facturas.findAllById(ids).forEach(this::revisar);
	}

	static Testigo testigo(Documento d) {
		return new Testigo(d.getPalabras() == null ? List.of()
				: Json.MAPPER.readValue(d.getPalabras(), new TypeReference<List<Palabra>>() {
				}));
	}

	private void repetida(Factura f, Documento documento, List<Aviso> avisos) {
		for (Factura otra : facturas.parecidas(f.getId(), f.getUuid(), f.getFolio(), f.getTotal())) {
			boolean mismoUuid = f.getUuid() != null && f.getUuid().equals(otra.getUuid());
			if (!mismoUuid && !mismoProveedor(f, otra)) {
				continue;
			}
			Documento original = documentos.findById(otra.getDocumentoId()).orElseThrow();
			// Se avisa solo en una de las dos: manda el XML y, si no, la que llegó primero
			if (rango(original) < rango(documento)) {
				avisos.add(Aviso.error("duplicado", "folio",
						Map.of("documento", original.getId().toString(), "nombre", original.getNombre())));
				return;
			}
		}
	}

	private static long rango(Documento d) {
		return d.getId() + ("xml".equals(d.getTipo()) ? 0 : Long.MAX_VALUE / 2);
	}

	private static boolean mismoProveedor(Factura a, Factura b) {
		if (a.getProveedorFiscal() != null && b.getProveedorFiscal() != null) {
			return a.getProveedorFiscal().equals(b.getProveedorFiscal());
		}
		return Proveedores.clave(a.datos().proveedor()).equals(Proveedores.clave(b.datos().proveedor()))
				|| (a.getProveedor() != null && Proveedores.simple(a.getProveedor()).equals(Proveedores.simple(b.getProveedor())));
	}

	private void ajena(DatosFactura d, List<Aviso> avisos) {
		var negocio = ajustes.negocio();
		String fiscal = d.receptor().idFiscal();
		String nombre = d.receptor().nombre();
		boolean otroFiscal = negocio.idFiscal() != null && fiscal != null && !negocio.idFiscal().equals(fiscal);
		boolean otroNombre = (negocio.idFiscal() == null || fiscal == null) && negocio.nombre() != null && nombre != null
				&& !Proveedores.simple(negocio.nombre()).equals(Proveedores.simple(nombre));
		if (otroFiscal || otroNombre) {
			avisos.add(Aviso.duda("receptor-ajeno", otroFiscal ? "receptor.idFiscal" : "receptor.nombre", Map.of()));
		}
	}
}

package com.foja.ejemplos;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

class CatalogoTest {

	@Test
	void elExamenTieneLaMezclaPrometida() {
		var examen = Catalogo.examen();
		assertThat(examen).hasSize(40);
		assertThat(examen).filteredOn(h -> h.efecto.isEmpty() && h.trampa.isEmpty()).hasSize(16);
		assertThat(examen).filteredOn(h -> h.efecto.equals("borroso")).hasSize(8);
		assertThat(examen).filteredOn(h -> Stream.of("girado", "de lado", "en ángulo").anyMatch(h.efecto::equals)).hasSize(8);
		assertThat(examen).filteredOn(h -> h.trampa.equals("total mal")).hasSize(5);
		assertThat(examen).filteredOn(h -> h.archivo.startsWith("trampa")).hasSize(3);
	}

	@Test
	void ningunDocumentoDelExamenSeUsaParaAjustar() {
		var proveedores = new HashSet<String>();
		Catalogo.ajuste().forEach(h -> proveedores.add(h.datos().proveedor().nombre()));
		assertThat(Catalogo.examen()).noneMatch(h -> proveedores.contains(h.datos().proveedor().nombre()));
	}
}

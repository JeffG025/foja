package com.foja.archivos;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EnderezarTest {

	@ParameterizedTest
	@ValueSource(strings = { "girado-01.jpg", "girado-02.jpg", "girado-03.jpg", "girado-04.jpg" })
	void dejaDerechaUnaFotoInclinada(String nombre) throws IOException {
		BufferedImage foto = ImageIO.read(Path.of("../documentos/examen", nombre).toFile());
		double antes = Math.abs(Enderezar.inclinacion(foto));
		assertThat(antes).isGreaterThan(2);
		assertThat(Math.abs(Enderezar.inclinacion(Enderezar.aplicar(foto)))).isLessThan(1);
	}

	@ParameterizedTest
	@ValueSource(strings = { "borroso-02.jpg", "borroso-05.jpg" })
	void noTocaUnaQueYaEstaDerecha(String nombre) throws IOException {
		BufferedImage foto = ImageIO.read(Path.of("../documentos/examen", nombre).toFile());
		assertThat(Enderezar.aplicar(foto)).isSameAs(foto);
	}
}

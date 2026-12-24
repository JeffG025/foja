package com.foja.config;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.zaxxer.hikari.HikariDataSource;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

@Configuration
@ConditionalOnProperty(name = "foja.bd.embebida", havingValue = "true")
class BaseEmbebida {

	private static final Logger log = LoggerFactory.getLogger(BaseEmbebida.class);

	record Motor(EmbeddedPostgres postgres, FileChannel candado) implements AutoCloseable {

		@Override
		public void close() throws IOException {
			postgres.close();
			candado.close();
		}
	}

	@Bean
	Motor motor(Opciones opciones) throws IOException, InterruptedException {
		Path carpeta = opciones.carpetaDatos().resolve("postgres").toAbsolutePath().normalize();
		Files.createDirectories(carpeta);
		// Windows suelta el candado aunque el programa se cierre de golpe
		FileChannel candado = FileChannel.open(carpeta.resolveSibling("foja.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
		if (candado.tryLock() == null) {
			candado.close();
			throw new IllegalStateException("Foja ya está abierta con la carpeta " + carpeta.getParent());
		}
		apagarSuelta(carpeta);
		var constructor = EmbeddedPostgres.builder().setDataDirectory(carpeta).setCleanDataDirectory(false);
		if (opciones.bd().puerto() > 0) {
			constructor.setPort(opciones.bd().puerto());
		}
		return new Motor(constructor.start(), candado);
	}

	// Con el candado en mano, una base encendida en esta carpeta solo puede venir de un cierre brusco
	private static void apagarSuelta(Path carpeta) throws IOException, InterruptedException {
		Path arranque = carpeta.resolve("postmaster.opts");
		if (Files.notExists(carpeta.resolve("postmaster.pid")) || Files.notExists(arranque)) {
			return;
		}
		String programa = Files.readString(arranque).split(" \"", 2)[0];
		Path apagador = Path.of(programa.replaceAll("postgres(\\.exe)?$", "pg_ctl$1"));
		if (Files.exists(apagador)) {
			log.info("La base de datos seguía encendida por un cierre brusco: se apaga y se abre de nuevo");
			new ProcessBuilder(apagador.toString(), "stop", "-D", carpeta.toString(), "-m", "fast", "-w", "-t", "20")
					.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor();
		}
	}

	@Bean
	DataSource dataSource(Motor motor) {
		HikariDataSource fuente = new HikariDataSource();
		fuente.setJdbcUrl(motor.postgres().getJdbcUrl("postgres", "postgres"));
		fuente.setUsername("postgres");
		fuente.setMaximumPoolSize(5);
		return fuente;
	}
}

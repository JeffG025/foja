package com.foja.ia;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.foja.config.Opciones;

@Configuration
class ConfiguracionIA {

	@Bean
	LectorIA lectorIA(Opciones opciones) {
		return opciones.ia().conClave() ? new LectorGemini(opciones.ia()) : new LectorSimulado(opciones.carpetaEjemplos());
	}

	@Bean
	Clock reloj() {
		return Clock.systemDefaultZone();
	}
}

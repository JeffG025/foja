package com.foja.config;

import java.math.BigDecimal;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.StdSerializer;

@Configuration
public class Json {

	// El dinero viaja como texto para que JavaScript no lo redondee
	private static final SimpleModule DINERO = new SimpleModule().addSerializer(BigDecimal.class,
			new StdSerializer<BigDecimal>(BigDecimal.class) {
				@Override
				public void serialize(BigDecimal valor, JsonGenerator salida, SerializationContext contexto) {
					salida.writeString(limpio(valor));
				}
			});

	public static final JsonMapper MAPPER = JsonMapper.builder().addModule(DINERO).build();

	@Bean
	JsonMapperBuilderCustomizer dineroComoTexto() {
		return constructor -> constructor.addModule(DINERO);
	}

	// Quita ceros sobrantes: 1250.500000 queda en 1250.50
	private static String limpio(BigDecimal valor) {
		BigDecimal corto = valor.stripTrailingZeros();
		return (corto.scale() < 0 ? corto.setScale(0) : corto.scale() == 1 ? corto.setScale(2) : corto).toPlainString();
	}
}

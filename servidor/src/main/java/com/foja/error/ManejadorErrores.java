package com.foja.error;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
class ManejadorErrores {

	private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

	@ExceptionHandler(Falla.class)
	ResponseEntity<Map<String, String>> falla(Falla e) {
		return responder(e.estado(), e.codigo());
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	ResponseEntity<Map<String, String>> grande(MaxUploadSizeExceededException e) {
		return responder(HttpStatus.CONTENT_TOO_LARGE, "archivo-grande");
	}

	@ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class })
	ResponseEntity<Map<String, String>> ilegible(Exception e) {
		return responder(HttpStatus.BAD_REQUEST, "datos-invalidos");
	}

	@ExceptionHandler(NoResourceFoundException.class)
	ResponseEntity<Map<String, String>> noExiste(NoResourceFoundException e) {
		return responder(HttpStatus.NOT_FOUND, "no-existe");
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<Map<String, String>> inesperado(Exception e) {
		log.error("Error inesperado", e);
		return responder(HttpStatus.INTERNAL_SERVER_ERROR, "inesperado");
	}

	private static ResponseEntity<Map<String, String>> responder(HttpStatus estado, String codigo) {
		return ResponseEntity.status(estado).body(Map.of("codigo", codigo));
	}
}

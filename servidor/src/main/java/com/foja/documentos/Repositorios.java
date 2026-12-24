package com.foja.documentos;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RepositorioDocumentos extends JpaRepository<Documento, Long> {

	Optional<Documento> findByHuella(String huella);

	Optional<Documento> findFirstByEstadoOrderByIntentosAscIdAsc(String estado);

	long countByEstado(String estado);
}

interface RepositorioLecturas extends JpaRepository<Lectura, Long> {

	Optional<Lectura> findFirstByDocumentoIdOrderByIdDesc(Long documentoId);
}

interface RepositorioFacturas extends JpaRepository<Factura, Long> {

	Optional<Factura> findByDocumentoId(Long documentoId);

	List<Factura> findByRevision(String revision);

	List<Factura> findByRevisionAndCategoriaIsNull(String revision);

	// Posibles repetidas: mismo UUID, o mismo folio y total
	@Query("""
			SELECT f FROM Factura f WHERE f.id <> :id AND f.revision NOT IN ('rechazada', 'apartada')
			AND ((:uuid IS NOT NULL AND f.uuid = :uuid) OR (:folio IS NOT NULL AND f.folio = :folio AND f.total = :total))""")
	List<Factura> parecidas(Long id, String uuid, String folio, java.math.BigDecimal total);

	// Facturas que hoy señalan a este documento como su original
	@Query(value = "SELECT factura_id FROM aviso WHERE codigo = 'duplicado' AND datos ->> 'documento' = :documento", nativeQuery = true)
	List<Long> queSenalanA(String documento);
}

interface RepositorioCambios extends JpaRepository<Cambio, Long> {

	List<Cambio> findByFacturaIdOrderById(Long facturaId);
}

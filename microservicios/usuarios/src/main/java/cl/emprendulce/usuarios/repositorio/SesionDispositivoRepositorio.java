package cl.emprendulce.usuarios.repositorio;

import cl.emprendulce.usuarios.dominio.SesionDispositivo;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SesionDispositivoRepositorio extends JpaRepository<SesionDispositivo, UUID> {

    /** Busca un dispositivo de confianza vigente: mismo usuario, misma cookie, no cerrado y no vencido. */
    Optional<SesionDispositivo> findFirstByUsuarioIdAndHuellaHashAndCerradaEnIsNullAndConfiableHastaAfter(
            UUID usuarioId, String huellaHash, OffsetDateTime ahora);

    /** Todos los dispositivos abiertos de una persona. */
    List<SesionDispositivo> findByUsuarioIdAndCerradaEnIsNull(UUID usuarioId);
}

package cl.emprendulce.usuarios.repositorio;

import cl.emprendulce.usuarios.dominio.Usuario;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UsuarioRepositorio extends JpaRepository<Usuario, UUID> {
    /** Busca a la persona por su uid de Firebase, sin contar cuentas borradas. */
    Optional<Usuario> findByFirebaseUidAndEliminadoEnIsNull(String firebaseUid);
    /** Sin importar mayúsculas: Camila@Gmail.com y camila@gmail.com son la misma cuenta. */
    @Query("select count(u) > 0 from Usuario u where lower(u.correo) = lower(:correo)")
    boolean existeCorreo(@Param("correo") String correo);
}

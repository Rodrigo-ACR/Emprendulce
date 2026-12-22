package cl.emprendulce.usuarios.dominio;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Tabla emprendulce.sesiones_dispositivo: dispositivos de confianza ("Confiar 30 días"). */
@Entity
@Table(name = "sesiones_dispositivo")
public class SesionDispositivo {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(nullable = false, length = 120)
    private String dispositivo;

    @Column(name = "huella_hash", nullable = false)
    private String huellaHash;

    @Column(name = "confiable_hasta")
    private OffsetDateTime confiableHasta;

    @Column(name = "ultimo_uso", nullable = false)
    private OffsetDateTime ultimoUso = OffsetDateTime.now();

    @Column(name = "cerrada_en")
    private OffsetDateTime cerradaEn;

    protected SesionDispositivo() {}

    /** Registra un dispositivo de confianza hasta la fecha indicada (30 días). */
    public SesionDispositivo(UUID usuarioId, String dispositivo, String huellaHash, OffsetDateTime confiableHasta) {
        this.usuarioId = usuarioId;
        this.dispositivo = dispositivo;
        this.huellaHash = huellaHash;
        this.confiableHasta = confiableHasta;
    }

    /** Anota que se usó ahora. */
    public void usar() { this.ultimoUso = OffsetDateTime.now(); }
    /** Le quita la confianza (desde "Cerrar las otras sesiones"). */
    public void cerrar() { this.cerradaEn = OffsetDateTime.now(); }
    public UUID getId() { return id; }
    public String getDispositivo() { return dispositivo; }
}

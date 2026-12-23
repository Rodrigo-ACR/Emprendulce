package cl.emprendulce.usuarios.dominio;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Tabla emprendulce.usuarios. La contraseña no está aquí: la guarda Firebase. */
@Entity
@Table(name = "usuarios")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "firebase_uid", nullable = false, unique = true, updatable = false)
    private String firebaseUid;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(columnDefinition = "rol_usuario", nullable = false)
    private Rol rol = Rol.cliente;

    @Column(nullable = false, length = 80)
    private String nombre;

    @Column(nullable = false, columnDefinition = "citext")
    private String correo;

    /** Teléfono: se guarda cifrado (archivo 27). Aquí siempre está descifrado. */
    @Convert(converter = cl.emprendulce.usuarios.comun.DatoCifrado.class)
    @Column(columnDefinition = "text")
    private String telefono;

    /** RUT de la cuenta (opcional), siempre como 12345678-9. Lo valida "Mis datos"; se guarda cifrado. */
    @Convert(converter = cl.emprendulce.usuarios.comun.DatoCifrado.class)
    @Column(columnDefinition = "text")
    private String rut;

    /** Huella del RUT (HMAC): la base la usa para que no haya dos cuentas con el mismo RUT. */
    @Column(name = "rut_huella", length = 64)
    private String rutHuella;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> avatar = Map.of("avatar", "usuario-11", "colores", Map.of());

    @Column(name = "dos_pasos_activa", nullable = false)
    private boolean dosPasosActiva;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "dos_pasos_metodo", columnDefinition = "metodo_dos_pasos", nullable = false)
    private MetodoDosPasos dosPasosMetodo = MetodoDosPasos.correo;

    // Pastelería de la cuenta (si es pastelería). La anota el evento POSTULACION_APROBADA.
    @Column(name = "pasteleria_id")
    private UUID pasteleriaId;

    @Column(name = "acepta_ofertas", nullable = false)
    private boolean aceptaOfertas;

    @Column(name = "creado_en", insertable = false, updatable = false)
    private OffsetDateTime creadoEn;

    @Column(name = "eliminado_en")
    private OffsetDateTime eliminadoEn;

    /** Constructor vacío que necesita JPA para leer desde la base. */
    protected Usuario() {}

    /** Crea una clienta nueva con su uid de Firebase, nombre y correo. */
    public Usuario(String firebaseUid, String nombre, String correo) {
        this.firebaseUid = firebaseUid;
        this.nombre = nombre;
        this.correo = correo;
    }

    /** Las pastelerías y el admin siempre la tienen activa (la base de datos también lo exige). */
    public boolean dosPasosObligatoria() {
        return rol != Rol.cliente;
    }

    // ----- Lectura y cambio de cada campo -----
    public UUID getId() { return id; }
    public String getFirebaseUid() { return firebaseUid; }
    public Rol getRol() { return rol; }
    public void setRol(Rol rol) { this.rol = rol; }
    public UUID getPasteleriaId() { return pasteleriaId; }
    public void setPasteleriaId(UUID pasteleriaId) { this.pasteleriaId = pasteleriaId; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getCorreo() { return correo; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public Map<String, Object> getAvatar() { return avatar; }
    public void setAvatar(Map<String, Object> avatar) { this.avatar = avatar; }
    public boolean isDosPasosActiva() { return dosPasosActiva; }
    public void setDosPasosActiva(boolean activa) { this.dosPasosActiva = activa; }
    public MetodoDosPasos getDosPasosMetodo() { return dosPasosMetodo; }
    public boolean isAceptaOfertas() { return aceptaOfertas; }
    public void setAceptaOfertas(boolean acepta) { this.aceptaOfertas = acepta; }
    public OffsetDateTime getEliminadoEn() { return eliminadoEn; }

    // ----- Para "Mis datos" -----
    public String getRut() { return rut; }
    public void setRut(String rut) { this.rut = rut; }
    public String getRutHuella() { return rutHuella; }
    public void setRutHuella(String rutHuella) { this.rutHuella = rutHuella; }
    public java.time.OffsetDateTime getCreadoEn() { return creadoEn; }
}

package cl.emprendulce.postulaciones.comun;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cifra y descifra los datos personales que se guardan en la base (RUT, teléfono, dirección).
 *
 * - Cifrado: AES-256-GCM, con un número al azar (IV) nuevo cada vez. GCM además detecta si alguien
 *   cambió el texto cifrado (si lo tocaron, no se descifra).
 *   Lo guardado se ve así: "v1:" + base64(IV de 12 bytes + texto cifrado con su etiqueta).
 *   El "v1" deja cambiar de método o de clave más adelante sin romper lo antiguo.
 * - Huella: HMAC-SHA256 con OTRA clave. Siempre da lo mismo para el mismo RUT, así la base puede
 *   revisar que no se repita, pero desde la huella no se puede saber el RUT.
 *
 * Las claves vienen del .env (CLAVE_DATOS y CLAVE_HUELLAS: 32 bytes en base64 cada una) y nunca
 * llegan a la base. Si faltan o están mal, el servicio no parte (mejor eso que guardar datos sin cifrar).
 * Este mismo archivo está en Usuarios, Pedidos y Postulaciones (cada servicio tiene su copia).
 */
@Component
public class Cifrado {

    private static final String PREFIJO = "v1:";
    private static final int LARGO_IV = 12;       // bytes, lo recomendado para GCM
    private static final int LARGO_ETIQUETA = 128; // bits

    private final SecretKeySpec claveDatos;
    private final SecretKeySpec claveHuellas;
    private final SecureRandom azar = new SecureRandom();

    /** Lee las dos claves y revisa que sean de 32 bytes y distintas. */
    public Cifrado(@Value("${emprendulce.cifrado.clave:}") String datos, @Value("${emprendulce.cifrado.clave-huellas:}") String huellas) {
        byte[] d = leerClave(datos, "CLAVE_DATOS");
        byte[] h = leerClave(huellas, "CLAVE_HUELLAS");
        if (java.util.Arrays.equals(d, h)) throw new IllegalStateException("CLAVE_DATOS y CLAVE_HUELLAS deben ser distintas.");
        this.claveDatos = new SecretKeySpec(d, "AES");
        this.claveHuellas = new SecretKeySpec(h, "HmacSHA256");
    }

    /** Cifra un texto. null o vacío se guarda como null. */
    public String cifrar(String texto) {
        if (texto == null || texto.isEmpty()) return null;
        try {
            byte[] iv = new byte[LARGO_IV];
            azar.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, claveDatos, new GCMParameterSpec(LARGO_ETIQUETA, iv));
            byte[] cifrado = c.doFinal(texto.getBytes(StandardCharsets.UTF_8));
            return PREFIJO + Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + cifrado.length).put(iv).put(cifrado).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar", e);
        }
    }

    /**
     * Descifra lo guardado.
     * - null queda null.
     * - Si no empieza con "v1:" es un dato antiguo sin cifrar (de antes del archivo 27): se devuelve tal cual,
     *   y el servicio lo cifra cuando parte (CifrarAntiguos).
     * - Si alguien lo cambió o la clave no es la correcta, avisa con un error (no devuelve basura).
     */
    public String descifrar(String guardado) {
        if (guardado == null) return null;
        if (!esCifrado(guardado)) return guardado;
        try {
            byte[] todo = Base64.getDecoder().decode(guardado.substring(PREFIJO.length()));
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, claveDatos, new GCMParameterSpec(LARGO_ETIQUETA, todo, 0, LARGO_IV));
            return new String(c.doFinal(todo, LARGO_IV, todo.length - LARGO_IV), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("No se pudo descifrar un dato (¿cambió CLAVE_DATOS?)", e);
        }
    }

    /** true si el texto ya está cifrado por esta clase. */
    public static boolean esCifrado(String guardado) {
        return guardado != null && guardado.startsWith(PREFIJO);
    }

    /** Huella de un RUT (o cualquier texto): HMAC-SHA256 en hexadecimal, de lo normalizado (sin puntos ni espacios, en mayúscula). */
    public String huella(String texto) {
        if (texto == null || texto.isBlank()) return null;
        String normal = texto.replaceAll("[.\\s]", "").toUpperCase(java.util.Locale.ROOT);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(claveHuellas);
            return HexFormat.of().formatHex(mac.doFinal(normal.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo calcular la huella", e);
        }
    }

    /** Lee una clave en base64 y revisa que tenga 32 bytes (256 bits). */
    private static byte[] leerClave(String base64, String nombre) {
        if (base64 == null || base64.isBlank()) {
            throw new IllegalStateException("Falta " + nombre + " en el .env (corre infraestructura/claves/cambiar-claves.ps1).");
        }
        try {
            byte[] b = Base64.getDecoder().decode(base64.strip());
            if (b.length != 32) throw new IllegalStateException(nombre + " debe tener 32 bytes en base64 (tiene " + b.length + ").");
            return b;
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(nombre + " no es base64 válido.");
        }
    }
}

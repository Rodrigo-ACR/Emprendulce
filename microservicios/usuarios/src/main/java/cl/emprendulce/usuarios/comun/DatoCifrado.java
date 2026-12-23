package cl.emprendulce.usuarios.comun;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

/**
 * Para la tabla usuarios (JPA): cifra el dato al guardarlo y lo descifra al leerlo.
 * Se usa en Usuario.rut y Usuario.telefono con @Convert(converter = DatoCifrado.class).
 * Spring lo crea (por eso puede recibir Cifrado con las claves).
 */
@Component
@Converter
public class DatoCifrado implements AttributeConverter<String, String> {

    private final Cifrado cifrado;

    public DatoCifrado(Cifrado cifrado) {
        this.cifrado = cifrado;
    }

    /** Al guardar: cifra (null queda null). */
    @Override
    public String convertToDatabaseColumn(String dato) {
        return cifrado.cifrar(dato);
    }

    /** Al leer: descifra (un dato antiguo sin cifrar se devuelve tal cual). */
    @Override
    public String convertToEntityAttribute(String guardado) {
        return cifrado.descifrar(guardado);
    }
}

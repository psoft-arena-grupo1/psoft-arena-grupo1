package psoft.arena.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Base64;

import org.junit.jupiter.api.Test;

class ChaveApiConverterTest {

    // Mesma chave padrão de application.properties; o converter recebe o cifrador por construtor,
    // portanto não depende de nenhuma variável de ambiente para ser testado.
    private static final String CHAVE_CRIPTOGRAFIA = "O8PlXWgQj4SHECDvqmIKsEnc/6w+nJCIf9iW7TWq7vg=";

    private final ChaveApiConverter converter = new ChaveApiConverter(new CifradorChaveApi(CHAVE_CRIPTOGRAFIA));

    @Test
    void converteEReverteParaOTextoPlanoOriginal() {
        String cifrada = converter.convertToDatabaseColumn("segredo-123");

        assertNotEquals("segredo-123", cifrada);
        assertEquals("segredo-123", converter.convertToEntityAttribute(cifrada));
    }

    @Test
    void valorNuloPassaENuloNasDuasDirecoes() {
        assertNull(converter.convertToDatabaseColumn(null));
        assertNull(converter.convertToEntityAttribute(null));
    }

    @Test
    void valorAdulteradoFalhaAoReverter() {
        byte[] bytes = Base64.getDecoder().decode(converter.convertToDatabaseColumn("segredo"));
        bytes[bytes.length - 1] ^= 1;
        String adulterado = Base64.getEncoder().encodeToString(bytes);

        assertThrows(IllegalStateException.class, () -> converter.convertToEntityAttribute(adulterado));
    }
}

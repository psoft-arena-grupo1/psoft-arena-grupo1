package psoft.arena.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ValidadorCodigoJavaTest {

    private static final String CODIGO_NAO_JAVA = "A solução deve ser submetida em Java.";

    private static IllegalArgumentException rejeicao(String codigo) {
        return assertThrows(IllegalArgumentException.class, () -> ValidadorCodigoJava.validar(codigo));
    }

    @Test
    void classeSimplesValidaEhAceita() {
        assertDoesNotThrow(() -> ValidadorCodigoJava.validar("public class Biblioteca { }"));
    }

    @Test
    void codigoComPackageEImportacoesEhAceito() {
        assertDoesNotThrow(() -> ValidadorCodigoJava.validar(
                "package br.com.exemplo.biblioteca;\n"
                        + "import java.util.List;\n"
                        + "public class Biblioteca { private List<String> livros; }"));
    }

    @Test
    void codigoVazioEhRejeitadoComoNaoJava() {
        assertEquals(CODIGO_NAO_JAVA, rejeicao("").getMessage());
        assertEquals(CODIGO_NAO_JAVA, rejeicao("   \n\t ").getMessage());
    }

    @Test
    void textoQueNaoDeclaraTipoEhRejeitadoComoNaoJava() {
        assertEquals(CODIGO_NAO_JAVA, rejeicao("isto não é um programa Java").getMessage());
    }

    @Test
    void apenasClasseComONomeDoArquivoInternoEhRejeitada() {
        assertEquals(CODIGO_NAO_JAVA,
                rejeicao("public class SolucaoSubmetidaPsoftArena { }").getMessage());
    }

    @Test
    void outraClasseAlemDaDeNomeInternoEhAceita() {
        assertDoesNotThrow(() -> ValidadorCodigoJava.validar(
                "public class SolucaoSubmetidaPsoftArena { }\nclass Auxiliar { }"));
    }

    @Test
    void erroDeSintaxeInformaALinhaDoProblema() {
        IllegalArgumentException e = rejeicao(
                "public class Solucao {\n"
                        + "    void metodo( {\n"
                        + "}");

        assertTrue(e.getMessage().startsWith("O código Java submetido possui erro de sintaxe na linha "));
        assertTrue(e.getMessage().contains("linha 2:"), e.getMessage());
    }

    @Test
    void erroSemanticoNaoEhDetectadoPoisApenasHaAnaliseSintatica() {
        assertDoesNotThrow(() -> ValidadorCodigoJava.validar(
                "public class Solucao { private TipoQueNaoExiste campo; }"));
    }

    @Test
    void interfaceContaComoTipoDeclarado() {
        assertDoesNotThrow(() -> ValidadorCodigoJava.validar("public interface Contrato { void executar(); }"));
    }
}

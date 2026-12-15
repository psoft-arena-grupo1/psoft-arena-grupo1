package psoft.arena.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ModeloLlmTest {

    private ModeloLlm modelo;

    @BeforeEach
    void setUp() {
        modelo = new ModeloLlm("grok-3", "https://api.x.ai/v1", "chave-original");
    }

    @Test
    void atualizarAlteraNomeEUrl() {
        modelo.atualizar("grok-4", "https://api.x.ai/v2", null);

        assertEquals("grok-4", modelo.getNome());
        assertEquals("https://api.x.ai/v2", modelo.getUrlApi());
    }

    @Test
    void atualizarComChaveInformadaTrocaAChave() {
        modelo.atualizar("grok-3", "https://api.x.ai/v1", "chave-nova");

        assertEquals("chave-nova", modelo.getChaveApi());
    }

    @Test
    void atualizarSemChaveMantemAChaveAtual() {
        modelo.atualizar("grok-4", "https://api.x.ai/v2", null);
        assertEquals("chave-original", modelo.getChaveApi());

        modelo.atualizar("grok-4", "https://api.x.ai/v2", "   ");
        assertEquals("chave-original", modelo.getChaveApi());
    }

    @Test
    void atualizarComUrlSemHttpsRejeitaENaoAlteraNada() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> modelo.atualizar("grok-4", "http://api.x.ai/v2", "chave-nova"));

        assertEquals("A URL da API do LLM deve usar HTTPS.", erro.getMessage());
        assertEquals("grok-3", modelo.getNome());
        assertEquals("https://api.x.ai/v1", modelo.getUrlApi());
        assertEquals("chave-original", modelo.getChaveApi());
    }

    @Test
    void atualizarComUrlNulaRejeita() {
        assertThrows(IllegalArgumentException.class, () -> modelo.atualizar("grok-4", null, null));
    }

    @Test
    void construirComUrlNulaRejeita() {
        assertThrows(IllegalArgumentException.class, () -> new ModeloLlm("grok-3", null, "chave"));
    }

    @Test
    void atualizarComNomeNuloOuEmBrancoRejeitaENaoAlteraNada() {
        assertThrows(IllegalArgumentException.class,
                () -> modelo.atualizar(null, "https://api.x.ai/v2", "chave-nova"));
        assertThrows(IllegalArgumentException.class,
                () -> modelo.atualizar("   ", "https://api.x.ai/v2", "chave-nova"));

        assertEquals("grok-3", modelo.getNome());
        assertEquals("https://api.x.ai/v1", modelo.getUrlApi());
        assertEquals("chave-original", modelo.getChaveApi());
    }
}

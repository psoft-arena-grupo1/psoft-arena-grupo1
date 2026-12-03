package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import psoft.arena.model.EstrategiaAvaliacao;
import psoft.arena.model.Problema;
import psoft.arena.model.TipoEstrategia;

class ComposicaoPromptTest {

    private static final String CODIGO = "public class Biblioteca { }";

    private ComposicaoPrompt composicaoPrompt;
    private Problema problema;
    private EstrategiaAvaliacao estrategia;

    @BeforeEach
    void setUp() {
        composicaoPrompt = new ComposicaoPrompt();
        problema = new Problema("Sistema de biblioteca", "Descrição do problema", "RF: cadastrar livros",
                "RP: usar MVC");
        estrategia = new EstrategiaAvaliacao("Smells", TipoEstrategia.CODE_SMELLS, "d", "Prompt da estratégia");
    }

    @Test
    void incluiPromptDaEstrategiaProblemaCodigoEContratoJson() {
        String prompt = composicaoPrompt.compor(problema, estrategia, CODIGO);

        assertTrue(prompt.contains("Prompt da estratégia"));
        assertTrue(prompt.contains("Sistema de biblioteca"));
        assertTrue(prompt.contains("Descrição do problema"));
        assertTrue(prompt.contains("RF: cadastrar livros"));
        assertTrue(prompt.contains("RP: usar MVC"));
        assertTrue(prompt.contains(CODIGO));
        assertTrue(prompt.contains("\"nota\""));
        assertTrue(prompt.contains("\"evidencias\""));
        assertTrue(prompt.contains("\"justificativa\""));
    }

    @Test
    void camposAusentesDoProblemaNaoQuebramAComposicao() {
        Problema incompleto = new Problema("Título", null, null, null);

        String prompt = composicaoPrompt.compor(incompleto, estrategia, CODIGO);

        assertNotNull(prompt);
        assertTrue(prompt.contains("Título"));
        assertTrue(prompt.contains("Não informado."));
        assertTrue(prompt.contains(CODIGO));
    }

    @Test
    void naoInstruiAExecucaoDoCodigoFonte() {
        String prompt = composicaoPrompt.compor(problema, estrategia, CODIGO);

        assertTrue(prompt.contains("não deve ser executado"));
        assertFalse(prompt.contains("execute"));
        assertFalse(prompt.contains("executar o código"));
    }

    // Cobertura extra de bordas

    @Test
    void problemaNuloUsaTextoAusenteEmTodosOsCampos() {
        String prompt = composicaoPrompt.compor(null, estrategia, CODIGO);

        assertNotNull(prompt);
        assertTrue(prompt.contains("Título: Não informado."));
        assertTrue(prompt.contains("Descrição: Não informado."));
        assertTrue(prompt.contains("REQUISITOS FUNCIONAIS\nNão informado."));
        assertTrue(prompt.contains("REQUISITOS DE PROJETO\nNão informado."));
        assertTrue(prompt.contains("Prompt da estratégia"));
        assertTrue(prompt.contains(CODIGO));
    }

    @Test
    void estrategiaNulaViraTextoAusenteSemQuebrarAComposicao() {
        String prompt = composicaoPrompt.compor(problema, null, CODIGO);

        assertTrue(prompt.startsWith("Não informado.\n\n"));
        assertTrue(prompt.contains("Sistema de biblioteca"));
        assertTrue(prompt.contains(CODIGO));
    }

    @Test
    void camposEmBrancoSaoTratadosComoAusentes() {
        Problema branco = new Problema("   ", "\t", " ", "\n");

        String prompt = composicaoPrompt.compor(branco, estrategia, "  \n ");

        assertTrue(prompt.contains("Título: Não informado."));
        assertTrue(prompt.contains("Descrição: Não informado."));
        assertTrue(prompt.contains("CÓDIGO-FONTE (Java)\nNão informado."));
    }

    @Test
    void estrategiaComOutroTipoEhUsadaIgualmente() {
        EstrategiaAvaliacao padroes = new EstrategiaAvaliacao("Padrões", TipoEstrategia.PADROES_DE_PROJETO,
                "d", "Avalie o uso de padrões de projeto.");

        String prompt = composicaoPrompt.compor(problema, padroes, CODIGO);

        assertTrue(prompt.contains("Avalie o uso de padrões de projeto."));
        assertTrue(prompt.contains("Sistema de biblioteca"));
        assertTrue(prompt.contains(CODIGO));
    }

    @Test
    void codigoComAcentosECaracteresEspeciaisEhPreservado() {
        String codigo = "public class Ação {\n    // coração & <tag> \"aspas\"\n    String s = \"çãé\";\n}";

        String prompt = composicaoPrompt.compor(problema, estrategia, codigo);

        assertTrue(prompt.contains(codigo));
    }

    @Test
    void promptTemEstrategiaAntesDoProblemaEDoCodigoAntesDoContrato() {
        String prompt = composicaoPrompt.compor(problema, estrategia, CODIGO);

        int estrategiaIdx = prompt.indexOf("Prompt da estratégia");
        int problemaIdx = prompt.indexOf("PROBLEMA\n");
        int codigoIdx = prompt.indexOf("CÓDIGO-FONTE (Java)");
        int contratoIdx = prompt.indexOf("\"justificativa\"");

        assertTrue(estrategiaIdx >= 0 && estrategiaIdx < problemaIdx);
        assertTrue(problemaIdx < codigoIdx);
        assertTrue(codigoIdx < contratoIdx);
    }
}

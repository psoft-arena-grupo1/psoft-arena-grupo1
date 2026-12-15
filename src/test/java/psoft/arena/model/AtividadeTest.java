package psoft.arena.model;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AtividadeTest {

    private Problema problema;
    private Turma turma;
    private EstrategiaAvaliacao estrategia;
    private ModeloLlm llm;
    private Estudante estudante;
    private LocalDateTime prazo;

    @BeforeEach
    void setUp() {
        problema = new Problema("Biblioteca", "Sistema de biblioteca", "Emprestar livros", "Usar MVC");
        turma = new Turma("POO", "PSOFT01", "2026.1", "Prof. Silva");
        estrategia = new EstrategiaAvaliacao("Smells", TipoEstrategia.CODE_SMELLS, "d", "p");
        llm = new ModeloLlm("grok-3", "https://api.x.ai/v1", "chave");
        estudante = new Estudante("Ana", "111", "ana@email.com");
        prazo = LocalDateTime.now().plusDays(7);
    }

    private Atividade novaAtividade() {
        return new Atividade(problema, turma, estrategia, llm, "Lab 1", "Descrição", prazo);
    }

    @Test
    void criarAssociaTodosOsCamposEComecaAberta() {
        Atividade atividade = novaAtividade();

        assertSame(problema, atividade.getProblema());
        assertSame(turma, atividade.getTurma());
        assertSame(estrategia, atividade.getEstrategia());
        assertSame(llm, atividade.getLlmPadrao());
        assertEquals("Lab 1", atividade.getTitulo());
        assertEquals("Descrição", atividade.getDescricao());
        assertEquals(prazo, atividade.getPrazo());
        assertEquals(StatusAtividade.ABERTA, atividade.getStatus());
        assertTrue(atividade.aceitaSubmissoes());
    }

    @Test
    void naoDeveCriarComProblemaInativo() {
        problema.desativar();

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, this::novaAtividade);
        assertEquals("Problemas inativos não podem ser associados a novas atividades.", e.getMessage());
    }

    @Test
    void naoDeveCriarComTurmaEncerrada() {
        turma.encerrar();

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, this::novaAtividade);
        assertEquals("Turmas encerradas não podem receber novas atividades.", e.getMessage());
    }

    @Test
    void naoDeveCriarComPrazoNoPassado() {
        prazo = LocalDateTime.now().minusMinutes(1);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, this::novaAtividade);
        assertEquals("O prazo para submissão deve ser uma data futura.", e.getMessage());
    }

    @Test
    void llmExigeUrlHttps() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new ModeloLlm("grok-3", "http://api.x.ai/v1", "chave"));
        assertEquals("A URL da API do LLM deve usar HTTPS.", e.getMessage());
    }

    @Test
    void encerrarConcluiAtividadeENaoAceitaSubmissoes() {
        Atividade atividade = novaAtividade();

        atividade.encerrar();

        assertEquals(StatusAtividade.CONCLUIDA, atividade.getStatus());
        assertFalse(atividade.aceitaSubmissoes());
    }

    @Test
    void estudanteDaTurmaPodeParticipar() {
        turma.adicionarEstudante(estudante);
        Atividade atividade = novaAtividade();

        assertDoesNotThrow(() -> atividade.garantirParticipante(estudante));
    }

    @Test
    void estudanteForaDaTurmaNaoPodeParticipar() {
        Atividade atividade = novaAtividade();

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> atividade.garantirParticipante(estudante));
        assertEquals("Apenas estudantes da turma podem ser adicionados a atividade.", e.getMessage());
    }

    @Test
    void toStringContemNomeDaTurmaETituloDoProblema() {
        String texto = novaAtividade().toString();

        assertTrue(texto.contains("turma: POO"));
        assertTrue(texto.contains("problema: Biblioteca"));
    }

    // LLMs adicionais (US18)

    private ModeloLlm modeloComId(String nome, Long id) {
        ModeloLlm modelo = new ModeloLlm(nome, "https://api.exemplo.com/v1", "chave");
        ReflectionTestUtils.setField(modelo, "id", id);
        return modelo;
    }

    @Test
    void modelosDeAvaliacaoComecaPeloLlmPadrao() {
        Atividade atividade = novaAtividade();
        ModeloLlm adicional = modeloComId("gpt-4o", 2L);

        atividade.adicionarLlm(adicional);

        assertEquals(List.of(llm, adicional), atividade.modelosDeAvaliacao());
    }

    @Test
    void adicionarLlmNuloEhIgnorado() {
        Atividade atividade = novaAtividade();

        atividade.adicionarLlm(null);

        assertTrue(atividade.getLlmsAdicionais().isEmpty());
    }

    @Test
    void adicionarOProprioLlmPadraoEhIgnorado() {
        Atividade atividade = novaAtividade();

        atividade.adicionarLlm(llm);

        assertTrue(atividade.getLlmsAdicionais().isEmpty());
        assertEquals(1, atividade.modelosDeAvaliacao().size());
    }

    @Test
    void adicionarModeloComMesmoIdDoPadraoEhIgnorado() {
        ReflectionTestUtils.setField(llm, "id", 1L);
        Atividade atividade = novaAtividade();

        atividade.adicionarLlm(modeloComId("grok-3", 1L));

        assertTrue(atividade.getLlmsAdicionais().isEmpty());
    }

    @Test
    void adicionarOMesmoModeloAdicionalDuasVezesMantemApenasUm() {
        Atividade atividade = novaAtividade();

        atividade.adicionarLlm(modeloComId("gpt-4o", 2L));
        atividade.adicionarLlm(modeloComId("gpt-4o", 2L));

        assertEquals(1, atividade.getLlmsAdicionais().size());
        assertEquals(2, atividade.modelosDeAvaliacao().size());
    }

    @Test
    void modelosDistintosAindaNaoSalvosSaoMantidos() {
        Atividade atividade = novaAtividade();

        atividade.adicionarLlm(new ModeloLlm("gpt-4o", "https://api.openai.com/v1", "c1"));
        atividade.adicionarLlm(new ModeloLlm("claude", "https://api.anthropic.com/v1", "c2"));

        assertEquals(2, atividade.getLlmsAdicionais().size());
        assertEquals(3, atividade.modelosDeAvaliacao().size());
    }

    @Test
    void listaDeAdicionaisNaoPodeSerAlteradaPorFora() {
        Atividade atividade = novaAtividade();

        assertThrows(UnsupportedOperationException.class,
                () -> atividade.getLlmsAdicionais().add(modeloComId("gpt-4o", 2L)));
    }

    // Configuração dos LLMs adicionais (US18)

    @Test
    void configurarLlmAdicionalAcrescentaOModeloSemAlterarOPadrao() {
        Atividade atividade = novaAtividade();
        ModeloLlm adicional = modeloComId("gpt-4o", 2L);

        atividade.configurarLlmAdicional(adicional);

        assertSame(llm, atividade.getLlmPadrao());
        assertEquals(List.of(adicional), atividade.getLlmsAdicionais());
        assertEquals(List.of(llm, adicional), atividade.modelosDeAvaliacao());
    }

    @Test
    void configurarLlmAdicionalAceitaVariosModelosDiferentes() {
        Atividade atividade = novaAtividade();

        atividade.configurarLlmAdicional(modeloComId("gpt-4o", 2L));
        atividade.configurarLlmAdicional(modeloComId("claude", 3L));

        assertEquals(2, atividade.getLlmsAdicionais().size());
    }

    @Test
    void configurarLlmAdicionalRejeitaModeloNulo() {
        Atividade atividade = novaAtividade();

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividade.configurarLlmAdicional(null));

        assertEquals("O modelo de LLM é obrigatório.", erro.getMessage());
    }

    @Test
    void configurarLlmAdicionalRejeitaOLlmPadrao() {
        Atividade atividade = novaAtividade();

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividade.configurarLlmAdicional(llm));

        assertEquals("O modelo de LLM já está configurado nesta atividade.", erro.getMessage());
        assertTrue(atividade.getLlmsAdicionais().isEmpty());
    }

    @Test
    void configurarLlmAdicionalRejeitaModeloJaAdicionado() {
        Atividade atividade = novaAtividade();
        atividade.configurarLlmAdicional(modeloComId("gpt-4o", 2L));

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividade.configurarLlmAdicional(modeloComId("gpt-4o", 2L)));

        assertEquals("O modelo de LLM já está configurado nesta atividade.", erro.getMessage());
        assertEquals(1, atividade.getLlmsAdicionais().size());
    }

    @Test
    void removerLlmAdicionalTiraSomenteOModeloIndicado() {
        Atividade atividade = novaAtividade();
        ModeloLlm mantido = modeloComId("claude", 3L);
        atividade.configurarLlmAdicional(modeloComId("gpt-4o", 2L));
        atividade.configurarLlmAdicional(mantido);

        atividade.removerLlmAdicional(modeloComId("gpt-4o", 2L));

        assertEquals(List.of(mantido), atividade.getLlmsAdicionais());
    }

    @Test
    void removerLlmAdicionalMantemOLlmPadraoComoAvaliador() {
        Atividade atividade = novaAtividade();
        atividade.configurarLlmAdicional(modeloComId("gpt-4o", 2L));

        atividade.removerLlmAdicional(modeloComId("gpt-4o", 2L));

        assertSame(llm, atividade.getLlmPadrao());
        assertEquals(List.of(llm), atividade.modelosDeAvaliacao());
    }

    @Test
    void removerLlmAdicionalRejeitaOLlmPadrao() {
        Atividade atividade = novaAtividade();

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividade.removerLlmAdicional(llm));

        assertEquals("O LLM padrão não pode ser removido da atividade.", erro.getMessage());
        assertSame(llm, atividade.getLlmPadrao());
    }

    @Test
    void removerLlmAdicionalRejeitaModeloNaoConfigurado() {
        Atividade atividade = novaAtividade();

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividade.removerLlmAdicional(modeloComId("gpt-4o", 2L)));

        assertEquals("O modelo de LLM não é um LLM adicional desta atividade.", erro.getMessage());
    }

    @Test
    void modeloRemovidoPodeSerAdicionadoDeNovo() {
        Atividade atividade = novaAtividade();
        atividade.configurarLlmAdicional(modeloComId("gpt-4o", 2L));
        atividade.removerLlmAdicional(modeloComId("gpt-4o", 2L));

        atividade.configurarLlmAdicional(modeloComId("gpt-4o", 2L));

        assertEquals(1, atividade.getLlmsAdicionais().size());
    }

    @Test
    void atividadeConcluidaNaoPermiteAdicionarOuRemoverLlmsAdicionais() {
        Atividade atividade = novaAtividade();
        ModeloLlm adicional = modeloComId("gpt-4o", 2L);
        atividade.configurarLlmAdicional(adicional);
        atividade.encerrar();

        assertThrows(IllegalArgumentException.class,
                () -> atividade.adicionarLlm(modeloComId("claude-3", 3L)));
        assertThrows(IllegalArgumentException.class,
                () -> atividade.configurarLlmAdicional(modeloComId("claude-3", 3L)));
        assertThrows(IllegalArgumentException.class, () -> atividade.removerLlmAdicional(adicional));
    }

    @Test
    void prazoEncerradoSoDepoisDoPrazo() {
        Atividade atividade = novaAtividade();
        assertFalse(atividade.prazoEncerrado());

        ReflectionTestUtils.setField(atividade, "prazo", LocalDateTime.now().minusMinutes(1));

        assertTrue(atividade.prazoEncerrado());
        assertTrue(atividade.aceitaSubmissoes());
    }
}

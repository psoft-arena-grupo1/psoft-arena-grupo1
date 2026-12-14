package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import psoft.arena.dto.AtividadeEstudanteResponse;
import psoft.arena.dto.AtividadeRequest;
import psoft.arena.dto.LlmAdicionalRequest;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.RecursoNaoEncontradoException;
import psoft.arena.model.Atividade;
import psoft.arena.model.EstrategiaAvaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.ModeloLlm;
import psoft.arena.model.Problema;
import psoft.arena.model.StatusAtividade;
import psoft.arena.model.TipoEstrategia;
import psoft.arena.model.Turma;
import psoft.arena.repository.AtividadeRepository;

@ExtendWith(MockitoExtension.class)
class AtividadeServiceTest {

    @Mock
    private AtividadeRepository atividadeRepository;
    @Mock
    private ProblemaService problemaService;
    @Mock
    private TurmaService turmaService;
    @Mock
    private EstrategiaAvaliacaoService estrategiaService;
    @Mock
    private ModeloLlmService modeloLlmService;
    @Mock
    private EstudanteService estudanteService;
    @InjectMocks
    private AtividadeService atividadeService;

    private Problema problema;
    private Turma turma;
    private EstrategiaAvaliacao estrategia;
    private LocalDateTime prazo;
    private ModeloLlm llm;

    @BeforeEach
    void setUp() {
        problema = new Problema("Sistema de biblioteca", "Descrição", "Requisitos funcionais", "Requisitos de projeto");
        turma = new Turma("POO", "PSOFT01", "2026.1", "Prof. Silva");
        estrategia = new EstrategiaAvaliacao("Smells", TipoEstrategia.CODE_SMELLS, "d", "p");
        prazo = LocalDateTime.now().plusDays(7);
        llm = new ModeloLlm("grok-3", "https://api.x.ai/v1", "chave");
    }

    private AtividadeRequest request(Long problemaId, Long turmaId) {
        return new AtividadeRequest(problemaId, turmaId, 3L, 4L, "Lab 1", "Descrição", prazo);
    }

    private void mockarAssociacoes() {
        when(problemaService.buscar(1L)).thenReturn(problema);
        when(turmaService.buscar(2L)).thenReturn(turma);
        when(estrategiaService.buscar(3L)).thenReturn(estrategia);
        when(modeloLlmService.buscar(4L)).thenReturn(llm);
    }

    @Test
    void criaAtividadeAbertaComTodasAsAssociacoes() {
        mockarAssociacoes();
        when(atividadeRepository.save(any(Atividade.class))).thenAnswer(i -> i.getArgument(0));

        Atividade atividade = atividadeService.criar(request(1L, 2L));

        assertSame(problema, atividade.getProblema());
        assertSame(turma, atividade.getTurma());
        assertSame(estrategia, atividade.getEstrategia());
        assertSame(llm, atividade.getLlmPadrao());
        assertEquals(StatusAtividade.ABERTA, atividade.getStatus());
        verify(atividadeRepository).save(atividade);
    }

    @Test
    void criarExigeTurma() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividadeService.criar(request(1L, null)));

        assertEquals("Turma, problema, estratégia de avaliação e LLM padrão são obrigatórios.", erro.getMessage());
        verify(atividadeRepository, never()).save(any());
    }

    @Test
    void criarExigeTitulo() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividadeService.criar(new AtividadeRequest(1L, 2L, 3L, 4L, " ", "Descrição", prazo)));

        assertEquals("Título, descrição e prazo para submissão são obrigatórios.", erro.getMessage());
        verify(atividadeRepository, never()).save(any());
    }

    @Test
    void criarExigeLlmPadrao() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividadeService.criar(new AtividadeRequest(1L, 2L, 3L, null, "Lab 1", "Descrição", prazo)));

        assertEquals("Turma, problema, estratégia de avaliação e LLM padrão são obrigatórios.", erro.getMessage());
        verify(atividadeRepository, never()).save(any());
    }

    @Test
    void criarFalhaQuandoTurmaNaoExiste() {
        when(problemaService.buscar(1L)).thenReturn(problema);
        when(turmaService.buscar(99L)).thenThrow(new RecursoNaoEncontradoException("Turma não encontrada."));

        assertThrows(RecursoNaoEncontradoException.class, () -> atividadeService.criar(request(1L, 99L)));
        verify(atividadeRepository, never()).save(any());
    }

    @Test
    void criarFalhaQuandoProblemaNaoExiste() {
        when(problemaService.buscar(99L)).thenThrow(new RecursoNaoEncontradoException("Problema não encontrado."));

        assertThrows(RecursoNaoEncontradoException.class, () -> atividadeService.criar(request(99L, 2L)));
        verify(atividadeRepository, never()).save(any());
    }

    @Test
    void criarFalhaQuandoTurmaEstaEncerrada() {
        turma.encerrar();
        mockarAssociacoes();

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividadeService.criar(request(1L, 2L)));

        assertEquals("Turmas encerradas não podem receber novas atividades.", erro.getMessage());
        verify(atividadeRepository, never()).save(any());
    }

    @Test
    void encerrarConcluiAtividade() {
        Atividade atividade = new Atividade(problema, turma, estrategia, llm, "Lab 1", "Descrição", prazo);
        when(atividadeRepository.findById(5L)).thenReturn(Optional.of(atividade));

        assertEquals(StatusAtividade.CONCLUIDA, atividadeService.encerrar(5L).getStatus());
    }

    @Test
    void listarDoEstudanteRetornaAtividadesDasSuasTurmas() {
        Estudante estudante = new Estudante("Ana", "123", "ana@email.com");
        turma.adicionarEstudante(estudante);
        Atividade atividade = new Atividade(problema, turma, estrategia, llm, "Lab 1", "Descrição", prazo);
        when(estudanteService.buscar("123")).thenReturn(estudante);
        when(atividadeRepository.findByTurmaEstudantesMatricula("123")).thenReturn(List.of(atividade));

        List<AtividadeEstudanteResponse> atividades = atividadeService.listarDoEstudante("123");

        assertEquals(1, atividades.size());
        AtividadeEstudanteResponse resposta = atividades.get(0);
        assertEquals("Lab 1", resposta.titulo());
        assertEquals("POO", resposta.turma());
        assertEquals("Sistema de biblioteca", resposta.problema());
        assertEquals("Requisitos funcionais", resposta.requisitosFuncionais());
        assertEquals("Requisitos de projeto", resposta.requisitosDeProjeto());
        assertEquals("Smells", resposta.estrategiaAvaliacao());
        assertEquals(prazo, resposta.prazo());
        assertEquals(StatusAtividade.ABERTA, resposta.status());
    }

    @Test
    void buscarDoEstudanteNegaAcessoAAtividadeDeOutraTurma() {
        Estudante estudante = new Estudante("Ana", "123", "ana@email.com");
        Atividade atividade = new Atividade(problema, turma, estrategia, llm, "Lab 1", "Descrição", prazo);
        when(estudanteService.buscar("123")).thenReturn(estudante);
        when(atividadeRepository.findById(5L)).thenReturn(Optional.of(atividade));

        assertThrows(AcessoNegadoException.class, () -> atividadeService.buscarDoEstudante("123", 5L));
    }

    @Test
    void buscarDoEstudanteMostraAtividadeConcluidaSemAceitarSubmissoes() {
        Estudante estudante = new Estudante("Ana", "123", "ana@email.com");
        turma.adicionarEstudante(estudante);
        Atividade atividade = new Atividade(problema, turma, estrategia, llm, "Lab 1", "Descrição", prazo);
        atividade.encerrar();
        when(estudanteService.buscar("123")).thenReturn(estudante);
        when(atividadeRepository.findById(5L)).thenReturn(Optional.of(atividade));

        AtividadeEstudanteResponse resposta = atividadeService.buscarDoEstudante("123", 5L);

        assertEquals(StatusAtividade.CONCLUIDA, resposta.status());
        assertEquals(false, resposta.aceitaSubmissoes());
    }

    @Test
    void listarDaTurmaRetornaAsAtividadesDaTurmaNaOrdemDoRepositorio() {
        Atividade primeira = new Atividade(problema, turma, estrategia, llm, "Lab 1", "Descrição", prazo);
        Atividade segunda = new Atividade(problema, turma, estrategia, llm, "Lab 2", "Descrição", prazo);
        when(atividadeRepository.findByTurmaIdOrderByIdAsc(2L)).thenReturn(List.of(primeira, segunda));

        List<Atividade> atividades = atividadeService.listarDaTurma(2L);

        assertEquals(List.of(primeira, segunda), atividades);
    }

    @Test
    void listarDaTurmaSemAtividadesRetornaListaVazia() {
        when(atividadeRepository.findByTurmaIdOrderByIdAsc(3L)).thenReturn(List.of());

        assertTrue(atividadeService.listarDaTurma(3L).isEmpty());
    }

    // LLMs adicionais da atividade

    @Test
    void criarComLlmsAdicionaisAssociaPadraoEAdicional() {
        mockarAssociacoes();
        ModeloLlm adicional = new ModeloLlm("gpt-4o", "https://api.openai.com/v1", "chave2");
        when(modeloLlmService.buscar(5L)).thenReturn(adicional);
        when(atividadeRepository.save(any(Atividade.class))).thenAnswer(i -> i.getArgument(0));

        Atividade atividade = atividadeService.criar(
                new AtividadeRequest(1L, 2L, 3L, 4L, "Lab 1", "Descrição", prazo, List.of(4L, 5L)));

        assertSame(llm, atividade.getLlmPadrao());
        assertEquals(2, atividade.modelosDeAvaliacao().size());
        assertSame(llm, atividade.modelosDeAvaliacao().get(0));
        assertSame(adicional, atividade.modelosDeAvaliacao().get(1));
        assertEquals(1, atividade.getLlmsAdicionais().size());
        assertSame(adicional, atividade.getLlmsAdicionais().get(0));
    }

    @Test
    void criarSemAdicionaisMantemApenasOPadrao() {
        mockarAssociacoes();
        when(atividadeRepository.save(any(Atividade.class))).thenAnswer(i -> i.getArgument(0));

        Atividade atividade = atividadeService.criar(request(1L, 2L));

        assertEquals(1, atividade.modelosDeAvaliacao().size());
        assertSame(llm, atividade.modelosDeAvaliacao().get(0));
        assertEquals(0, atividade.getLlmsAdicionais().size());
    }

    @Test
    void criarIgnoraOPadraoNaListaDeAdicionais() {
        mockarAssociacoes();
        when(atividadeRepository.save(any(Atividade.class))).thenAnswer(i -> i.getArgument(0));

        Atividade atividade = atividadeService.criar(
                new AtividadeRequest(1L, 2L, 3L, 4L, "Lab 1", "Descrição", prazo, List.of(4L)));

        assertEquals(1, atividade.modelosDeAvaliacao().size());
        assertSame(llm, atividade.modelosDeAvaliacao().get(0));
        assertEquals(0, atividade.getLlmsAdicionais().size());
    }

    @Test
    void criarComAdicionalInexistentePropagaNaoEncontrado() {
        mockarAssociacoes();
        when(modeloLlmService.buscar(99L)).thenThrow(new RecursoNaoEncontradoException("Modelo de LLM não encontrado."));

        assertThrows(RecursoNaoEncontradoException.class, () -> atividadeService.criar(
                new AtividadeRequest(1L, 2L, 3L, 4L, "Lab 1", "Descrição", prazo, List.of(99L))));
        verify(atividadeRepository, never()).save(any());
    }

    // Validação dos campos obrigatórios (US6)

    private void assertCamposObrigatorios(AtividadeRequest dados, String mensagem) {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividadeService.criar(dados));
        assertEquals(mensagem, erro.getMessage());
        verify(atividadeRepository, never()).save(any());
    }

    @Test
    void criarExigeDados() {
        assertCamposObrigatorios(null, "Turma, problema, estratégia de avaliação e LLM padrão são obrigatórios.");
    }

    @Test
    void criarExigeProblema() {
        assertCamposObrigatorios(request(null, 2L),
                "Turma, problema, estratégia de avaliação e LLM padrão são obrigatórios.");
    }

    @Test
    void criarExigeEstrategia() {
        assertCamposObrigatorios(new AtividadeRequest(1L, 2L, null, 4L, "Lab 1", "Descrição", prazo),
                "Turma, problema, estratégia de avaliação e LLM padrão são obrigatórios.");
    }

    @Test
    void criarExigeDescricao() {
        assertCamposObrigatorios(new AtividadeRequest(1L, 2L, 3L, 4L, "Lab 1", "", prazo),
                "Título, descrição e prazo para submissão são obrigatórios.");
    }

    @Test
    void criarExigePrazo() {
        assertCamposObrigatorios(new AtividadeRequest(1L, 2L, 3L, 4L, "Lab 1", "Descrição", null),
                "Título, descrição e prazo para submissão são obrigatórios.");
    }

    @Test
    void criarIgnoraIdsNulosNaListaDeAdicionais() {
        mockarAssociacoes();
        when(atividadeRepository.save(any(Atividade.class))).thenAnswer(i -> i.getArgument(0));
        List<Long> adicionais = new ArrayList<>();
        adicionais.add(null);

        Atividade atividade = atividadeService.criar(
                new AtividadeRequest(1L, 2L, 3L, 4L, "Lab 1", "Descrição", prazo, adicionais));

        assertTrue(atividade.getLlmsAdicionais().isEmpty());
    }

    @Test
    void criarComOMesmoAdicionalRepetidoAssociaUmaUnicaVez() {
        mockarAssociacoes();
        ModeloLlm adicional = new ModeloLlm("gpt-4o", "https://api.openai.com/v1", "chave2");
        when(modeloLlmService.buscar(5L)).thenReturn(adicional);
        when(atividadeRepository.save(any(Atividade.class))).thenAnswer(i -> i.getArgument(0));

        Atividade atividade = atividadeService.criar(
                new AtividadeRequest(1L, 2L, 3L, 4L, "Lab 1", "Descrição", prazo, List.of(5L, 5L)));

        assertEquals(1, atividade.getLlmsAdicionais().size());
    }

    // Configuração dos LLMs da atividade (US18)

    private Atividade atividadeComLlmPadrao() {
        return new Atividade(problema, turma, estrategia, llm, "Lab 1", "Descrição", prazo);
    }

    @Test
    void adicionarLlmConfiguraOModeloComoAdicionalMantendoOPadrao() {
        Atividade atividade = atividadeComLlmPadrao();
        ModeloLlm adicional = new ModeloLlm("gpt-4o", "https://api.openai.com/v1", "chave2");
        when(atividadeRepository.findById(7L)).thenReturn(Optional.of(atividade));
        when(modeloLlmService.buscar(5L)).thenReturn(adicional);

        Atividade resultado = atividadeService.adicionarLlm(7L, new LlmAdicionalRequest(5L));

        assertSame(llm, resultado.getLlmPadrao());
        assertEquals(List.of(adicional), resultado.getLlmsAdicionais());
    }

    @Test
    void adicionarLlmQueJaEhOPadraoRejeita() {
        Atividade atividade = atividadeComLlmPadrao();
        when(atividadeRepository.findById(7L)).thenReturn(Optional.of(atividade));
        when(modeloLlmService.buscar(4L)).thenReturn(llm);

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividadeService.adicionarLlm(7L, new LlmAdicionalRequest(4L)));

        assertEquals("O modelo de LLM já está configurado nesta atividade.", erro.getMessage());
        assertTrue(atividade.getLlmsAdicionais().isEmpty());
    }

    @Test
    void adicionarLlmJaAdicionadoRejeita() {
        Atividade atividade = atividadeComLlmPadrao();
        ModeloLlm adicional = new ModeloLlm("gpt-4o", "https://api.openai.com/v1", "chave2");
        atividade.configurarLlmAdicional(adicional);
        when(atividadeRepository.findById(7L)).thenReturn(Optional.of(atividade));
        when(modeloLlmService.buscar(5L)).thenReturn(adicional);

        assertThrows(IllegalArgumentException.class,
                () -> atividadeService.adicionarLlm(7L, new LlmAdicionalRequest(5L)));

        assertEquals(1, atividade.getLlmsAdicionais().size());
    }

    @Test
    void adicionarLlmExigeOIdDoModelo() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividadeService.adicionarLlm(7L, new LlmAdicionalRequest(null)));

        assertEquals("O modelo de LLM a ser adicionado é obrigatório.", erro.getMessage());
        verifyNoInteractions(atividadeRepository, modeloLlmService);
    }

    @Test
    void adicionarLlmExigeCorpo() {
        assertThrows(IllegalArgumentException.class, () -> atividadeService.adicionarLlm(7L, null));

        verifyNoInteractions(atividadeRepository, modeloLlmService);
    }

    @Test
    void adicionarLlmEmAtividadeInexistenteLancaNaoEncontrado() {
        when(atividadeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNaoEncontradoException.class,
                () -> atividadeService.adicionarLlm(99L, new LlmAdicionalRequest(5L)));

        verifyNoInteractions(modeloLlmService);
    }

    @Test
    void adicionarLlmInexistenteLancaNaoEncontrado() {
        when(atividadeRepository.findById(7L)).thenReturn(Optional.of(atividadeComLlmPadrao()));
        when(modeloLlmService.buscar(99L)).thenThrow(new RecursoNaoEncontradoException("Modelo de LLM não encontrado."));

        assertThrows(RecursoNaoEncontradoException.class,
                () -> atividadeService.adicionarLlm(7L, new LlmAdicionalRequest(99L)));
    }

    @Test
    void removerLlmTiraOAdicionalSemAlterarOPadrao() {
        Atividade atividade = atividadeComLlmPadrao();
        ModeloLlm adicional = new ModeloLlm("gpt-4o", "https://api.openai.com/v1", "chave2");
        atividade.configurarLlmAdicional(adicional);
        when(atividadeRepository.findById(7L)).thenReturn(Optional.of(atividade));
        when(modeloLlmService.buscar(5L)).thenReturn(adicional);

        atividadeService.removerLlm(7L, 5L);

        assertTrue(atividade.getLlmsAdicionais().isEmpty());
        assertSame(llm, atividade.getLlmPadrao());
    }

    @Test
    void removerLlmPadraoRejeita() {
        Atividade atividade = atividadeComLlmPadrao();
        when(atividadeRepository.findById(7L)).thenReturn(Optional.of(atividade));
        when(modeloLlmService.buscar(4L)).thenReturn(llm);

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> atividadeService.removerLlm(7L, 4L));

        assertEquals("O LLM padrão não pode ser removido da atividade.", erro.getMessage());
    }

    @Test
    void removerLlmNaoConfiguradoRejeita() {
        Atividade atividade = atividadeComLlmPadrao();
        ModeloLlm outro = new ModeloLlm("gpt-4o", "https://api.openai.com/v1", "chave2");
        when(atividadeRepository.findById(7L)).thenReturn(Optional.of(atividade));
        when(modeloLlmService.buscar(5L)).thenReturn(outro);

        assertThrows(IllegalArgumentException.class, () -> atividadeService.removerLlm(7L, 5L));
    }

    @Test
    void removerLlmEmAtividadeInexistenteLancaNaoEncontrado() {
        when(atividadeRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNaoEncontradoException.class, () -> atividadeService.removerLlm(99L, 5L));

        verifyNoInteractions(modeloLlmService);
    }
}

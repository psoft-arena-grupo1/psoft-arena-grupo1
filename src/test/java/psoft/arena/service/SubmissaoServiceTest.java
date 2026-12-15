package psoft.arena.service;

import psoft.arena.exception.TransicaoInvalidaException;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import psoft.arena.dto.AcompanhamentoSubmissaoResponse;
import psoft.arena.dto.DetalheSubmissaoResponse;
import psoft.arena.dto.ResumoSubmissaoResponse;
import psoft.arena.dto.SubmissaoRequest;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.exception.RecursoNaoEncontradoException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.EstrategiaAvaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.HistoricoSubmissao;
import psoft.arena.model.ModeloLlm;
import psoft.arena.model.Problema;
import psoft.arena.model.StatusSubmissao;
import psoft.arena.model.Submissao;
import psoft.arena.model.TipoEstrategia;
import psoft.arena.model.Turma;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.SubmissaoRepository;

@ExtendWith(MockitoExtension.class)
class SubmissaoServiceTest {

    private static final String CODIGO = "public class Biblioteca { }";

    @Mock
    private SubmissaoRepository submissaoRepository;
    @Mock
    private AtividadeService atividadeService;
    @Mock
    private EstudanteService estudanteService;
    @Mock
    private ApplicationEventPublisher eventos;
    @Mock
    private AvaliacaoRepository avaliacaoRepository;
    @InjectMocks
    private SubmissaoService submissaoService;

    private Estudante estudante;
    private Atividade atividade;

    @BeforeEach
    void setUp() {
        estudante = new Estudante("Maria", "123", "maria@email.com");
        Turma turma = new Turma("POO", "P1", "2026.1", "Prof. Silva");
        turma.adicionarEstudante(estudante);
        atividade = new Atividade(new Problema("Biblioteca", "d", "rf", "rp"), turma,
                new EstrategiaAvaliacao("Smells", TipoEstrategia.CODE_SMELLS, "d", "p"),
                new ModeloLlm("grok-3", "https://api.x.ai/v1", "chave"), "Lab 1", "Descrição",
                LocalDateTime.now().plusDays(7));
    }

    private List<HistoricoSubmissao> mudancasPublicadas() {
        ArgumentCaptor<Object> eventosPublicados = ArgumentCaptor.forClass(Object.class);
        verify(eventos, atLeast(0)).publishEvent(eventosPublicados.capture());
        return eventosPublicados.getAllValues().stream()
                .filter(StatusSubmissaoAlteradoEvent.class::isInstance)
                .map(evento -> ((StatusSubmissaoAlteradoEvent) evento).registro())
                .toList();
    }

    private HistoricoSubmissao unicaMudancaPublicada() {
        List<HistoricoSubmissao> mudancas = mudancasPublicadas();
        assertEquals(1, mudancas.size());
        return mudancas.get(0);
    }

    private void mockarBuscas() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(estudanteService.buscar("123")).thenReturn(estudante);
    }

    private Submissao novaSubmissao() {
        return new Submissao(estudante, atividade, CODIGO, 1);
    }

    @Test
    void primeiraSubmissaoTemVersaoUmEStatusSubmetida() {
        mockarBuscas();
        when(submissaoRepository.countByEstudanteMatriculaAndAtividadeId("123", 1L)).thenReturn(0L);
        when(submissaoRepository.save(any(Submissao.class))).thenAnswer(i -> i.getArgument(0));

        Submissao submissao = submissaoService.submeter(1L, new SubmissaoRequest("123", CODIGO));

        assertEquals(1, submissao.getVersao());
        assertEquals(StatusSubmissao.SUBMETIDA, submissao.getStatus());
        assertSame(estudante, submissao.getEstudante());
        assertSame(atividade, submissao.getAtividade());
        assertEquals(CODIGO, submissao.getCodigoFonte());
        verify(submissaoRepository).save(submissao);
    }

    @Test
    void novaSubmissaoDoMesmoEstudanteNaMesmaAtividadeIncrementaAVersao() {
        mockarBuscas();
        when(submissaoRepository.countByEstudanteMatriculaAndAtividadeId("123", 1L)).thenReturn(2L);
        when(submissaoRepository.save(any(Submissao.class))).thenAnswer(i -> i.getArgument(0));

        Submissao submissao = submissaoService.submeter(1L, new SubmissaoRequest("123", CODIGO));

        assertEquals(3, submissao.getVersao());
    }

    @Test
    void matriculaComEspacosEhNormalizadaNaBusca() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(estudanteService.buscar(" 123 ")).thenReturn(estudante);
        when(submissaoRepository.countByEstudanteMatriculaAndAtividadeId("123", 1L)).thenReturn(0L);
        when(submissaoRepository.save(any(Submissao.class))).thenAnswer(i -> i.getArgument(0));

        Submissao submissao = submissaoService.submeter(1L, new SubmissaoRequest(" 123 ", CODIGO));

        assertEquals("123", submissao.getEstudante().getMatricula());
    }

    @Test
    void exigeMatricula() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> submissaoService.submeter(1L, new SubmissaoRequest(" ", CODIGO)));

        assertEquals("A matrícula do estudante é obrigatória.", erro.getMessage());
        verify(submissaoRepository, never()).save(any());
    }

    @Test
    void exigeCorpoDaRequisicao() {
        assertThrows(IllegalArgumentException.class, () -> submissaoService.submeter(1L, null));
        verify(submissaoRepository, never()).save(any());
    }

    @Test
    void falhaQuandoAtividadeNaoExiste() {
        when(atividadeService.buscar(99L)).thenThrow(new RecursoNaoEncontradoException("Atividade não encontrada."));

        assertThrows(RecursoNaoEncontradoException.class,
                () -> submissaoService.submeter(99L, new SubmissaoRequest("123", CODIGO)));
        verify(submissaoRepository, never()).save(any());
    }

    @Test
    void falhaQuandoEstudanteNaoExiste() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(estudanteService.buscar("999")).thenThrow(new RecursoNaoEncontradoException("Estudante não encontrado."));

        assertThrows(RecursoNaoEncontradoException.class,
                () -> submissaoService.submeter(1L, new SubmissaoRequest("999", CODIGO)));
        verify(submissaoRepository, never()).save(any());
    }

    @Test
    void negaAcessoQuandoEstudanteNaoPertenceATurmaDaAtividade() {
        Estudante outro = new Estudante("João", "456", "joao@email.com");
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(estudanteService.buscar("456")).thenReturn(outro);

        AcessoNegadoException erro = assertThrows(AcessoNegadoException.class,
                () -> submissaoService.submeter(1L, new SubmissaoRequest("456", CODIGO)));

        assertEquals("Somente estudantes da turma da atividade podem realizar submissões.", erro.getMessage());
        verify(submissaoRepository, never()).save(any());
    }

    @Test
    void negaAcessoQuandoEstudanteFoiRemovidoDaTurma() {
        atividade.getTurma().removerEstudante("123");
        mockarBuscas();

        assertThrows(AcessoNegadoException.class,
                () -> submissaoService.submeter(1L, new SubmissaoRequest("123", CODIGO)));
        verify(submissaoRepository, never()).save(any());
    }

    @Test
    void falhaQuandoAtividadeEstaConcluida() {
        atividade.encerrar();
        mockarBuscas();
        when(submissaoRepository.countByEstudanteMatriculaAndAtividadeId("123", 1L)).thenReturn(0L);

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> submissaoService.submeter(1L, new SubmissaoRequest("123", CODIGO)));

        assertEquals("Atividades concluídas não aceitam novas submissões.", erro.getMessage());
        verify(submissaoRepository, never()).save(any());
    }

    @Test
    void falhaQuandoCodigoNaoEhJava() {
        mockarBuscas();
        when(submissaoRepository.countByEstudanteMatriculaAndAtividadeId("123", 1L)).thenReturn(0L);

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> submissaoService.submeter(1L, new SubmissaoRequest("123", "print('oi')")));

        assertEquals("A solução deve ser submetida em Java.", erro.getMessage());
        verify(submissaoRepository, never()).save(any());
    }

    // Encaminhamento para a fila, transições e consultas

    @Test
    void submeterPublicaEventoComOIdDaSubmissaoSemNotificar() {
        mockarBuscas();
        when(submissaoRepository.countByEstudanteMatriculaAndAtividadeId("123", 1L)).thenReturn(0L);
        when(submissaoRepository.save(any(Submissao.class))).thenAnswer(i -> {
            Submissao salva = i.getArgument(0);
            ReflectionTestUtils.setField(salva, "id", 10L);
            return salva;
        });

        Submissao submissao = submissaoService.submeter(1L, new SubmissaoRequest("123", CODIGO));

        assertEquals(StatusSubmissao.SUBMETIDA, submissao.getStatus());
        verify(eventos).publishEvent(new SubmissaoCriadaEvent(10L));
        assertTrue(mudancasPublicadas().isEmpty());
    }

    @Test
    void submissaoRejeitadaNaoEhEncaminhadaParaAFila() {
        mockarBuscas();
        when(submissaoRepository.countByEstudanteMatriculaAndAtividadeId("123", 1L)).thenReturn(0L);

        assertThrows(IllegalArgumentException.class,
                () -> submissaoService.submeter(1L, new SubmissaoRequest("123", "print('oi')")));

        verifyNoInteractions(eventos);
    }

    @Test
    void encaminharPassaParaEmFilaENotificaOEstudante() {
        Submissao submissao = novaSubmissao();
        when(submissaoRepository.findById(1L)).thenReturn(Optional.of(submissao));

        submissaoService.encaminhar(1L);

        assertEquals(StatusSubmissao.EM_FILA, submissao.getStatus());
        HistoricoSubmissao registro = unicaMudancaPublicada();
        assertEquals(StatusSubmissao.SUBMETIDA, registro.getStatusAnterior());
        assertEquals(StatusSubmissao.EM_FILA, registro.getStatusNovo());
    }

    @Test
    void fluxoCompletoPeloServicePassaPorTodosOsEstadosENotificaCadaMudanca() {
        Submissao submissao = novaSubmissao();
        when(submissaoRepository.findById(1L)).thenReturn(Optional.of(submissao));

        submissaoService.encaminhar(1L);
        Submissao emProcessamento = submissaoService.iniciarProcessamento(1L);
        assertSame(submissao, emProcessamento);
        assertEquals(StatusSubmissao.PROCESSANDO, emProcessamento.getStatus());
        submissaoService.concluir(1L);

        assertEquals(StatusSubmissao.CONCLUIDA, submissao.getStatus());
        assertEquals(4, submissao.getHistorico().size());
        assertEquals(List.of(StatusSubmissao.EM_FILA, StatusSubmissao.PROCESSANDO, StatusSubmissao.CONCLUIDA),
                mudancasPublicadas().stream().map(HistoricoSubmissao::getStatusNovo).toList());
    }

    @Test
    void concluirPublicaAMudancaParaConcluida() {
        Submissao submissao = novaSubmissao();
        submissao.encaminhar();
        submissao.iniciarProcessamento();
        when(submissaoRepository.findById(1L)).thenReturn(Optional.of(submissao));

        submissaoService.concluir(1L);

        assertEquals(StatusSubmissao.CONCLUIDA, unicaMudancaPublicada().getStatusNovo());
    }

    @Test
    void falharMarcaASubmissaoComoFalhaENotifica() {
        Submissao submissao = novaSubmissao();
        submissao.encaminhar();
        submissao.iniciarProcessamento();
        when(submissaoRepository.findById(1L)).thenReturn(Optional.of(submissao));

        submissaoService.falhar(1L);

        assertEquals(StatusSubmissao.FALHA, submissao.getStatus());
        HistoricoSubmissao registro = unicaMudancaPublicada();
        assertEquals(StatusSubmissao.PROCESSANDO, registro.getStatusAnterior());
        assertEquals(StatusSubmissao.FALHA, registro.getStatusNovo());
    }

    @Test
    void transicaoInvalidaNaoNotificaENaoAlteraASubmissao() {
        Submissao submissao = novaSubmissao();
        when(submissaoRepository.findById(1L)).thenReturn(Optional.of(submissao));

        assertThrows(IllegalStateException.class, () -> submissaoService.concluir(1L));

        assertEquals(StatusSubmissao.SUBMETIDA, submissao.getStatus());
        assertEquals(1, submissao.getHistorico().size());
        verifyNoInteractions(eventos);
    }

    @Test
    void transicoesDeSubmissaoInexistenteLancamNaoEncontrado() {
        when(submissaoRepository.findById(99L)).thenReturn(Optional.empty());

        RecursoNaoEncontradoException erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> submissaoService.encaminhar(99L));
        assertEquals("Submissão não encontrada.", erro.getMessage());
        assertThrows(RecursoNaoEncontradoException.class, () -> submissaoService.iniciarProcessamento(99L));
        assertThrows(RecursoNaoEncontradoException.class, () -> submissaoService.concluir(99L));
        assertThrows(RecursoNaoEncontradoException.class, () -> submissaoService.falhar(99L));
        verifyNoInteractions(eventos);
    }

    @Test
    void listarDoEstudanteRetornaResumoDeCadaSubmissao() {
        Submissao primeira = new Submissao(estudante, atividade, CODIGO, 1);
        Submissao segunda = new Submissao(estudante, atividade, CODIGO, 2);
        segunda.encaminhar();
        when(estudanteService.buscar("123")).thenReturn(estudante);
        when(submissaoRepository.findByEstudanteMatriculaOrderByDataHoraDesc("123"))
                .thenReturn(List.of(segunda, primeira));

        List<ResumoSubmissaoResponse> respostas = submissaoService.listarDoEstudante("123");

        assertEquals(2, respostas.size());
        assertEquals(2, respostas.get(0).versao());
        assertEquals(StatusSubmissao.EM_FILA, respostas.get(0).status());
        assertEquals("Lab 1", respostas.get(0).atividadeTitulo());
        assertEquals("POO", respostas.get(0).turmaNome());
        assertNull(respostas.get(0).nota());
        assertEquals(1, respostas.get(1).versao());
        assertEquals(StatusSubmissao.SUBMETIDA, respostas.get(1).status());
        assertEquals("123", respostas.get(1).matricula());
    }

    @Test
    void buscarDoEstudanteRetornaDetalheComHistoricoDaSubmissao() {
        Submissao submissao = novaSubmissao();
        when(estudanteService.buscar("123")).thenReturn(estudante);
        when(submissaoRepository.findByIdAndEstudanteMatricula(5L, "123")).thenReturn(Optional.of(submissao));

        DetalheSubmissaoResponse resposta = submissaoService.buscarDoEstudante("123", 5L);

        assertEquals("123", resposta.matricula());
        assertEquals(StatusSubmissao.SUBMETIDA, resposta.status());
        assertEquals(CODIGO, resposta.codigoFonte());
        assertNull(resposta.nota());
        assertNull(resposta.avaliacao());
        assertEquals(1, resposta.historico().size());
        assertNull(resposta.historico().get(0).statusAnterior());
        assertEquals(StatusSubmissao.SUBMETIDA, resposta.historico().get(0).statusNovo());
    }

    @Test
    void historicoApresentaANotaQuandoAAvaliacaoFoiConcluida() {
        Submissao submissao = novaSubmissao();
        ReflectionTestUtils.setField(submissao, "id", 5L);
        Avaliacao avaliacao = new Avaliacao(submissao);
        avaliacao.concluir(new BigDecimal("7.5"), "Usa State", "Bom uso de padrões.");
        when(estudanteService.buscar("123")).thenReturn(estudante);
        when(submissaoRepository.findByEstudanteMatriculaOrderByDataHoraDesc("123")).thenReturn(List.of(submissao));
        when(avaliacaoRepository.findBySubmissaoId(5L)).thenReturn(Optional.of(avaliacao));

        List<ResumoSubmissaoResponse> respostas = submissaoService.listarDoEstudante("123");

        assertEquals(new BigDecimal("7.5"), respostas.get(0).nota());
    }

    @Test
    void historicoNaoApresentaNotaDeAvaliacaoQueFalhou() {
        Submissao submissao = novaSubmissao();
        ReflectionTestUtils.setField(submissao, "id", 5L);
        Avaliacao avaliacao = new Avaliacao(submissao);
        avaliacao.falhar("O modelo grok-3 respondeu com erro HTTP 500.");
        when(estudanteService.buscar("123")).thenReturn(estudante);
        when(submissaoRepository.findByEstudanteMatriculaOrderByDataHoraDesc("123")).thenReturn(List.of(submissao));
        when(avaliacaoRepository.findBySubmissaoId(5L)).thenReturn(Optional.of(avaliacao));

        List<ResumoSubmissaoResponse> respostas = submissaoService.listarDoEstudante("123");

        assertNull(respostas.get(0).nota());
    }

    @Test
    void detalheApresentaNotaEResultadoQuandoAAvaliacaoFoiConcluida() {
        Submissao submissao = novaSubmissao();
        ReflectionTestUtils.setField(submissao, "id", 5L);
        Avaliacao avaliacao = new Avaliacao(submissao);
        avaliacao.concluir(new BigDecimal("9"), "Usa State\nUsa Observer", "Excelente.");
        when(estudanteService.buscar("123")).thenReturn(estudante);
        when(submissaoRepository.findByIdAndEstudanteMatricula(5L, "123")).thenReturn(Optional.of(submissao));
        when(avaliacaoRepository.findBySubmissaoId(5L)).thenReturn(Optional.of(avaliacao));

        DetalheSubmissaoResponse resposta = submissaoService.buscarDoEstudante("123", 5L);

        assertEquals(new BigDecimal("9"), resposta.nota());
        assertEquals(new BigDecimal("9"), resposta.avaliacao().nota());
        assertEquals("Excelente.", resposta.avaliacao().justificativa());
        assertEquals(List.of("Usa State", "Usa Observer"), resposta.avaliacao().evidencias());
    }

    @Test
    void detalheNaoApresentaResultadoDeAvaliacaoQueFalhou() {
        Submissao submissao = novaSubmissao();
        ReflectionTestUtils.setField(submissao, "id", 5L);
        Avaliacao avaliacao = new Avaliacao(submissao);
        avaliacao.falhar("Falha de comunicação.");
        when(estudanteService.buscar("123")).thenReturn(estudante);
        when(submissaoRepository.findByIdAndEstudanteMatricula(5L, "123")).thenReturn(Optional.of(submissao));
        when(avaliacaoRepository.findBySubmissaoId(5L)).thenReturn(Optional.of(avaliacao));

        DetalheSubmissaoResponse resposta = submissaoService.buscarDoEstudante("123", 5L);

        assertNull(resposta.nota());
        assertNull(resposta.avaliacao());
    }

    @Test
    void buscarSubmissaoDeOutroEstudanteOuInexistenteLancaNaoEncontrado() {
        Estudante outro = new Estudante("João", "456", "joao@email.com");
        when(estudanteService.buscar("456")).thenReturn(outro);
        when(submissaoRepository.findByIdAndEstudanteMatricula(5L, "456")).thenReturn(Optional.empty());

        RecursoNaoEncontradoException erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> submissaoService.buscarDoEstudante("456", 5L));

        assertEquals("Submissão não encontrada.", erro.getMessage());
    }

    @Test
    void reprocessarVoltaParaEmFilaNotificaEPublicaEventoSemCriarNovaSubmissao() {
        Submissao submissao = novaSubmissao();
        submissao.encaminhar();
        submissao.iniciarProcessamento();
        submissao.falhar();
        when(submissaoRepository.findById(1L)).thenReturn(Optional.of(submissao));

        AcompanhamentoSubmissaoResponse resposta = submissaoService.reprocessar(1L, PROFESSOR);

        assertEquals(StatusSubmissao.EM_FILA, resposta.status());
        assertEquals(5, resposta.historico().size());
        HistoricoSubmissao registro = unicaMudancaPublicada();
        assertEquals(StatusSubmissao.FALHA, registro.getStatusAnterior());
        assertEquals(StatusSubmissao.EM_FILA, registro.getStatusNovo());
        verify(eventos).publishEvent(any(SubmissaoReprocessadaEvent.class));
        verify(submissaoRepository, never()).save(any());
    }

    @Test
    void reprocessarSubmissaoQueNaoFalhouNaoNotificaNemReenfileira() {
        Submissao submissao = novaSubmissao();
        when(submissaoRepository.findById(1L)).thenReturn(Optional.of(submissao));

        assertThrows(TransicaoInvalidaException.class, () -> submissaoService.reprocessar(1L, PROFESSOR));

        assertEquals(StatusSubmissao.SUBMETIDA, submissao.getStatus());
        verifyNoInteractions(eventos);
    }

    @Test
    void reprocessarSubmissaoInexistenteLancaNaoEncontrado() {
        when(submissaoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNaoEncontradoException.class, () -> submissaoService.reprocessar(99L, PROFESSOR));
    }

    @Test
    void reprocessarSemProfessorLanca401SemBuscarSubmissao() {
        assertThrows(NaoAutenticadoException.class, () -> submissaoService.reprocessar(1L, null));
        assertThrows(NaoAutenticadoException.class, () -> submissaoService.reprocessar(1L, " "));

        verifyNoInteractions(submissaoRepository, eventos);
    }

    @Test
    void reprocessarPorProfessorDeOutraTurmaLanca403SemAlterarSubmissao() {
        Submissao submissao = novaSubmissao();
        submissao.encaminhar();
        submissao.iniciarProcessamento();
        submissao.falhar();
        when(submissaoRepository.findById(1L)).thenReturn(Optional.of(submissao));

        assertThrows(AcessoNegadoException.class, () -> submissaoService.reprocessar(1L, "Prof. Souza"));

        assertEquals(StatusSubmissao.FALHA, submissao.getStatus());
        verifyNoInteractions(eventos);
    }

    // US14 - Consulta das submissões de uma atividade pelo professor

    private static final String PROFESSOR = "Prof. Silva";

    @Test
    void listarDaAtividadeSemFiltroRetornaTodasAsSubmissoes() {
        Submissao submissao = novaSubmissao();
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(submissao));

        List<ResumoSubmissaoResponse> respostas = submissaoService.listarDaAtividade(1L, PROFESSOR, null);

        assertEquals(1, respostas.size());
        assertEquals("123", respostas.get(0).matricula());
        assertEquals("Maria", respostas.get(0).estudanteNome());
        verify(submissaoRepository, never()).findByAtividadeIdAndStatusOrderByDataHoraDesc(any(), any());
    }

    @Test
    void listarDaAtividadeComFiltroConsultaPeloStatus() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(submissaoRepository.findByAtividadeIdAndStatusOrderByDataHoraDesc(1L, StatusSubmissao.FALHA))
                .thenReturn(List.of());

        List<ResumoSubmissaoResponse> respostas =
                submissaoService.listarDaAtividade(1L, PROFESSOR, StatusSubmissao.FALHA);

        assertTrue(respostas.isEmpty());
        verify(submissaoRepository, never()).findByAtividadeIdOrderByDataHoraDesc(any());
    }

    @Test
    void listarDaAtividadeSemProfessorLancaNaoAutenticadoSemConsultar() {
        assertThrows(NaoAutenticadoException.class, () -> submissaoService.listarDaAtividade(1L, " ", null));
        assertThrows(NaoAutenticadoException.class, () -> submissaoService.listarDaAtividade(1L, null, null));

        verifyNoInteractions(atividadeService, submissaoRepository);
    }

    @Test
    void listarDaAtividadeDeOutroProfessorNegaAcesso() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);

        assertThrows(AcessoNegadoException.class,
                () -> submissaoService.listarDaAtividade(1L, "Prof. Souza", null));

        verifyNoInteractions(submissaoRepository);
    }

    @Test
    void buscarDaAtividadeRetornaDetalheDaSubmissao() {
        Submissao submissao = novaSubmissao();
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(submissaoRepository.findByIdAndAtividadeId(5L, 1L)).thenReturn(Optional.of(submissao));

        DetalheSubmissaoResponse resposta = submissaoService.buscarDaAtividade(1L, 5L, PROFESSOR);

        assertEquals("123", resposta.matricula());
        assertEquals(CODIGO, resposta.codigoFonte());
    }

    @Test
    void buscarDaAtividadeSubmissaoDeOutraAtividadeLancaNaoEncontrado() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(submissaoRepository.findByIdAndAtividadeId(5L, 1L)).thenReturn(Optional.empty());

        assertThrows(RecursoNaoEncontradoException.class,
                () -> submissaoService.buscarDaAtividade(1L, 5L, PROFESSOR));
    }

    @Test
    void buscarDaAtividadeDeOutroProfessorNegaAcesso() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);

        assertThrows(AcessoNegadoException.class,
                () -> submissaoService.buscarDaAtividade(1L, 5L, "Prof. Souza"));

        verifyNoInteractions(submissaoRepository);
    }
}

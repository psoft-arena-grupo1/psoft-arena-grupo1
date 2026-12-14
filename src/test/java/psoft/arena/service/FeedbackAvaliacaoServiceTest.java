package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import psoft.arena.dto.AtividadeRequest;
import psoft.arena.dto.EstrategiaRequest;
import psoft.arena.dto.EstudanteRequest;
import psoft.arena.dto.FeedbackAvaliacaoRequest;
import psoft.arena.dto.FeedbackAvaliacaoResponse;
import psoft.arena.dto.MatriculaRequest;
import psoft.arena.dto.ModeloLlmRequest;
import psoft.arena.dto.ProblemaRequest;
import psoft.arena.dto.SubmissaoRequest;
import psoft.arena.dto.TurmaRequest;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.exception.RecursoNaoEncontradoException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.Submissao;
import psoft.arena.model.TipoEstrategia;
import psoft.arena.model.Turma;
import psoft.arena.repository.AvaliacaoRepository;

@SpringBootTest
@Transactional
class FeedbackAvaliacaoServiceTest {

    private static final String CODIGO = "public class Solucao { }";

    @Autowired
    private FeedbackAvaliacaoService feedbackService;
    @Autowired
    private TurmaService turmaService;
    @Autowired
    private EstudanteService estudanteService;
    @Autowired
    private ProblemaService problemaService;
    @Autowired
    private EstrategiaAvaliacaoService estrategiaService;
    @Autowired
    private ModeloLlmService modeloLlmService;
    @Autowired
    private AtividadeService atividadeService;
    @Autowired
    private SubmissaoService submissaoService;
    @Autowired
    private AvaliacaoRepository avaliacaoRepository;

    private Turma turma;
    private Atividade atividade;
    private Submissao submissao;

    @BeforeEach
    void setUp() {
        turma = turmaService.criar(new TurmaRequest("POO", "POO-1", "2026.1", "Ana"));
        estudanteService.criar(new EstudanteRequest("Maria", "123", "maria@email.com"));
        turmaService.adicionarEstudante(turma.getId(), new MatriculaRequest("123"));
        Long problemaId = problemaService.criar(new ProblemaRequest("Biblioteca", "d", "rf", "rp")).getId();
        Long estrategiaId = estrategiaService
                .criar(new EstrategiaRequest("Smells", TipoEstrategia.CODE_SMELLS, "d", "p")).getId();
        Long llmId = modeloLlmService.criar(new ModeloLlmRequest("grok-3", "https://api.x.ai/v1", "chave")).getId();
        atividade = atividadeService.criar(new AtividadeRequest(problemaId, turma.getId(), estrategiaId, llmId,
                "Lab 1", "d", LocalDateTime.of(2999, 12, 31, 23, 59)));
        submissao = submissaoService.submeter(atividade.getId(), new SubmissaoRequest("123", CODIGO));
    }

    private Avaliacao concluirAvaliacao(Submissao alvo, String nota) {
        Avaliacao avaliacao = new Avaliacao(alvo);
        avaliacao.concluir(new BigDecimal(nota), "evidencia", "justificativa");
        return avaliacaoRepository.save(avaliacao);
    }

    @Test
    void enviaEConsultaHistoricoDeFeedbacksDoEstudante() {
        Avaliacao avaliacao = concluirAvaliacao(submissao, "8.0");

        FeedbackAvaliacaoResponse primeiro = feedbackService.enviar("123", submissao.getId(),
                new FeedbackAvaliacaoRequest(false, "Discordo da nota inicial."));
        FeedbackAvaliacaoResponse segundo = feedbackService.enviar("123", submissao.getId(),
                new FeedbackAvaliacaoRequest(true, "Após reler as evidências, concordo."));

        assertEquals(avaliacao.getId(), primeiro.avaliacaoId());
        assertEquals(submissao.getId(), primeiro.submissaoId());
        assertFalse(primeiro.concorda());
        assertTrue(segundo.concorda());

        List<FeedbackAvaliacaoResponse> daSubmissao = feedbackService.listarDaSubmissaoDoEstudante("123",
                submissao.getId());
        assertEquals(2, daSubmissao.size());
        assertEquals("Discordo da nota inicial.", daSubmissao.get(0).comentario());
        assertEquals("Após reler as evidências, concordo.", daSubmissao.get(1).comentario());

        List<FeedbackAvaliacaoResponse> doEstudante = feedbackService.listarDoEstudante("123");
        assertEquals(2, doEstudante.size());
    }

    @Test
    void recusaFeedbackComRequestNuloOuAvaliacaoNaoConcluida() {
        assertThrows(IllegalArgumentException.class, () -> feedbackService.enviar("123", submissao.getId(), null));

        assertThrows(IllegalArgumentException.class, () -> feedbackService.enviar("123", submissao.getId(),
                new FeedbackAvaliacaoRequest(true, "Ainda sem avaliação.")));

        Avaliacao emProcessamento = avaliacaoRepository.save(new Avaliacao(submissao));
        assertThrows(IllegalArgumentException.class, () -> feedbackService.enviar("123", submissao.getId(),
                new FeedbackAvaliacaoRequest(true, "Em processamento.")));

        emProcessamento.falhar("Erro na API");
        avaliacaoRepository.save(emProcessamento);
        assertThrows(IllegalArgumentException.class, () -> feedbackService.enviar("123", submissao.getId(),
                new FeedbackAvaliacaoRequest(false, "Falhou.")));
    }

    @Test
    void recusaFeedbackParaSubmissaoDeOutroEstudante() {
        estudanteService.criar(new EstudanteRequest("Joao", "456", "joao@email.com"));
        turmaService.adicionarEstudante(turma.getId(), new MatriculaRequest("456"));
        concluirAvaliacao(submissao, "9.0");

        assertThrows(RecursoNaoEncontradoException.class, () -> feedbackService.enviar("456", submissao.getId(),
                new FeedbackAvaliacaoRequest(true, "Tentando comentar em submissão alheia.")));
        assertThrows(RecursoNaoEncontradoException.class,
                () -> feedbackService.listarDaSubmissaoDoEstudante("456", submissao.getId()));
    }

    @Test
    void professorResponsavelConsultaFeedbacksDaTurmaEDaAtividade() {
        concluirAvaliacao(submissao, "7.5");
        feedbackService.enviar("123", submissao.getId(), new FeedbackAvaliacaoRequest(true, "Muito bom."));

        List<FeedbackAvaliacaoResponse> daTurma = feedbackService.listarDaTurma(turma.getId(), "Ana");
        List<FeedbackAvaliacaoResponse> daAtividade = feedbackService.listarDaAtividade(atividade.getId(), "Ana");

        assertEquals(1, daTurma.size());
        assertEquals(1, daAtividade.size());
        assertEquals("123", daTurma.get(0).matriculaEstudante());
        assertEquals("Muito bom.", daAtividade.get(0).comentario());
    }

    @Test
    void professorSemIdentificacaoRecebe401AntesDe404EDeOutraTurmaRecebe403() {
        concluirAvaliacao(submissao, "7.5");
        feedbackService.enviar("123", submissao.getId(), new FeedbackAvaliacaoRequest(true, "Ok."));

        assertThrows(NaoAutenticadoException.class, () -> feedbackService.listarDaTurma(999999L, null));
        assertThrows(NaoAutenticadoException.class, () -> feedbackService.listarDaAtividade(999999L, "  "));
        assertThrows(AcessoNegadoException.class, () -> feedbackService.listarDaTurma(turma.getId(), "Carlos"));
        assertThrows(AcessoNegadoException.class, () -> feedbackService.listarDaAtividade(atividade.getId(), "Carlos"));
    }

    @Test
    void aposReprocessamentoVinculaFeedbackAAvaliacaoMaisRecenteConcluida() {
        Avaliacao tentativaFalha = new Avaliacao(submissao);
        tentativaFalha.falhar("timeout");
        avaliacaoRepository.save(tentativaFalha);

        Avaliacao tentativaConcluida = concluirAvaliacao(submissao, "9.5");

        FeedbackAvaliacaoResponse resposta = feedbackService.enviar("123", submissao.getId(),
                new FeedbackAvaliacaoRequest(true, "Ótima avaliação após reprocessamento."));

        assertEquals(tentativaConcluida.getId(), resposta.avaliacaoId());
        assertEquals(new BigDecimal("9.5"), resposta.notaAvaliacao());
    }

    @Test
    void multiplasVersoesPreservamFeedbacksNoHistoricoConsolidado() {
        Avaliacao avaliacaoV1 = concluirAvaliacao(submissao, "6.0");
        Submissao submissaoV2 = submissaoService.submeter(atividade.getId(), new SubmissaoRequest("123", CODIGO));
        Avaliacao avaliacaoV2 = concluirAvaliacao(submissaoV2, "9.0");

        feedbackService.enviar("123", submissao.getId(), new FeedbackAvaliacaoRequest(false, "Feedback v1"));
        feedbackService.enviar("123", submissaoV2.getId(), new FeedbackAvaliacaoRequest(true, "Feedback v2"));

        List<FeedbackAvaliacaoResponse> historico = feedbackService.listarDoEstudante("123");

        assertEquals(2, historico.size());
        assertEquals(1, historico.get(0).versao());
        assertEquals(avaliacaoV1.getId(), historico.get(0).avaliacaoId());
        assertEquals(2, historico.get(1).versao());
        assertEquals(avaliacaoV2.getId(), historico.get(1).avaliacaoId());
    }

    @Test
    void consultasSemFeedbacksRetornamListaVazia() {
        assertTrue(feedbackService.listarDaSubmissaoDoEstudante("123", submissao.getId()).isEmpty());
        assertTrue(feedbackService.listarDoEstudante("123").isEmpty());
        assertTrue(feedbackService.listarDaTurma(turma.getId(), "Ana").isEmpty());
        assertTrue(feedbackService.listarDaAtividade(atividade.getId(), "Ana").isEmpty());
    }
}

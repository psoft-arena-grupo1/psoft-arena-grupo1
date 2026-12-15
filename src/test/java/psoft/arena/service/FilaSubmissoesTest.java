package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import psoft.arena.dto.SubmissaoRequest;
import psoft.arena.model.Atividade;
import psoft.arena.model.EstrategiaAvaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.HistoricoSubmissao;
import psoft.arena.model.ModeloLlm;
import psoft.arena.model.Problema;
import psoft.arena.model.StatusSubmissao;
import psoft.arena.model.Submissao;
import psoft.arena.model.TipoEstrategia;
import psoft.arena.model.Turma;
import psoft.arena.repository.AtividadeRepository;
import psoft.arena.repository.EstrategiaAvaliacaoRepository;
import psoft.arena.repository.EstudanteRepository;
import psoft.arena.repository.ModeloLlmRepository;
import psoft.arena.repository.ProblemaRepository;
import psoft.arena.repository.SubmissaoRepository;
import psoft.arena.repository.TurmaRepository;

/**
 * Exercita a fila assíncrona real (thread daemon criada pelo @PostConstruct).
 * O avaliador é mockado para que o desfecho do processamento não dependa de LLM.
 */
@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:psoftarena-fila-test;DB_CLOSE_DELAY=-1")
class FilaSubmissoesTest {

    private static final String CODIGO = "public class A { }";
    private static final long ESPERA_MAXIMA_MILLIS = 10_000;

    @MockitoBean
    private AvaliadorSubmissao avaliador;

    @Autowired
    private SubmissaoService submissaoService;
    @Autowired
    private ApplicationEventPublisher eventos;
    @Autowired
    private SubmissaoRepository submissaoRepository;
    @Autowired
    private EstudanteRepository estudanteRepository;
    @Autowired
    private TurmaRepository turmaRepository;
    @Autowired
    private ProblemaRepository problemaRepository;
    @Autowired
    private EstrategiaAvaliacaoRepository estrategiaRepository;
    @Autowired
    private ModeloLlmRepository modeloLlmRepository;
    @Autowired
    private AtividadeRepository atividadeRepository;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private Long criarAtividade(String matricula) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            Estudante estudante = estudanteRepository.save(new Estudante("Ana", matricula, matricula + "@email.com"));
            Turma turma = new Turma("POO", "P" + System.nanoTime(), "2026.1", "Prof. Silva");
            turma.adicionarEstudante(estudante);
            turmaRepository.save(turma);
            Problema problema = problemaRepository.save(new Problema("Biblioteca", "d", "rf", "rp"));
            EstrategiaAvaliacao estrategia = estrategiaRepository
                    .save(new EstrategiaAvaliacao("Smells", TipoEstrategia.CODE_SMELLS, "d", "p"));
            ModeloLlm modelo = modeloLlmRepository.save(new ModeloLlm("grok-3", "https://api.x.ai/v1", "chave"));
            return atividadeRepository.save(new Atividade(problema, turma, estrategia, modelo, "Lab 1", "d",
                    LocalDateTime.now().plusDays(7))).getId();
        });
    }

    private static String novaMatricula() {
        return "MAT" + System.nanoTime();
    }

    private StatusSubmissao aguardar(Long id, StatusSubmissao esperado) throws InterruptedException {
        Supplier<StatusSubmissao> atual = () -> submissaoRepository.findById(id).orElseThrow().getStatus();
        long limite = System.currentTimeMillis() + ESPERA_MAXIMA_MILLIS;
        while (atual.get() != esperado && System.currentTimeMillis() < limite) {
            Thread.sleep(50);
        }
        return atual.get();
    }

    private List<StatusSubmissao> historico(Long id) {
        return new TransactionTemplate(transactionManager).execute(status -> submissaoRepository.findById(id)
                .orElseThrow().getHistorico().stream().map(HistoricoSubmissao::getStatusNovo).toList());
    }

    @Test
    void aoSubmeterEncaminhaEnfileiraEConcluiPelaFila() throws Exception {
        String matricula = novaMatricula();
        Long atividadeId = criarAtividade(matricula);

        Long id = submissaoService.submeter(atividadeId, new SubmissaoRequest(matricula, CODIGO)).getId();

        assertEquals(StatusSubmissao.CONCLUIDA, aguardar(id, StatusSubmissao.CONCLUIDA));
        assertEquals(List.of(StatusSubmissao.SUBMETIDA, StatusSubmissao.EM_FILA, StatusSubmissao.PROCESSANDO,
                StatusSubmissao.CONCLUIDA), historico(id));
        verify(avaliador).avaliar(argThat(submissao -> submissao != null && id.equals(submissao.getId())));
    }

    @Test
    void falhaNoEncaminharRegistraFalhaSemPropagarErroNemEnfileirar() throws Exception {
        String matricula = novaMatricula();
        Long atividadeId = criarAtividade(matricula);
        // Submissão já saiu de SUBMETIDA, então encaminhar lança TransicaoInvalidaException de forma determinística.
        Long id = new TransactionTemplate(transactionManager).execute(status -> {
            Submissao submissao = submissaoRepository
                    .save(new Submissao(estudanteRepository.findById(matricula).orElseThrow(),
                            atividadeRepository.findById(atividadeId).orElseThrow(), CODIGO, 1));
            submissao.encaminhar();
            return submissao.getId();
        });
        assertEquals(StatusSubmissao.EM_FILA, submissaoRepository.findById(id).orElseThrow().getStatus());

        assertDoesNotThrow(() -> eventos.publishEvent(new SubmissaoCriadaEvent(id)));

        assertEquals(StatusSubmissao.FALHA, submissaoRepository.findById(id).orElseThrow().getStatus());
        assertEquals(List.of(StatusSubmissao.SUBMETIDA, StatusSubmissao.EM_FILA, StatusSubmissao.FALHA),
                historico(id));
        verify(avaliador, never()).avaliar(any());
    }

    @Test
    void falhaNaAvaliacaoMarcaSubmissaoComoFalhaSemDerrubarOTrabalhador() throws Exception {
        String matricula = novaMatricula();
        Long atividadeId = criarAtividade(matricula);
        doThrow(new FalhaAvaliacaoException("O modelo grok-3 respondeu com erro HTTP 500."))
                .when(avaliador).avaliar(any());

        Long id = submissaoService.submeter(atividadeId, new SubmissaoRequest(matricula, CODIGO)).getId();

        assertEquals(StatusSubmissao.FALHA, aguardar(id, StatusSubmissao.FALHA));
        assertEquals(List.of(StatusSubmissao.SUBMETIDA, StatusSubmissao.EM_FILA,
                StatusSubmissao.PROCESSANDO, StatusSubmissao.FALHA), historico(id));
        verify(avaliador).avaliar(any(Submissao.class));
    }

    @Test
    void reprocessamentoReenfileiraSubmissaoQueFalhou() throws Exception {
        String matricula = novaMatricula();
        Long atividadeId = criarAtividade(matricula);
        doThrow(new FalhaAvaliacaoException("erro no modelo"))
                .doNothing()
                .when(avaliador).avaliar(any());

        Long id = submissaoService.submeter(atividadeId, new SubmissaoRequest(matricula, CODIGO)).getId();
        assertEquals(StatusSubmissao.FALHA, aguardar(id, StatusSubmissao.FALHA));

        submissaoService.reprocessar(id, "Prof. Silva");

        assertEquals(StatusSubmissao.CONCLUIDA, aguardar(id, StatusSubmissao.CONCLUIDA));
        assertEquals(List.of(StatusSubmissao.SUBMETIDA, StatusSubmissao.EM_FILA, StatusSubmissao.PROCESSANDO,
                StatusSubmissao.FALHA, StatusSubmissao.EM_FILA, StatusSubmissao.PROCESSANDO,
                StatusSubmissao.CONCLUIDA), historico(id));
        verify(avaliador, times(2)).avaliar(any());
    }

    @Test
    void multiplasSubmissoesSaoTodasProcessadasPelaFila() throws Exception {
        String matricula = novaMatricula();
        Long atividadeId = criarAtividade(matricula);

        List<Long> ids = List.of(
                submissaoService.submeter(atividadeId, new SubmissaoRequest(matricula, CODIGO)).getId(),
                submissaoService.submeter(atividadeId, new SubmissaoRequest(matricula, CODIGO)).getId(),
                submissaoService.submeter(atividadeId, new SubmissaoRequest(matricula, CODIGO)).getId(),
                submissaoService.submeter(atividadeId, new SubmissaoRequest(matricula, CODIGO)).getId());

        for (Long id : ids) {
            assertEquals(StatusSubmissao.CONCLUIDA, aguardar(id, StatusSubmissao.CONCLUIDA));
        }
        verify(avaliador, times(ids.size())).avaliar(any());
    }

    @Test
    void falhaEmUmaSubmissaoNaoImpedeOProcessamentoDaSeguinte() throws Exception {
        String matricula = novaMatricula();
        Long atividadeId = criarAtividade(matricula);
        doThrow(new FalhaAvaliacaoException("erro no modelo"))
                .doNothing()
                .when(avaliador).avaliar(any());

        Long comFalha = submissaoService.submeter(atividadeId, new SubmissaoRequest(matricula, CODIGO)).getId();
        assertEquals(StatusSubmissao.FALHA, aguardar(comFalha, StatusSubmissao.FALHA));

        Long comSucesso = submissaoService.submeter(atividadeId, new SubmissaoRequest(matricula, CODIGO)).getId();
        assertEquals(StatusSubmissao.CONCLUIDA, aguardar(comSucesso, StatusSubmissao.CONCLUIDA));

        assertEquals(StatusSubmissao.FALHA, submissaoRepository.findById(comFalha).orElseThrow().getStatus());
        verify(avaliador, times(2)).avaliar(any());
    }
}

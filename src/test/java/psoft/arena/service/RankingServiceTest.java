package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import psoft.arena.dto.RankingAtividadeResponse;
import psoft.arena.dto.RankingEntradaResponse;
import psoft.arena.dto.RankingTurmaResponse;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.exception.RecursoNaoEncontradoException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.EstrategiaAvaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.ModeloLlm;
import psoft.arena.model.Problema;
import psoft.arena.model.StatusAtividade;
import psoft.arena.model.Submissao;
import psoft.arena.model.TipoEstrategia;
import psoft.arena.model.Turma;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.SubmissaoRepository;

@ExtendWith(MockitoExtension.class)
class RankingServiceTest {

    private static final String CODIGO = "public class Biblioteca { }";
    private static final String PROFESSOR = "Prof. Silva";

    @Mock
    private SubmissaoRepository submissaoRepository;
    @Mock
    private AvaliacaoRepository avaliacaoRepository;
    @Mock
    private AtividadeService atividadeService;
    @Mock
    private EstudanteService estudanteService;
    @Mock
    private TurmaService turmaService;

    private RankingService rankingService;
    private Turma turma;
    private Estudante maria;
    private Estudante joao;
    private Atividade atividade;

    @BeforeEach
    void setUp() {
        rankingService = new RankingService(submissaoRepository, avaliacaoRepository, atividadeService,
                estudanteService, turmaService, new GeradorRanking(), new PontuacaoNotaUnica(), new PontuacaoMedia());
        maria = new Estudante("Maria", "123", "maria@email.com");
        joao = new Estudante("João", "456", "joao@email.com");
        turma = new Turma("POO", "P1", "2026.1", PROFESSOR);
        ReflectionTestUtils.setField(turma, "id", 7L);
        turma.adicionarEstudante(maria);
        turma.adicionarEstudante(joao);
        atividade = novaAtividade(turma, "Lab 1");
        ReflectionTestUtils.setField(atividade, "id", 1L);
    }

    private Atividade novaAtividade(Turma turmaDaAtividade, String titulo) {
        return new Atividade(new Problema("Biblioteca", "d", "rf", "rp"), turmaDaAtividade,
                new EstrategiaAvaliacao("Smells", TipoEstrategia.CODE_SMELLS, "d", "p"),
                new ModeloLlm("grok-3", "https://api.x.ai/v1", "chave"), titulo, "Descrição",
                LocalDateTime.now().plusDays(7));
    }

    private Submissao submissao(Estudante estudante, Atividade atividadeDaSubmissao, int versao, long id) {
        Submissao submissao = new Submissao(estudante, atividadeDaSubmissao, CODIGO, versao);
        ReflectionTestUtils.setField(submissao, "id", id);
        return submissao;
    }

    private Avaliacao avaliacaoConcluida(Submissao submissao, String nota) {
        Avaliacao avaliacao = new Avaliacao(submissao);
        avaliacao.concluir(new BigDecimal(nota), "Usa State", "Bom projeto.");
        return avaliacao;
    }

    private void mockarBuscaDaAtividade(Long id) {
        when(atividadeService.buscar(id)).thenReturn(atividade);
    }

    private BigDecimal pontuacaoDa(RankingAtividadeResponse resposta, String matricula) {
        return resposta.entradas().stream().filter(entrada -> entrada.matricula().equals(matricula)).findFirst()
                .map(RankingEntradaResponse::pontuacao).orElseThrow();
    }

    private void quandoSubmissoesDoEstudanteNaTurma(String matricula, Long turmaId, List<Submissao> submissoes) {
        when(submissaoRepository.findByEstudanteMatriculaAndAtividadeTurmaId(matricula, turmaId))
                .thenReturn(submissoes);
    }

    @Test
    void semProfessorNaAtividadeLanca401() {
        assertThrows(NaoAutenticadoException.class, () -> rankingService.rankingDaAtividade(1L, null));
        assertThrows(NaoAutenticadoException.class, () -> rankingService.rankingDaAtividade(1L, ""));
        assertThrows(NaoAutenticadoException.class, () -> rankingService.rankingDaAtividade(1L, "   "));
        verifyNoInteractions(atividadeService, submissaoRepository, avaliacaoRepository);
    }

    @Test
    void professorDeOutraTurmaNaAtividadeLanca403() {
        mockarBuscaDaAtividade(1L);

        AcessoNegadoException erro = assertThrows(AcessoNegadoException.class,
                () -> rankingService.rankingDaAtividade(1L, "Prof. Souza"));

        assertEquals("O professor só pode consultar dados das turmas pelas quais é responsável.", erro.getMessage());
        verifyNoInteractions(submissaoRepository, avaliacaoRepository);
    }

    @Test
    void atividadeInexistenteNaAtividadeLanca404() {
        when(atividadeService.buscar(9L))
                .thenThrow(new RecursoNaoEncontradoException("Atividade não encontrada."));

        RecursoNaoEncontradoException erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> rankingService.rankingDaAtividade(9L, PROFESSOR));

        assertEquals("Atividade não encontrada.", erro.getMessage());
    }

    @Test
    void rankingDaAtividadePosicionaEstudantesPorPontuacao() {
        Submissao deMaria = submissao(maria, atividade, 1, 10L);
        Submissao deJoao = submissao(joao, atividade, 1, 11L);
        mockarBuscaDaAtividade(1L);
        quandoSubmissoesDoEstudanteNaTurma("123", 7L, List.of(deMaria));
        quandoSubmissoesDoEstudanteNaTurma("456", 7L, List.of(deJoao));
        when(avaliacaoRepository.findBySubmissaoId(10L))
                .thenReturn(Optional.of(avaliacaoConcluida(deMaria, "8.50")));
        when(avaliacaoRepository.findBySubmissaoId(11L))
                .thenReturn(Optional.of(avaliacaoConcluida(deJoao, "9.01")));

        RankingAtividadeResponse resposta = rankingService.rankingDaAtividade(1L, PROFESSOR);

        assertEquals(1L, resposta.atividadeId());
        assertEquals("Lab 1", resposta.atividadeTitulo());
        assertEquals(StatusAtividade.ABERTA, resposta.atividadeStatus());
        assertEquals(2, resposta.entradas().size());
        assertEquals("456", resposta.entradas().get(0).matricula());
        assertEquals(new BigDecimal("9.01"), resposta.entradas().get(0).pontuacao());
        assertEquals("123", resposta.entradas().get(1).matricula());
        assertEquals(new BigDecimal("8.50"), resposta.entradas().get(1).pontuacao());
    }

    @Test
    void rankingDaAtividadeConsideraSomenteUltimaVersao() {
        Submissao primeira = submissao(maria, atividade, 1, 20L);
        Submissao segunda = submissao(maria, atividade, 2, 21L);
        mockarBuscaDaAtividade(1L);
        quandoSubmissoesDoEstudanteNaTurma("123", 7L, List.of(primeira, segunda));
        quandoSubmissoesDoEstudanteNaTurma("456", 7L, List.of());
        when(avaliacaoRepository.findBySubmissaoId(21L))
                .thenReturn(Optional.of(avaliacaoConcluida(segunda, "9.00")));

        RankingAtividadeResponse resposta = rankingService.rankingDaAtividade(1L, PROFESSOR);

        assertEquals(2, resposta.entradas().size());
        assertEquals("123", resposta.entradas().get(0).matricula());
        assertEquals(new BigDecimal("9.00"), resposta.entradas().get(0).pontuacao());
        verify(avaliacaoRepository, never()).findBySubmissaoId(20L);
    }

    @Test
    void estudanteSemNotaRecebePontuacaoZero() {
        Submissao deMaria = submissao(maria, atividade, 1, 30L);
        mockarBuscaDaAtividade(1L);
        quandoSubmissoesDoEstudanteNaTurma("123", 7L, List.of(deMaria));
        quandoSubmissoesDoEstudanteNaTurma("456", 7L, List.of());
        when(avaliacaoRepository.findBySubmissaoId(30L)).thenReturn(Optional.empty());

        RankingAtividadeResponse resposta = rankingService.rankingDaAtividade(1L, PROFESSOR);

        assertEquals(0, pontuacaoDa(resposta, "123").compareTo(BigDecimal.ZERO));
        assertEquals(0, pontuacaoDa(resposta, "456").compareTo(BigDecimal.ZERO));
        assertEquals(1, resposta.entradas().get(0).posicao());
        assertEquals(1, resposta.entradas().get(1).posicao());
    }

    @Test
    void semProfessorNaTurmaLanca401() {
        assertThrows(NaoAutenticadoException.class, () -> rankingService.rankingDaTurma(1L, null));
        verifyNoInteractions(turmaService, submissaoRepository, avaliacaoRepository);
    }

    @Test
    void professorDeOutraTurmaNaTurmaLanca403() {
        when(turmaService.buscar(1L)).thenReturn(turma);

        AcessoNegadoException erro = assertThrows(AcessoNegadoException.class,
                () -> rankingService.rankingDaTurma(1L, "Prof. Souza"));

        assertEquals("O professor só pode consultar dados das turmas pelas quais é responsável.", erro.getMessage());
        verifyNoInteractions(submissaoRepository, avaliacaoRepository, atividadeService);
    }

    @Test
    void turmaInexistenteLanca404() {
        when(turmaService.buscar(99L))
                .thenThrow(new RecursoNaoEncontradoException("Turma não encontrada."));

        RecursoNaoEncontradoException erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> rankingService.rankingDaTurma(99L, PROFESSOR));

        assertEquals("Turma não encontrada.", erro.getMessage());
    }

    @Test
    void rankingDaTurmaUsaMediaDasNotasDasAtividades() {
        Atividade lab2 = novaAtividade(turma, "Lab 2");
        ReflectionTestUtils.setField(lab2, "id", 2L);
        Submissao deMariaLab1 = submissao(maria, atividade, 1, 40L);
        Submissao deJoaoLab1 = submissao(joao, atividade, 1, 41L);
        Submissao deMariaLab2 = submissao(maria, lab2, 1, 42L);
        Submissao deJoaoLab2 = submissao(joao, lab2, 1, 43L);
        when(turmaService.buscar(7L)).thenReturn(turma);
        when(atividadeService.listarDaTurma(7L)).thenReturn(List.of(atividade, lab2));
        quandoSubmissoesDoEstudanteNaTurma("123", 7L, List.of(deMariaLab1, deMariaLab2));
        quandoSubmissoesDoEstudanteNaTurma("456", 7L, List.of(deJoaoLab1, deJoaoLab2));
        when(avaliacaoRepository.findBySubmissaoId(40L))
                .thenReturn(Optional.of(avaliacaoConcluida(deMariaLab1, "8.00")));
        when(avaliacaoRepository.findBySubmissaoId(41L))
                .thenReturn(Optional.of(avaliacaoConcluida(deJoaoLab1, "9.00")));
        when(avaliacaoRepository.findBySubmissaoId(42L)).thenReturn(Optional.empty());
        when(avaliacaoRepository.findBySubmissaoId(43L))
                .thenReturn(Optional.of(avaliacaoConcluida(deJoaoLab2, "7.00")));

        RankingTurmaResponse resposta = rankingService.rankingDaTurma(7L, PROFESSOR);

        assertEquals(7L, resposta.turmaId());
        assertEquals("POO", resposta.turmaNome());
        assertEquals("P1", resposta.turmaCodigo());
        assertEquals("2026.1", resposta.periodoLetivo());
        assertEquals(2, resposta.entradas().size());
        assertEquals("456", resposta.entradas().get(0).matricula());
        assertEquals(new BigDecimal("8.00"), resposta.entradas().get(0).pontuacao());
        assertEquals("123", resposta.entradas().get(1).matricula());
        assertEquals(new BigDecimal("8.00"), resposta.entradas().get(1).pontuacao());
        assertEquals(1, resposta.entradas().get(0).posicao());
        assertEquals(1, resposta.entradas().get(1).posicao());
    }

    @Test
    void estudanteVeRankingDaPropriaTurma() {
        Submissao deMaria = submissao(maria, atividade, 1, 50L);
        when(turmaService.buscar(7L)).thenReturn(turma);
        when(estudanteService.buscar("123")).thenReturn(maria);
        quandoSubmissoesDoEstudanteNaTurma("123", 7L, List.of(deMaria));
        quandoSubmissoesDoEstudanteNaTurma("456", 7L, List.of());
        when(atividadeService.listarDaTurma(7L)).thenReturn(List.of(atividade));
        when(avaliacaoRepository.findBySubmissaoId(50L))
                .thenReturn(Optional.of(avaliacaoConcluida(deMaria, "8.00")));

        RankingTurmaResponse resposta = rankingService.rankingDaTurmaDoEstudante("123", 7L);

        assertEquals(7L, resposta.turmaId());
        assertEquals(2, resposta.entradas().size());
        assertEquals("Maria", resposta.entradas().get(0).estudanteNome());
        assertEquals(new BigDecimal("8.00"), resposta.entradas().get(0).pontuacao());
        assertEquals(new BigDecimal("0.00"), resposta.entradas().get(1).pontuacao());
    }

    @Test
    void estudanteInexistenteLanca404() {
        when(estudanteService.buscar("999"))
                .thenThrow(new RecursoNaoEncontradoException("Estudante não encontrado."));

        RecursoNaoEncontradoException erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> rankingService.rankingDaTurmaDoEstudante("999", 1L));

        assertEquals("Estudante não encontrado.", erro.getMessage());
    }

    @Test
    void estudanteForaDaTurmaLanca403() {
        Estudante ana = new Estudante("Ana", "999", "ana@email.com");
        when(estudanteService.buscar("999")).thenReturn(ana);
        when(turmaService.buscar(1L)).thenReturn(turma);

        AcessoNegadoException erro = assertThrows(AcessoNegadoException.class,
                () -> rankingService.rankingDaTurmaDoEstudante("999", 1L));

        assertEquals("O estudante não participa desta turma.", erro.getMessage());
        verifyNoInteractions(submissaoRepository, avaliacaoRepository, atividadeService);
    }

    @Test
    void estudanteForaDaTurmaDaAtividadeLanca403() {
        Estudante ana = new Estudante("Ana", "999", "ana@email.com");
        when(estudanteService.buscar("999")).thenReturn(ana);
        mockarBuscaDaAtividade(1L);

        AcessoNegadoException erro = assertThrows(AcessoNegadoException.class,
                () -> rankingService.rankingDaAtividadeDoEstudante("999", 1L));

        assertEquals("O estudante não participa da turma desta atividade.", erro.getMessage());
        verifyNoInteractions(submissaoRepository, avaliacaoRepository);
    }

    @Test
    void atividadeInexistenteDoEstudanteLanca404() {
        when(estudanteService.buscar("123")).thenReturn(maria);
        when(atividadeService.buscar(9L))
                .thenThrow(new RecursoNaoEncontradoException("Atividade não encontrada."));

        RecursoNaoEncontradoException erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> rankingService.rankingDaAtividadeDoEstudante("123", 9L));

        assertEquals("Atividade não encontrada.", erro.getMessage());
    }
}

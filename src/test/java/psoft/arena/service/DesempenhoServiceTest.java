package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import psoft.arena.dto.DesempenhoAtividadeResponse;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.exception.TransicaoInvalidaException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.EstrategiaAvaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.ModeloLlm;
import psoft.arena.model.Problema;
import psoft.arena.model.Submissao;
import psoft.arena.model.TipoEstrategia;
import psoft.arena.model.Turma;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.SubmissaoRepository;

@ExtendWith(MockitoExtension.class)
class DesempenhoServiceTest {

    private static final String CODIGO = "public class Biblioteca { }";
    private static final String PROFESSOR = "Prof. Silva";

    @Mock
    private SubmissaoRepository submissaoRepository;
    @Mock
    private AvaliacaoRepository avaliacaoRepository;
    @Mock
    private AtividadeService atividadeService;
    @InjectMocks
    private DesempenhoService desempenhoService;

    private Turma turma;
    private Estudante maria;
    private Estudante joao;
    private Atividade atividade;

    @BeforeEach
    void setUp() {
        maria = new Estudante("Maria", "123", "maria@email.com");
        joao = new Estudante("João", "456", "joao@email.com");
        turma = new Turma("POO", "P1", "2026.1", PROFESSOR);
        turma.adicionarEstudante(maria);
        turma.adicionarEstudante(joao);
        atividade = novaAtividade(turma, "Lab 1");
    }

    private Atividade novaAtividade(Turma turmaDaAtividade, String titulo) {
        return new Atividade(new Problema("Biblioteca", "d", "rf", "rp"), turmaDaAtividade,
                new EstrategiaAvaliacao("Smells", TipoEstrategia.CODE_SMELLS, "d", "p"),
                new ModeloLlm("grok-3", "https://api.x.ai/v1", "chave"), titulo, "Descrição",
                LocalDateTime.now().plusDays(7));
    }

    private Submissao submissao(Estudante estudante, int versao, long id) {
        Submissao submissao = new Submissao(estudante, atividade, CODIGO, versao);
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

    @Test
    void atividadeAbertaLanca409() {
        mockarBuscaDaAtividade(1L);

        TransicaoInvalidaException erro = assertThrows(TransicaoInvalidaException.class,
                () -> desempenhoService.desempenhoDaAtividade(1L, PROFESSOR));

        assertEquals("O desempenho só pode ser consultado para atividades concluídas.", erro.getMessage());
        verifyNoInteractions(submissaoRepository, avaliacaoRepository);
    }

    @Test
    void semProfessorLanca401SemConsultarRepositorios() {
        NaoAutenticadoException erro = assertThrows(NaoAutenticadoException.class,
                () -> desempenhoService.desempenhoDaAtividade(1L, null));
        assertEquals("Identifique o professor pelo cabeçalho X-Professor.", erro.getMessage());

        assertThrows(NaoAutenticadoException.class,
                () -> desempenhoService.desempenhoDaAtividade(1L, ""));
        assertThrows(NaoAutenticadoException.class,
                () -> desempenhoService.desempenhoDaAtividade(1L, "   "));

        verifyNoInteractions(atividadeService, submissaoRepository, avaliacaoRepository);
    }

    @Test
    void professorDeOutraTurmaLanca403() {
        mockarBuscaDaAtividade(1L);

        AcessoNegadoException erro = assertThrows(AcessoNegadoException.class,
                () -> desempenhoService.desempenhoDaAtividade(1L, "Prof. Souza"));

        assertEquals("O professor só pode consultar submissões das turmas pelas quais é responsável.",
                erro.getMessage());
        verifyNoInteractions(submissaoRepository, avaliacaoRepository);
    }

    @Test
    void agregaNotasComMediaArredondadaParaCimaNaSegundaCasa() {
        Submissao deMaria = submissao(maria, 1, 10L);
        Submissao deJoao = submissao(joao, 1, 11L);
        atividade.encerrar();
        mockarBuscaDaAtividade(1L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(deJoao, deMaria));
        when(avaliacaoRepository.findBySubmissaoId(10L))
                .thenReturn(Optional.of(avaliacaoConcluida(deMaria, "8.50")));
        when(avaliacaoRepository.findBySubmissaoId(11L))
                .thenReturn(Optional.of(avaliacaoConcluida(deJoao, "8.51")));

        DesempenhoAtividadeResponse resposta = desempenhoService.desempenhoDaAtividade(1L, PROFESSOR);

        assertEquals(1L, resposta.atividadeId());
        assertEquals(2, resposta.qtdEstudantes());
        assertEquals(2, resposta.qtdComSubmissoes());
        assertEquals(2, resposta.avaliacoesConcluidas());
        assertEquals(new BigDecimal("8.51"), resposta.media());
        assertEquals(new BigDecimal("8.51"), resposta.maiorNota());
        assertEquals(new BigDecimal("8.50"), resposta.menorNota());
    }

    @Test
    void atividadeConcluidaSemSubmissoesNaTurmaVaziaRetornaZerosENotasNulas() {
        Turma vazia = new Turma("POO 2", "P2", "2026.1", PROFESSOR);
        Atividade concluida = novaAtividade(vazia, "Lab vazio");
        concluida.encerrar();
        when(atividadeService.buscar(2L)).thenReturn(concluida);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(2L)).thenReturn(List.of());

        DesempenhoAtividadeResponse resposta = desempenhoService.desempenhoDaAtividade(2L, PROFESSOR);

        assertEquals(2L, resposta.atividadeId());
        assertEquals(0, resposta.qtdEstudantes());
        assertEquals(0, resposta.qtdComSubmissoes());
        assertEquals(0, resposta.avaliacoesConcluidas());
        assertNull(resposta.media());
        assertNull(resposta.maiorNota());
        assertNull(resposta.menorNota());
        verifyNoInteractions(avaliacaoRepository);
    }

    @Test
    void avaliacaoFalhadaNaoEntraNasNotas() {
        Submissao deMaria = submissao(maria, 1, 20L);
        atividade.encerrar();
        mockarBuscaDaAtividade(1L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(deMaria));
        Avaliacao falha = new Avaliacao(deMaria);
        falha.falhar("O modelo respondeu com erro HTTP 500.");
        when(avaliacaoRepository.findBySubmissaoId(20L)).thenReturn(Optional.of(falha));

        DesempenhoAtividadeResponse resposta = desempenhoService.desempenhoDaAtividade(1L, PROFESSOR);

        assertEquals(2, resposta.qtdEstudantes());
        assertEquals(1, resposta.qtdComSubmissoes());
        assertEquals(0, resposta.avaliacoesConcluidas());
        assertNull(resposta.media());
        assertNull(resposta.maiorNota());
        assertNull(resposta.menorNota());
    }

    @Test
    void avaliacaoAindaEmProcessamentoNaoEntraNasNotas() {
        Submissao deMaria = submissao(maria, 1, 21L);
        atividade.encerrar();
        mockarBuscaDaAtividade(1L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(deMaria));
        when(avaliacaoRepository.findBySubmissaoId(21L)).thenReturn(Optional.of(new Avaliacao(deMaria)));

        DesempenhoAtividadeResponse resposta = desempenhoService.desempenhoDaAtividade(1L, PROFESSOR);

        assertEquals(1, resposta.qtdComSubmissoes());
        assertEquals(0, resposta.avaliacoesConcluidas());
        assertNull(resposta.media());
        assertNull(resposta.maiorNota());
        assertNull(resposta.menorNota());
    }

    @Test
    void consideraSomenteAUltimaVersaoDeCadaEstudante() {
        Submissao primeira = submissao(maria, 1, 30L);
        Submissao segunda = submissao(maria, 2, 31L);
        atividade.encerrar();
        mockarBuscaDaAtividade(1L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(primeira, segunda));
        when(avaliacaoRepository.findBySubmissaoId(31L))
                .thenReturn(Optional.of(avaliacaoConcluida(segunda, "9.00")));

        DesempenhoAtividadeResponse resposta = desempenhoService.desempenhoDaAtividade(1L, PROFESSOR);

        assertEquals(2, resposta.qtdEstudantes());
        assertEquals(1, resposta.qtdComSubmissoes());
        assertEquals(1, resposta.avaliacoesConcluidas());
        assertEquals(new BigDecimal("9.00"), resposta.media());
        assertEquals(new BigDecimal("9.00"), resposta.maiorNota());
        assertEquals(new BigDecimal("9.00"), resposta.menorNota());
        verify(avaliacaoRepository, never()).findBySubmissaoId(30L);
    }

    @Test
    void estudanteSemSubmissaoContaEmQtdEstudantesMasNaoEmQtdComSubmissoes() {
        Submissao deMaria = submissao(maria, 1, 40L);
        atividade.encerrar();
        mockarBuscaDaAtividade(1L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(deMaria));
        when(avaliacaoRepository.findBySubmissaoId(40L))
                .thenReturn(Optional.of(avaliacaoConcluida(deMaria, "7.25")));

        DesempenhoAtividadeResponse resposta = desempenhoService.desempenhoDaAtividade(1L, PROFESSOR);

        assertEquals(2, resposta.qtdEstudantes());
        assertEquals(1, resposta.qtdComSubmissoes());
        assertEquals(1, resposta.avaliacoesConcluidas());
        assertEquals(new BigDecimal("7.25"), resposta.media());
        assertEquals(new BigDecimal("7.25"), resposta.maiorNota());
        assertEquals(new BigDecimal("7.25"), resposta.menorNota());
    }
}

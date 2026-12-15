package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import psoft.arena.dto.DesempenhoEstudanteResponse;
import psoft.arena.dto.DesempenhoNaAtividadeResponse;
import psoft.arena.dto.DesempenhoTurmaEstudanteResponse;
import psoft.arena.dto.ResultadoAvaliacaoResponse;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.exception.RecursoNaoEncontradoException;
import psoft.arena.exception.TransicaoInvalidaException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.EstrategiaAvaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.ModeloLlm;
import psoft.arena.model.Problema;
import psoft.arena.model.StatusAtividade;
import psoft.arena.model.StatusAvaliacao;
import psoft.arena.model.StatusSubmissao;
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
    @Mock
    private EstudanteService estudanteService;
    @Mock
    private TurmaService turmaService;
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

        assertEquals("O professor só pode consultar dados das turmas pelas quais é responsável.",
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

    // Desempenho individual por estudante (Etapa 2)

    @Test
    void listaIncluiEstudanteSemSubmissaoComCamposDeSubmissaoNulos() {
        Submissao deMaria = submissao(maria, 1, 50L);
        atividade.encerrar();
        mockarBuscaDaAtividade(1L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(deMaria));
        when(avaliacaoRepository.findBySubmissaoId(50L))
                .thenReturn(Optional.of(avaliacaoConcluida(deMaria, "8.00")));

        List<DesempenhoEstudanteResponse> resposta = desempenhoService.desempenhoPorEstudante(1L, PROFESSOR);

        assertEquals(2, resposta.size());
        DesempenhoEstudanteResponse semSubmissao = porMatricula(resposta, "456");
        assertEquals("João", semSubmissao.estudanteNome());
        assertNull(semSubmissao.versao());
        assertNull(semSubmissao.status());
        assertNull(semSubmissao.nota());
        assertNull(semSubmissao.avaliacao());
        assertEquals(new BigDecimal("8.00"), porMatricula(resposta, "123").nota());
    }

    @Test
    void listaOrdenadaPeloNomeDoEstudante() {
        atividade.encerrar();
        mockarBuscaDaAtividade(1L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of());

        List<DesempenhoEstudanteResponse> resposta = desempenhoService.desempenhoPorEstudante(1L, PROFESSOR);

        assertEquals(List.of("João", "Maria"),
                resposta.stream().map(DesempenhoEstudanteResponse::estudanteNome).toList());
        verifyNoInteractions(avaliacaoRepository);
    }

    @Test
    void avaliacaoDetalhadaSoApareceQuandoOResultadoEstaDisponivel() {
        Submissao deMaria = submissao(maria, 1, 60L);
        Submissao deJoao = submissao(joao, 1, 61L);
        atividade.encerrar();
        mockarBuscaDaAtividade(1L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(deMaria, deJoao));
        when(avaliacaoRepository.findBySubmissaoId(60L))
                .thenReturn(Optional.of(avaliacaoConcluida(deMaria, "9.00")));
        when(avaliacaoRepository.findBySubmissaoId(61L)).thenReturn(Optional.of(new Avaliacao(deJoao)));

        List<DesempenhoEstudanteResponse> resposta = desempenhoService.desempenhoPorEstudante(1L, PROFESSOR);

        DesempenhoEstudanteResponse comResultado = porMatricula(resposta, "123");
        assertEquals(StatusSubmissao.SUBMETIDA, comResultado.status());
        assertEquals(new BigDecimal("9.00"), comResultado.nota());
        ResultadoAvaliacaoResponse avaliacao = comResultado.avaliacao();
        assertNotNull(avaliacao);
        assertEquals(StatusAvaliacao.CONCLUIDA, avaliacao.situacao());
        assertEquals(new BigDecimal("9.00"), avaliacao.nota());
        assertEquals(List.of("Usa State"), avaliacao.evidencias());
        assertEquals("Bom projeto.", avaliacao.justificativa());

        DesempenhoEstudanteResponse semResultado = porMatricula(resposta, "456");
        assertEquals(StatusSubmissao.SUBMETIDA, semResultado.status());
        assertNull(semResultado.nota());
        assertNull(semResultado.avaliacao());
    }

    @Test
    void desempenhoPorEstudanteSemProfessorLanca401SemTocarRepositorios() {
        NaoAutenticadoException erro = assertThrows(NaoAutenticadoException.class,
                () -> desempenhoService.desempenhoPorEstudante(1L, null));
        assertEquals("Identifique o professor pelo cabeçalho X-Professor.", erro.getMessage());

        assertThrows(NaoAutenticadoException.class,
                () -> desempenhoService.desempenhoPorEstudante(1L, ""));
        assertThrows(NaoAutenticadoException.class,
                () -> desempenhoService.desempenhoPorEstudante(1L, "   "));

        verifyNoInteractions(atividadeService, submissaoRepository, avaliacaoRepository);
    }

    // Precedência de erros, arredondamento e consistência agregado x individual (Etapa 3)

    @Test
    void atividadeInexistenteLanca404AntesDeVerificarVinculoNoAgregado() {
        when(atividadeService.buscar(9L))
                .thenThrow(new RecursoNaoEncontradoException("Atividade não encontrada."));

        RecursoNaoEncontradoException erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> desempenhoService.desempenhoDaAtividade(9L, "Prof. Souza"));

        assertEquals("Atividade não encontrada.", erro.getMessage());
        verifyNoInteractions(submissaoRepository, avaliacaoRepository);
    }

    @Test
    void atividadeInexistenteLanca404AntesDeVerificarVinculoNasLinhas() {
        when(atividadeService.buscar(9L))
                .thenThrow(new RecursoNaoEncontradoException("Atividade não encontrada."));

        RecursoNaoEncontradoException erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> desempenhoService.desempenhoPorEstudante(9L, "Prof. Souza"));

        assertEquals("Atividade não encontrada.", erro.getMessage());
        verifyNoInteractions(submissaoRepository, avaliacaoRepository);
    }

    @Test
    void mediaUsaHalfUpQuandoEmpateNaTerceiraCasaDecimal() {
        Estudante pedro = new Estudante("Pedro", "789", "pedro@email.com");
        Estudante ana = new Estudante("Ana", "012", "ana@email.com");
        turma.adicionarEstudante(pedro);
        turma.adicionarEstudante(ana);
        Submissao deMaria = submissao(maria, 1, 80L);
        Submissao deJoao = submissao(joao, 1, 81L);
        Submissao dePedro = submissao(pedro, 1, 82L);
        Submissao deAna = submissao(ana, 1, 83L);
        atividade.encerrar();
        mockarBuscaDaAtividade(1L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L))
                .thenReturn(List.of(deMaria, deJoao, dePedro, deAna));
        when(avaliacaoRepository.findBySubmissaoId(80L))
                .thenReturn(Optional.of(avaliacaoConcluida(deMaria, "8.50")));
        when(avaliacaoRepository.findBySubmissaoId(81L))
                .thenReturn(Optional.of(avaliacaoConcluida(deJoao, "8.51")));
        when(avaliacaoRepository.findBySubmissaoId(82L))
                .thenReturn(Optional.of(avaliacaoConcluida(dePedro, "8.50")));
        when(avaliacaoRepository.findBySubmissaoId(83L))
                .thenReturn(Optional.of(avaliacaoConcluida(deAna, "8.51")));

        DesempenhoAtividadeResponse resposta = desempenhoService.desempenhoDaAtividade(1L, PROFESSOR);

        // (8.50 + 8.51 + 8.50 + 8.51) / 4 = 8.505 -> HALF_UP -> 8.51
        assertEquals(new BigDecimal("8.51"), resposta.media());
        assertEquals(new BigDecimal("8.51"), resposta.maiorNota());
        assertEquals(new BigDecimal("8.50"), resposta.menorNota());
    }

    @Test
    void agregadoDerivaDasMesmasLinhasDoDesempenhoIndividual() {
        Submissao deMaria = submissao(maria, 1, 70L);
        Submissao deJoao = submissao(joao, 1, 71L);
        atividade.encerrar();
        mockarBuscaDaAtividade(1L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(deMaria, deJoao));
        when(avaliacaoRepository.findBySubmissaoId(70L))
                .thenReturn(Optional.of(avaliacaoConcluida(deMaria, "8.00")));
        when(avaliacaoRepository.findBySubmissaoId(71L)).thenReturn(Optional.of(new Avaliacao(deJoao)));

        DesempenhoAtividadeResponse agregado = desempenhoService.desempenhoDaAtividade(1L, PROFESSOR);
        List<DesempenhoEstudanteResponse> linhas = desempenhoService.desempenhoPorEstudante(1L, PROFESSOR);

        long linhasComNota = linhas.stream().filter(linha -> linha.nota() != null).count();
        long linhasComSubmissao = linhas.stream().filter(linha -> linha.versao() != null).count();
        assertEquals(linhas.size(), agregado.qtdEstudantes());
        assertEquals(linhasComSubmissao, agregado.qtdComSubmissoes());
        assertEquals(linhasComNota, agregado.avaliacoesConcluidas());
    }

    // Desempenho do estudante em uma turma

    private Atividade comId(Atividade alvo, long id) {
        ReflectionTestUtils.setField(alvo, "id", id);
        return alvo;
    }

    private Submissao submissaoEm(Atividade alvo, Estudante estudante, int versao, long id) {
        Submissao submissao = new Submissao(estudante, alvo, CODIGO, versao);
        ReflectionTestUtils.setField(submissao, "id", id);
        return submissao;
    }

    private void mockarEstudanteETurma(Estudante estudante) {
        ReflectionTestUtils.setField(turma, "id", 7L);
        when(estudanteService.buscar(estudante.getMatricula())).thenReturn(estudante);
        when(turmaService.buscar(7L)).thenReturn(turma);
    }

    @Test
    void desempenhoDoEstudanteCalculaIndicadoresEListaAsAtividadesDaTurma() {
        Atividade lab1 = comId(atividade, 1L);
        Atividade lab2 = comId(novaAtividade(turma, "Lab 2"), 2L);
        Submissao lab1v1 = submissaoEm(lab1, maria, 1, 10L);
        Submissao lab1v2 = submissaoEm(lab1, maria, 2, 11L);
        Submissao lab2v1 = submissaoEm(lab2, maria, 1, 12L);
        lab2v1.encaminhar();
        lab2v1.iniciarProcessamento();
        lab2v1.concluir();
        lab2.encerrar();
        mockarEstudanteETurma(maria);
        when(submissaoRepository.findByEstudanteMatriculaAndAtividadeTurmaId("123", 7L))
                .thenReturn(List.of(lab1v1, lab1v2, lab2v1));
        when(atividadeService.listarDaTurma(7L)).thenReturn(List.of(lab1, lab2));
        when(avaliacaoRepository.findBySubmissaoId(11L))
                .thenReturn(Optional.of(avaliacaoConcluida(lab1v2, "8.00")));
        when(avaliacaoRepository.findBySubmissaoId(12L))
                .thenReturn(Optional.of(avaliacaoConcluida(lab2v1, "9.01")));

        DesempenhoTurmaEstudanteResponse resposta = desempenhoService.desempenhoDoEstudanteNaTurma("123", 7L);

        assertEquals("123", resposta.matricula());
        assertEquals(7L, resposta.turmaId());
        assertEquals("POO", resposta.turmaNome());
        assertEquals("P1", resposta.turmaCodigo());
        assertEquals("2026.1", resposta.periodoLetivo());
        assertEquals(2, resposta.quantidadeAtividades());
        assertEquals(2, resposta.atividadesAvaliadas());
        // (8.00 + 9.01) / 2 = 8.505 -> HALF_UP -> 8.51
        assertEquals(new BigDecimal("8.51"), resposta.media());
        assertEquals(new BigDecimal("9.01"), resposta.maiorNota());
        assertEquals(new BigDecimal("8.00"), resposta.menorNota());
        assertEquals(2, resposta.atividades().size());

        DesempenhoNaAtividadeResponse primeira = resposta.atividades().get(0);
        assertEquals(1L, primeira.atividadeId());
        assertEquals("Lab 1", primeira.atividadeTitulo());
        assertEquals(StatusAtividade.ABERTA, primeira.atividadeStatus());
        assertEquals(2, primeira.quantidadeSubmissoes());
        assertEquals(StatusSubmissao.SUBMETIDA, primeira.statusUltimaSubmissao());
        assertEquals(new BigDecimal("8.00"), primeira.nota());

        DesempenhoNaAtividadeResponse segunda = resposta.atividades().get(1);
        assertEquals(2L, segunda.atividadeId());
        assertEquals("Lab 2", segunda.atividadeTitulo());
        assertEquals(StatusAtividade.CONCLUIDA, segunda.atividadeStatus());
        assertEquals(1, segunda.quantidadeSubmissoes());
        assertEquals(StatusSubmissao.CONCLUIDA, segunda.statusUltimaSubmissao());
        assertEquals(new BigDecimal("9.01"), segunda.nota());
        verify(avaliacaoRepository, never()).findBySubmissaoId(10L);
    }

    @Test
    void avaliacaoEmProcessamentoOuFalhadaNaoGeraNotaNemEntraNosIndicadores() {
        Atividade lab1 = comId(atividade, 1L);
        Atividade lab2 = comId(novaAtividade(turma, "Lab 2"), 2L);
        Submissao emProcessamento = submissaoEm(lab1, maria, 1, 20L);
        Submissao falhada = submissaoEm(lab2, maria, 1, 21L);
        mockarEstudanteETurma(maria);
        when(submissaoRepository.findByEstudanteMatriculaAndAtividadeTurmaId("123", 7L))
                .thenReturn(List.of(emProcessamento, falhada));
        when(atividadeService.listarDaTurma(7L)).thenReturn(List.of(lab1, lab2));
        when(avaliacaoRepository.findBySubmissaoId(20L)).thenReturn(Optional.of(new Avaliacao(emProcessamento)));
        Avaliacao falha = new Avaliacao(falhada);
        falha.falhar("O modelo respondeu com erro HTTP 500.");
        when(avaliacaoRepository.findBySubmissaoId(21L)).thenReturn(Optional.of(falha));

        DesempenhoTurmaEstudanteResponse resposta = desempenhoService.desempenhoDoEstudanteNaTurma("123", 7L);

        assertEquals(2, resposta.quantidadeAtividades());
        assertEquals(0, resposta.atividadesAvaliadas());
        assertNull(resposta.media());
        assertNull(resposta.maiorNota());
        assertNull(resposta.menorNota());
        assertEquals(2, resposta.atividades().size());
        resposta.atividades().forEach(linha -> {
            assertEquals(1, linha.quantidadeSubmissoes());
            assertEquals(StatusSubmissao.SUBMETIDA, linha.statusUltimaSubmissao());
            assertNull(linha.nota());
        });
    }

    @Test
    void atividadeSemSubmissaoApareceComZeroSubmissoesESemStatusNemNota() {
        Atividade lab1 = comId(atividade, 1L);
        mockarEstudanteETurma(maria);
        when(submissaoRepository.findByEstudanteMatriculaAndAtividadeTurmaId("123", 7L)).thenReturn(List.of());
        when(atividadeService.listarDaTurma(7L)).thenReturn(List.of(lab1));

        DesempenhoTurmaEstudanteResponse resposta = desempenhoService.desempenhoDoEstudanteNaTurma("123", 7L);

        assertEquals(1, resposta.quantidadeAtividades());
        assertEquals(0, resposta.atividadesAvaliadas());
        assertNull(resposta.media());
        assertNull(resposta.maiorNota());
        assertNull(resposta.menorNota());
        DesempenhoNaAtividadeResponse linha = resposta.atividades().get(0);
        assertEquals(1L, linha.atividadeId());
        assertEquals(StatusAtividade.ABERTA, linha.atividadeStatus());
        assertEquals(0, linha.quantidadeSubmissoes());
        assertNull(linha.statusUltimaSubmissao());
        assertNull(linha.nota());
        verifyNoInteractions(avaliacaoRepository);
    }

    @Test
    void statusENotaSaoDaUltimaVersaoMesmoQueUmaVersaoAnteriorTenhaSidoAvaliada() {
        Atividade lab1 = comId(atividade, 1L);
        Submissao primeira = submissaoEm(lab1, maria, 1, 30L);
        Submissao segunda = submissaoEm(lab1, maria, 2, 31L);
        segunda.encaminhar();
        mockarEstudanteETurma(maria);
        when(submissaoRepository.findByEstudanteMatriculaAndAtividadeTurmaId("123", 7L))
                .thenReturn(List.of(segunda, primeira));
        when(atividadeService.listarDaTurma(7L)).thenReturn(List.of(lab1));
        when(avaliacaoRepository.findBySubmissaoId(31L)).thenReturn(Optional.of(new Avaliacao(segunda)));

        DesempenhoTurmaEstudanteResponse resposta = desempenhoService.desempenhoDoEstudanteNaTurma("123", 7L);

        DesempenhoNaAtividadeResponse linha = resposta.atividades().get(0);
        assertEquals(2, linha.quantidadeSubmissoes());
        assertEquals(StatusSubmissao.EM_FILA, linha.statusUltimaSubmissao());
        assertNull(linha.nota());
        assertEquals(0, resposta.atividadesAvaliadas());
        assertNull(resposta.media());
        verify(avaliacaoRepository, never()).findBySubmissaoId(30L);
    }

    @Test
    void turmaSemAtividadesRetornaListaVaziaEIndicadoresNulos() {
        mockarEstudanteETurma(maria);
        when(submissaoRepository.findByEstudanteMatriculaAndAtividadeTurmaId("123", 7L)).thenReturn(List.of());
        when(atividadeService.listarDaTurma(7L)).thenReturn(List.of());

        DesempenhoTurmaEstudanteResponse resposta = desempenhoService.desempenhoDoEstudanteNaTurma("123", 7L);

        assertEquals(0, resposta.quantidadeAtividades());
        assertEquals(0, resposta.atividadesAvaliadas());
        assertNull(resposta.media());
        assertNull(resposta.maiorNota());
        assertNull(resposta.menorNota());
        assertEquals(0, resposta.atividades().size());
        verifyNoInteractions(avaliacaoRepository);
    }

    @Test
    void estudanteForaDaTurmaLanca403SemConsultarSubmissoes() {
        Estudante ana = new Estudante("Ana", "999", "ana@email.com");
        mockarEstudanteETurma(ana);

        AcessoNegadoException erro = assertThrows(AcessoNegadoException.class,
                () -> desempenhoService.desempenhoDoEstudanteNaTurma("999", 7L));

        assertEquals("O estudante não participa desta turma.", erro.getMessage());
        verifyNoInteractions(submissaoRepository, avaliacaoRepository, atividadeService);
    }

    @Test
    void estudanteInexistenteLanca404SemConsultarTurma() {
        when(estudanteService.buscar("999"))
                .thenThrow(new RecursoNaoEncontradoException("Estudante não encontrado."));

        RecursoNaoEncontradoException erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> desempenhoService.desempenhoDoEstudanteNaTurma("999", 7L));

        assertEquals("Estudante não encontrado.", erro.getMessage());
        verifyNoInteractions(turmaService, submissaoRepository, avaliacaoRepository, atividadeService);
    }

    @Test
    void turmaInexistenteLanca404SemConsultarSubmissoes() {
        when(estudanteService.buscar("123")).thenReturn(maria);
        when(turmaService.buscar(99L)).thenThrow(new RecursoNaoEncontradoException("Turma não encontrada."));

        RecursoNaoEncontradoException erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> desempenhoService.desempenhoDoEstudanteNaTurma("123", 99L));

        assertEquals("Turma não encontrada.", erro.getMessage());
        verifyNoInteractions(submissaoRepository, avaliacaoRepository, atividadeService);
    }

    private DesempenhoEstudanteResponse porMatricula(List<DesempenhoEstudanteResponse> respostas,
            String matricula) {
        return respostas.stream().filter(resposta -> resposta.matricula().equals(matricula)).findFirst()
                .orElseThrow();
    }
}

package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.exception.RecursoNaoEncontradoException;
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
class ExportacaoResultadosServiceTest {

    private static final String CODIGO = "public class Biblioteca { }";
    private static final String PROFESSOR = "Prof. Silva";
    private static final LocalDateTime DATA = LocalDateTime.of(2026, 12, 10, 14, 30, 5);

    @Mock
    private SubmissaoRepository submissaoRepository;
    @Mock
    private AvaliacaoRepository avaliacaoRepository;
    @Mock
    private AtividadeService atividadeService;
    @Mock
    private TurmaService turmaService;

    private ExportacaoResultadosService service;
    private Turma turma;
    private Estudante maria;
    private Estudante joao;
    private Atividade atividade;

    @BeforeEach
    void setUp() {
        service = new ExportacaoResultadosService(submissaoRepository, avaliacaoRepository, atividadeService,
                turmaService);
        maria = new Estudante("Maria", "123", "maria@email.com");
        joao = new Estudante("João", "456", "joao@email.com");
        turma = new Turma("POO", "P1", "2026.1", PROFESSOR);
        ReflectionTestUtils.setField(turma, "id", 7L);
        turma.adicionarEstudante(maria);
        turma.adicionarEstudante(joao);
        atividade = novaAtividade("Lab 1", 1L);
    }

    private Atividade novaAtividade(String titulo, long id) {
        Atividade nova = new Atividade(new Problema("Biblioteca", "d", "rf", "rp"), turma,
                new EstrategiaAvaliacao("Smells", TipoEstrategia.CODE_SMELLS, "d", "p"),
                new ModeloLlm("grok-3", "https://api.x.ai/v1", "chave"), titulo, "Descrição",
                LocalDateTime.now().plusDays(7));
        ReflectionTestUtils.setField(nova, "id", id);
        return nova;
    }

    private Submissao submissao(Estudante estudante, Atividade daAtividade, int versao, long id) {
        Submissao submissao = new Submissao(estudante, daAtividade, CODIGO, versao);
        ReflectionTestUtils.setField(submissao, "id", id);
        ReflectionTestUtils.setField(submissao, "dataHora", DATA.plusMinutes(versao));
        return submissao;
    }

    private void avaliacaoConcluida(Submissao submissao, String nota) {
        submissao.encaminhar();
        submissao.iniciarProcessamento();
        submissao.concluir();
        Avaliacao avaliacao = new Avaliacao(submissao);
        avaliacao.concluir(new BigDecimal(nota), "Usa State", "Bom projeto.");
        when(avaliacaoRepository.findBySubmissaoId(submissao.getId())).thenReturn(Optional.of(avaliacao));
    }

    private String[] linhas(String csv) {
        return csv.split("\r\n");
    }

    @Test
    void exportaAtividadeComUltimaSubmissaoQuantidadeENota() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        Submissao v1 = submissao(maria, atividade, 1, 10L);
        Submissao v2 = submissao(maria, atividade, 2, 11L);
        avaliacaoConcluida(v2, "8.50");
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(v2, v1));

        String[] linhas = linhas(service.exportarAtividade(1L, PROFESSOR));

        assertEquals(3, linhas.length);
        assertEquals("estudante,matricula,atividade,quantidade_submissoes,ultima_submissao,status,nota", linhas[0]);
        assertEquals("João,456,Lab 1,0,,,", linhas[1]);
        assertEquals("Maria,123,Lab 1,2,2026-12-10 14:32:05,CONCLUIDA,8.50", linhas[2]);
    }

    @Test
    void notaFicaVaziaEnquantoAvaliacaoNaoEstaDisponivel() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        Submissao v1 = submissao(maria, atividade, 1, 10L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(v1));
        when(avaliacaoRepository.findBySubmissaoId(10L)).thenReturn(Optional.of(new Avaliacao(v1)));

        String[] linhas = linhas(service.exportarAtividade(1L, PROFESSOR));

        assertEquals("Maria,123,Lab 1,1,2026-12-10 14:31:05,SUBMETIDA,", linhas[2]);
    }

    @Test
    void exportaTurmaComTodasAsAtividades() {
        Atividade lab2 = novaAtividade("Lab 2", 2L);
        when(turmaService.buscar(7L)).thenReturn(turma);
        when(atividadeService.listarDaTurma(7L)).thenReturn(List.of(atividade, lab2));
        Submissao deJoao = submissao(joao, atividade, 1, 20L);
        avaliacaoConcluida(deJoao, "9");
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(deJoao));
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(2L)).thenReturn(List.of());

        String[] linhas = linhas(service.exportarTurma(7L, PROFESSOR));

        assertEquals(5, linhas.length);
        assertEquals("João,456,Lab 1,1,2026-12-10 14:31:05,CONCLUIDA,9", linhas[1]);
        assertEquals("Maria,123,Lab 1,0,,,", linhas[2]);
        assertEquals("João,456,Lab 2,0,,,", linhas[3]);
        assertEquals("Maria,123,Lab 2,0,,,", linhas[4]);
    }

    @Test
    void turmaSemAtividadesExportaApenasCabecalho() {
        when(turmaService.buscar(7L)).thenReturn(turma);
        when(atividadeService.listarDaTurma(7L)).thenReturn(List.of());

        assertEquals(ExportacaoResultadosService.CABECALHO + "\r\n", service.exportarTurma(7L, PROFESSOR));
    }

    @Test
    void escapaCamposComVirgulaAspasEQuebraDeLinha() {
        assertEquals("Lab 1", ExportacaoResultadosService.campo("Lab 1"));
        assertEquals("\"Silva, Maria\"", ExportacaoResultadosService.campo("Silva, Maria"));
        assertEquals("\"Lab \"\"final\"\"\"", ExportacaoResultadosService.campo("Lab \"final\""));
        assertEquals("\"linha1\nlinha2\"", ExportacaoResultadosService.campo("linha1\nlinha2"));
        assertEquals("\"linha1\rlinha2\"", ExportacaoResultadosService.campo("linha1\rlinha2"));
        assertEquals("", ExportacaoResultadosService.campo(null));
        assertEquals("", ExportacaoResultadosService.campo(""));
    }

    @Test
    void neutralizaCamposQueComecamComFormula() {
        assertEquals("'=1+1", ExportacaoResultadosService.campo("=1+1"));
        assertEquals("'+55 83", ExportacaoResultadosService.campo("+55 83"));
        assertEquals("'-2", ExportacaoResultadosService.campo("-2"));
        assertEquals("'@SUM(A1)", ExportacaoResultadosService.campo("@SUM(A1)"));
        assertEquals("'\tx", ExportacaoResultadosService.campo("\tx"));
        assertEquals("\"'\rx\"", ExportacaoResultadosService.campo("\rx"));
        assertEquals("\"'=HYPERLINK(\"\"http://x\"\",\"\"clique\"\")\"",
                ExportacaoResultadosService.campo("=HYPERLINK(\"http://x\",\"clique\")"));
        assertEquals("Ana-Maria", ExportacaoResultadosService.campo("Ana-Maria"));
    }

    @Test
    void escapaNomeEAtividadeNaLinhaExportada() {
        Estudante comVirgula = new Estudante("Silva, Ana", "789", "ana@email.com");
        turma.adicionarEstudante(comVirgula);
        Atividade comAspas = novaAtividade("Lab \"final\"", 3L);
        when(atividadeService.buscar(3L)).thenReturn(comAspas);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(3L)).thenReturn(List.of());

        String[] linhas = linhas(service.exportarAtividade(3L, PROFESSOR));

        assertEquals("\"Silva, Ana\",789,\"Lab \"\"final\"\"\",0,,,", linhas[3]);
    }

    @Test
    void avaliacaoComFalhaNaoExportaNota() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        Submissao v1 = submissao(maria, atividade, 1, 10L);
        v1.encaminhar();
        v1.iniciarProcessamento();
        v1.falhar();
        Avaliacao avaliacao = new Avaliacao(v1);
        avaliacao.falhar("LLM indisponível.");
        when(avaliacaoRepository.findBySubmissaoId(10L)).thenReturn(Optional.of(avaliacao));
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(v1));

        String[] linhas = linhas(service.exportarAtividade(1L, PROFESSOR));

        assertEquals("Maria,123,Lab 1,1,2026-12-10 14:31:05,FALHA,", linhas[2]);
    }

    @Test
    void submissaoSemAvaliacaoTemNotaVazia() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        Submissao v1 = submissao(joao, atividade, 1, 10L);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(v1));
        when(avaliacaoRepository.findBySubmissaoId(10L)).thenReturn(Optional.empty());

        String[] linhas = linhas(service.exportarAtividade(1L, PROFESSOR));

        assertEquals("João,456,Lab 1,1,2026-12-10 14:31:05,SUBMETIDA,", linhas[1]);
    }

    @Test
    void notaVemDaUltimaVersaoMesmoQueAnteriorTenhaNota() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        Submissao v1 = submissao(maria, atividade, 1, 10L);
        Submissao v2 = submissao(maria, atividade, 2, 11L);
        when(avaliacaoRepository.findBySubmissaoId(11L)).thenReturn(Optional.empty());
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of(v1, v2));

        String[] linhas = linhas(service.exportarAtividade(1L, PROFESSOR));

        assertEquals("Maria,123,Lab 1,2,2026-12-10 14:32:05,SUBMETIDA,", linhas[2]);
    }

    @Test
    void ignoraSubmissoesDeEstudanteRemovidoDaTurma() {
        Estudante removido = new Estudante("Carlos", "999", "carlos@email.com");
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L))
                .thenReturn(List.of(submissao(removido, atividade, 1, 30L)));

        String csv = service.exportarAtividade(1L, PROFESSOR);

        assertEquals(3, linhas(csv).length);
        assertEquals(false, csv.contains("999"));
    }

    @Test
    void ordenaPorNomeDesempataPorMatriculaESemNomeVaiParaOFim() {
        turma.adicionarEstudante(new Estudante("Maria", "001", "m2@email.com"));
        turma.adicionarEstudante(new Estudante(null, "555", "sem@email.com"));
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of());

        String[] linhas = linhas(service.exportarAtividade(1L, PROFESSOR));

        assertEquals("João,456,Lab 1,0,,,", linhas[1]);
        assertEquals("Maria,001,Lab 1,0,,,", linhas[2]);
        assertEquals("Maria,123,Lab 1,0,,,", linhas[3]);
        assertEquals(",555,Lab 1,0,,,", linhas[4]);
    }

    @Test
    void turmaSemEstudantesExportaApenasCabecalho() {
        Turma vazia = new Turma("Vazia", "V1", "2026.1", PROFESSOR);
        Atividade daVazia = new Atividade(new Problema("Biblioteca", "d", "rf", "rp"), vazia,
                new EstrategiaAvaliacao("Smells", TipoEstrategia.CODE_SMELLS, "d", "p"),
                new ModeloLlm("grok-3", "https://api.x.ai/v1", "chave"), "Lab", "Descrição",
                LocalDateTime.now().plusDays(7));
        when(atividadeService.buscar(5L)).thenReturn(daVazia);

        assertEquals(ExportacaoResultadosService.CABECALHO + "\r\n", service.exportarAtividade(5L, PROFESSOR));
    }

    @Test
    void exportaAtividadeConcluida() {
        atividade.encerrar();
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of());

        assertEquals(3, linhas(service.exportarAtividade(1L, PROFESSOR)).length);
    }

    @Test
    void aceitaProfessorComEspacosAoRedor() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(1L)).thenReturn(List.of());

        assertEquals(3, linhas(service.exportarAtividade(1L, "  " + PROFESSOR + " ")).length);
    }

    @Test
    void semProfessorLanca401() {
        assertThrows(NaoAutenticadoException.class, () -> service.exportarAtividade(1L, null));
        assertThrows(NaoAutenticadoException.class, () -> service.exportarAtividade(1L, " "));
        assertThrows(NaoAutenticadoException.class, () -> service.exportarTurma(7L, ""));
        verifyNoInteractions(atividadeService, turmaService, submissaoRepository, avaliacaoRepository);
    }

    @Test
    void professorDeOutraTurmaLanca403() {
        when(atividadeService.buscar(1L)).thenReturn(atividade);
        when(turmaService.buscar(7L)).thenReturn(turma);

        assertThrows(AcessoNegadoException.class, () -> service.exportarAtividade(1L, "Prof. Souza"));
        assertThrows(AcessoNegadoException.class, () -> service.exportarTurma(7L, "Prof. Souza"));
        verifyNoInteractions(submissaoRepository, avaliacaoRepository);
    }

    @Test
    void recursoInexistenteLanca404() {
        when(atividadeService.buscar(99L)).thenThrow(new RecursoNaoEncontradoException("Atividade não encontrada."));
        when(turmaService.buscar(99L)).thenThrow(new RecursoNaoEncontradoException("Turma não encontrada."));

        assertThrows(RecursoNaoEncontradoException.class, () -> service.exportarAtividade(99L, PROFESSOR));
        assertThrows(RecursoNaoEncontradoException.class, () -> service.exportarTurma(99L, PROFESSOR));
    }
}

package psoft.arena.service;

import static psoft.arena.service.Validacao.vazio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import psoft.arena.dto.DesempenhoAtividadeResponse;
import psoft.arena.dto.DesempenhoEstudanteResponse;
import psoft.arena.dto.DesempenhoNaAtividadeResponse;
import psoft.arena.dto.DesempenhoTurmaEstudanteResponse;
import psoft.arena.dto.ResultadoAvaliacaoResponse;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.exception.TransicaoInvalidaException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.StatusAtividade;
import psoft.arena.model.Submissao;
import psoft.arena.model.Turma;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.SubmissaoRepository;

@Service
@Transactional
public class DesempenhoService {

    private final SubmissaoRepository submissaoRepository;
    private final AvaliacaoRepository avaliacaoRepository;
    private final AtividadeService atividadeService;
    private final EstudanteService estudanteService;
    private final TurmaService turmaService;

    public DesempenhoService(SubmissaoRepository submissaoRepository, AvaliacaoRepository avaliacaoRepository,
            AtividadeService atividadeService, EstudanteService estudanteService,
                TurmaService turmaService) {
        this.submissaoRepository = submissaoRepository;
        this.avaliacaoRepository = avaliacaoRepository;
        this.atividadeService = atividadeService;
        this.estudanteService = estudanteService;
        this.turmaService = turmaService;
    }

    @Transactional(readOnly = true)
    public DesempenhoAtividadeResponse desempenhoDaAtividade(Long atividadeId, String professor) {
        Atividade atividade = verificarProfessorDaAtividade(atividadeId, professor);
        List<Submissao> submissoes = submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(atividadeId);
        return agregar(atividadeId, linhasDaTurma(atividade, submissoes));
    }

    /**
     * Valida o acesso do professor a uma atividade concluída: autenticação (401), existência (404),
     * responsabilidade pela turma (403) e conclusão da atividade (409).
     */
    private Atividade verificarProfessorDaAtividade(Long atividadeId, String professor) {
        if (vazio(professor)) {
            throw new NaoAutenticadoException("Identifique o professor pelo cabeçalho X-Professor.");
        }
        Atividade atividade = atividadeService.buscar(atividadeId);
        if (!atividade.getTurma().ehResponsavel(professor)) {
            throw new AcessoNegadoException(
                    "O professor só pode consultar dados das turmas pelas quais é responsável.");
        }
        if (atividade.getStatus() != StatusAtividade.CONCLUIDA) {
            throw new TransicaoInvalidaException("O desempenho só pode ser consultado para atividades concluídas.");
        }
        return atividade;
    }

    /**
     * Lista o desempenho individual de cada estudante da turma da atividade, incluindo quem não enviou
     * submissão (campos de submissão nulos). Ordenado por nome do estudante e, no desempate, matrícula.
     */
    @Transactional(readOnly = true)
    public List<DesempenhoEstudanteResponse> desempenhoPorEstudante(Long atividadeId, String professor) {
        Atividade atividade = verificarProfessorDaAtividade(atividadeId, professor);
        List<Submissao> submissoes = submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(atividadeId);
        return linhasDaTurma(atividade, submissoes).stream()
                .map(this::linhaEstudante)
                .sorted(Comparator
                        .comparing(DesempenhoEstudanteResponse::estudanteNome,
                                Comparator.nullsLast(String::compareTo))
                        .thenComparing(DesempenhoEstudanteResponse::matricula))
                .toList();
    }

    private DesempenhoEstudanteResponse linhaEstudante(LinhaDesempenho linha) {
        Estudante estudante = linha.estudante();
        Submissao submissao = linha.submissao();
        if (submissao == null) {
            return new DesempenhoEstudanteResponse(estudante.getMatricula(), estudante.getNome(), null, null, null,
                    null);
        }
        BigDecimal nota = linha.nota();
        return new DesempenhoEstudanteResponse(estudante.getMatricula(), estudante.getNome(), submissao.getVersao(),
                submissao.getStatus(), nota,
                nota == null ? null : ResultadoAvaliacaoResponse.de(linha.avaliacao()));
    }

    /**
     * Reduz as submissões da atividade a uma linha por estudante da turma, guardando a última versão e a
     * nota disponível (apenas avaliações concluídas). Submissões de estudantes removidos da turma são
     * ignoradas, mantendo agregado e desempenho individual sobre o mesmo roster.
     */
    private List<LinhaDesempenho> linhasDaTurma(Atividade atividade, List<Submissao> submissoes) {
        Map<String, Submissao> ultimas = new LinkedHashMap<>();
        for (Submissao submissao : submissoes) {
            ultimas.merge(submissao.getEstudante().getMatricula(), submissao,
                    (atual, candidata) -> candidata.getVersao() > atual.getVersao() ? candidata : atual);
        }
        return atividade.getTurma().getEstudantes().stream()
                .map(estudante -> linha(estudante, ultimas.get(estudante.getMatricula())))
                .toList();
    }

    private LinhaDesempenho linha(Estudante estudante, Submissao submissao) {
        if (submissao == null) {
            return new LinhaDesempenho(estudante, null, null, null);
        }
        Avaliacao avaliacao = avaliacaoRepository.findBySubmissaoId(submissao.getId()).orElse(null);
        boolean disponivel = avaliacao != null && avaliacao.resultadoDisponivel();
        return new LinhaDesempenho(estudante, submissao, disponivel ? avaliacao.getNota() : null, avaliacao);
    }

    /**
     * Deriva os agregados a partir das linhas por estudante da turma.
     */
    private DesempenhoAtividadeResponse agregar(Long atividadeId, List<LinhaDesempenho> linhas) {
        int qtdComSubmissoes = (int) linhas.stream().filter(linha -> linha.submissao() != null).count();
        Indicadores notas = indicadores(
                linhas.stream().map(LinhaDesempenho::nota).filter(Objects::nonNull).toList());
        return new DesempenhoAtividadeResponse(atividadeId, linhas.size(), qtdComSubmissoes, notas.quantidade(),
                notas.media(), notas.maiorNota(), notas.menorNota());
    }

    private Indicadores indicadores(List<BigDecimal> notas) {
        if (notas.isEmpty()) {
            return new Indicadores(0, null, null, null);
        }
        BigDecimal soma = notas.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Indicadores(notas.size(),
                soma.divide(BigDecimal.valueOf(notas.size()), 2, RoundingMode.HALF_UP),
                Collections.max(notas).setScale(2, RoundingMode.HALF_UP),
                Collections.min(notas).setScale(2, RoundingMode.HALF_UP));
    }

    @Transactional(readOnly = true)
    public DesempenhoTurmaEstudanteResponse desempenhoDoEstudanteNaTurma(String matricula, Long turmaId) {
        Estudante estudante = estudanteService.buscar(matricula);
        Turma turma = turmaService.buscar(turmaId);
        if (!turma.possuiEstudante(estudante.getMatricula())) {
            throw new AcessoNegadoException("O estudante não participa desta turma.");
        }
        Map<Long, List<Submissao>> submissoesPorAtividade = submissaoRepository
                .findByEstudanteMatriculaAndAtividadeTurmaId(estudante.getMatricula(), turmaId).stream()
                .collect(Collectors.groupingBy(submissao -> submissao.getAtividade().getId()));
        List<DesempenhoNaAtividadeResponse> atividades = atividadeService.listarDaTurma(turmaId).stream()
                .map(atividade -> situacaoNaAtividade(atividade,
                        submissoesPorAtividade.getOrDefault(atividade.getId(), List.of())))
                .toList();
        List<BigDecimal> notas = atividades.stream().map(DesempenhoNaAtividadeResponse::nota)
                .filter(Objects::nonNull).toList();
        Indicadores indicadores = indicadores(notas);
        return new DesempenhoTurmaEstudanteResponse(estudante.getMatricula(), turma.getId(), turma.getNome(),
                turma.getCodigo(), turma.getPeriodoLetivo(), atividades.size(), indicadores.quantidade(),
                indicadores.media(), indicadores.maiorNota(), indicadores.menorNota(), atividades);
    }

    private DesempenhoNaAtividadeResponse situacaoNaAtividade(Atividade atividade, List<Submissao> submissoes) {
        Submissao ultima = submissoes.stream().max(Comparator.comparingInt(Submissao::getVersao)).orElse(null);
        if (ultima == null) {
            return new DesempenhoNaAtividadeResponse(atividade.getId(), atividade.getTitulo(),
                    atividade.getStatus(), 0, null, null);
        }
        Avaliacao avaliacao = avaliacaoRepository.findBySubmissaoId(ultima.getId()).orElse(null);
        boolean disponivel = avaliacao != null && avaliacao.resultadoDisponivel();
        return new DesempenhoNaAtividadeResponse(atividade.getId(), atividade.getTitulo(), atividade.getStatus(),
                submissoes.size(), ultima.getStatus(), disponivel ? avaliacao.getNota() : null);
    }

    private record LinhaDesempenho(Estudante estudante, Submissao submissao, BigDecimal nota, Avaliacao avaliacao) {
    }

    private record Indicadores(int quantidade, BigDecimal media, BigDecimal maiorNota, BigDecimal menorNota) {
    }
}

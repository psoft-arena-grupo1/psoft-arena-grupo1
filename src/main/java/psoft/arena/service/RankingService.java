package psoft.arena.service;

import static psoft.arena.service.Validacao.vazio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import psoft.arena.dto.RankingAtividadeResponse;
import psoft.arena.dto.RankingEntradaResponse;
import psoft.arena.dto.RankingTurmaResponse;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.Submissao;
import psoft.arena.model.Turma;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.SubmissaoRepository;

@Service
@Transactional
public class RankingService {

    private final SubmissaoRepository submissaoRepository;
    private final AvaliacaoRepository avaliacaoRepository;
    private final AtividadeService atividadeService;
    private final EstudanteService estudanteService;
    private final TurmaService turmaService;
    private final GeradorRanking geradorRanking;
    private final EstrategiaPontuacao pontuacaoNotaUnica;
    private final EstrategiaPontuacao pontuacaoMedia;

    public RankingService(SubmissaoRepository submissaoRepository, AvaliacaoRepository avaliacaoRepository,
            AtividadeService atividadeService, EstudanteService estudanteService, TurmaService turmaService,
            GeradorRanking geradorRanking,
            @Qualifier("pontuacaoNotaUnica") EstrategiaPontuacao pontuacaoNotaUnica,
            @Qualifier("pontuacaoMedia") EstrategiaPontuacao pontuacaoMedia) {
        this.submissaoRepository = submissaoRepository;
        this.avaliacaoRepository = avaliacaoRepository;
        this.atividadeService = atividadeService;
        this.estudanteService = estudanteService;
        this.turmaService = turmaService;
        this.geradorRanking = geradorRanking;
        this.pontuacaoNotaUnica = pontuacaoNotaUnica;
        this.pontuacaoMedia = pontuacaoMedia;
    }

    @Transactional(readOnly = true)
    public RankingAtividadeResponse rankingDaAtividade(Long atividadeId, String professor) {
        Atividade atividade = verificarProfessorDaAtividade(atividadeId, professor);
        return rankingDaAtividade(atividade);
    }

    @Transactional(readOnly = true)
    public RankingAtividadeResponse rankingDaAtividadeDoEstudante(String matricula, Long atividadeId) {
        Estudante estudante = estudanteService.buscar(matricula);
        Atividade atividade = atividadeService.buscar(atividadeId);
        if (!atividade.getTurma().possuiEstudante(estudante.getMatricula())) {
            throw new AcessoNegadoException("O estudante não participa da turma desta atividade.");
        }
        return rankingDaAtividade(atividade);
    }

    @Transactional(readOnly = true)
    public RankingTurmaResponse rankingDaTurma(Long turmaId, String professor) {
        Turma turma = verificarProfessorDaTurma(turmaId, professor);
        return rankingDaTurma(turma);
    }

    @Transactional(readOnly = true)
    public RankingTurmaResponse rankingDaTurmaDoEstudante(String matricula, Long turmaId) {
        Estudante estudante = estudanteService.buscar(matricula);
        Turma turma = turmaService.buscar(turmaId);
        if (!turma.possuiEstudante(estudante.getMatricula())) {
            throw new AcessoNegadoException("O estudante não participa desta turma.");
        }
        return rankingDaTurma(turma);
    }

    private RankingAtividadeResponse rankingDaAtividade(Atividade atividade) {
        List<RankingEntradaResponse> entradas = geradorRanking
                .gerar(linhasDaTurma(atividade.getTurma(), List.of(atividade)), pontuacaoNotaUnica);
        return new RankingAtividadeResponse(atividade.getId(), atividade.getTitulo(), atividade.getStatus(), entradas);
    }

    private RankingTurmaResponse rankingDaTurma(Turma turma) {
        List<RankingEntradaResponse> entradas = geradorRanking
                .gerar(linhasDaTurma(turma, atividadeService.listarDaTurma(turma.getId())), pontuacaoMedia);
        return new RankingTurmaResponse(turma.getId(), turma.getNome(), turma.getCodigo(), turma.getPeriodoLetivo(),
                entradas);
    }

    private Atividade verificarProfessorDaAtividade(Long atividadeId, String professor) {
        if (vazio(professor)) {
            throw new NaoAutenticadoException("Identifique o professor pelo cabeçalho X-Professor.");
        }
        Atividade atividade = atividadeService.buscar(atividadeId);
        if (!atividade.getTurma().ehResponsavel(professor)) {
            throw new AcessoNegadoException(
                    "O professor só pode consultar dados das turmas pelas quais é responsável.");
        }
        return atividade;
    }

    private Turma verificarProfessorDaTurma(Long turmaId, String professor) {
        if (vazio(professor)) {
            throw new NaoAutenticadoException("Identifique o professor pelo cabeçalho X-Professor.");
        }
        Turma turma = turmaService.buscar(turmaId);
        if (!turma.ehResponsavel(professor)) {
            throw new AcessoNegadoException(
                    "O professor só pode consultar dados das turmas pelas quais é responsável.");
        }
        return turma;
    }

    private List<LinhaRanking> linhasDaTurma(Turma turma, List<Atividade> atividades) {
        List<LinhaRanking> linhas = new ArrayList<>();
        for (Estudante estudante : turma.getEstudantes()) {
            Map<Long, List<Submissao>> porAtividade = submissaoRepository
                    .findByEstudanteMatriculaAndAtividadeTurmaId(estudante.getMatricula(), turma.getId()).stream()
                    .collect(Collectors.groupingBy(submissao -> submissao.getAtividade().getId()));
            List<BigDecimal> notas = atividades.stream()
                    .map(atividade -> notaNaAtividade(porAtividade.getOrDefault(atividade.getId(), List.of())))
                    .filter(Objects::nonNull)
                    .toList();
            linhas.add(new LinhaRanking(estudante, notas));
        }
        return linhas;
    }

    private BigDecimal notaNaAtividade(List<Submissao> submissoes) {
        return submissoes.stream()
                .max(Comparator.comparingInt(Submissao::getVersao))
                .flatMap(ultima -> avaliacaoRepository.findBySubmissaoId(ultima.getId())
                        .filter(Avaliacao::resultadoDisponivel))
                .map(Avaliacao::getNota)
                .orElse(null);
    }
}

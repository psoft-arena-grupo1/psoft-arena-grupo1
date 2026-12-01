package psoft.arena.service;

import static psoft.arena.service.Validacao.vazio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import psoft.arena.dto.DesempenhoAtividadeResponse;
import psoft.arena.dto.DesempenhoEstudanteResponse;
import psoft.arena.dto.ResultadoAvaliacaoResponse;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.exception.TransicaoInvalidaException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.StatusAtividade;
import psoft.arena.model.Submissao;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.SubmissaoRepository;

@Service
@Transactional
public class DesempenhoService {

    private final SubmissaoRepository submissaoRepository;
    private final AvaliacaoRepository avaliacaoRepository;
    private final AtividadeService atividadeService;

    public DesempenhoService(SubmissaoRepository submissaoRepository, AvaliacaoRepository avaliacaoRepository,
            AtividadeService atividadeService) {
        this.submissaoRepository = submissaoRepository;
        this.avaliacaoRepository = avaliacaoRepository;
        this.atividadeService = atividadeService;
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
        int qtdComSubmissoes = 0;
        int avaliacoesConcluidas = 0;
        BigDecimal soma = BigDecimal.ZERO;
        BigDecimal maiorNota = null;
        BigDecimal menorNota = null;
        for (LinhaDesempenho linha : linhas) {
            if (linha.submissao() != null) {
                qtdComSubmissoes++;
            }
            BigDecimal nota = linha.nota();
            if (nota == null) {
                continue;
            }
            avaliacoesConcluidas++;
            soma = soma.add(nota);
            if (maiorNota == null || nota.compareTo(maiorNota) > 0) {
                maiorNota = nota;
            }
            if (menorNota == null || nota.compareTo(menorNota) < 0) {
                menorNota = nota;
            }
        }
        BigDecimal media = avaliacoesConcluidas == 0 ? null
                : soma.divide(BigDecimal.valueOf(avaliacoesConcluidas), 2, RoundingMode.HALF_UP);
        maiorNota = maiorNota == null ? null : maiorNota.setScale(2, RoundingMode.HALF_UP);
        menorNota = menorNota == null ? null : menorNota.setScale(2, RoundingMode.HALF_UP);
        return new DesempenhoAtividadeResponse(atividadeId, linhas.size(), qtdComSubmissoes, avaliacoesConcluidas,
                media, maiorNota, menorNota);
    }

    private record LinhaDesempenho(Estudante estudante, Submissao submissao, BigDecimal nota, Avaliacao avaliacao) {
    }
}

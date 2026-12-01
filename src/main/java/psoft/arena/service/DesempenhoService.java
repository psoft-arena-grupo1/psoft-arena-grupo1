package psoft.arena.service;

import static psoft.arena.service.Validacao.vazio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import psoft.arena.dto.DesempenhoAtividadeResponse;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.exception.TransicaoInvalidaException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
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
        if (vazio(professor)) {
            throw new NaoAutenticadoException("Identifique o professor pelo cabeçalho X-Professor.");
        }
        Atividade atividade = atividadeService.buscar(atividadeId);
        if (!atividade.getTurma().ehResponsavel(professor)) {
            throw new AcessoNegadoException(
                    "O professor só pode consultar submissões das turmas pelas quais é responsável.");
        }
        if (atividade.getStatus() != StatusAtividade.CONCLUIDA) {
            throw new TransicaoInvalidaException("O desempenho só pode ser consultado para atividades concluídas.");
        }
        List<Submissao> submissoes = submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(atividadeId);
        return agregar(atividadeId, atividade.getTurma().getEstudantes().size(), submissoes);
    }

    /**
     * Reduz as submissões da atividade a uma linha por estudante, guardando a última versão e a nota
     * disponível (apenas avaliações concluídas). Reutilizado pelo desempenho individual da Etapa 2.
     */
    private List<LinhaDesempenho> linhasPorEstudante(List<Submissao> submissoes) {
        Map<String, Submissao> ultimas = new LinkedHashMap<>();
        for (Submissao submissao : submissoes) {
            ultimas.merge(submissao.getEstudante().getMatricula(), submissao,
                    (atual, candidata) -> candidata.getVersao() > atual.getVersao() ? candidata : atual);
        }
        return ultimas.values().stream().map(this::linha).toList();
    }

    private LinhaDesempenho linha(Submissao submissao) {
        Avaliacao avaliacao = avaliacaoRepository.findBySubmissaoId(submissao.getId()).orElse(null);
        boolean disponivel = avaliacao != null && avaliacao.resultadoDisponivel();
        return new LinhaDesempenho(submissao, disponivel ? avaliacao.getNota() : null);
    }

    /**
     * Deriva os agregados a partir das linhas por estudante. Reutilizado pela Etapa 2.
     */
    private DesempenhoAtividadeResponse agregar(Long atividadeId, int qtdEstudantes, List<Submissao> submissoes) {
        List<LinhaDesempenho> linhas = linhasPorEstudante(submissoes);
        int avaliacoesConcluidas = 0;
        BigDecimal soma = BigDecimal.ZERO;
        BigDecimal maiorNota = null;
        BigDecimal menorNota = null;
        for (LinhaDesempenho linha : linhas) {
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
        return new DesempenhoAtividadeResponse(atividadeId, qtdEstudantes, linhas.size(), avaliacoesConcluidas,
                media, maiorNota, menorNota);
    }

    private record LinhaDesempenho(Submissao submissao, BigDecimal nota) {
    }
}

package psoft.arena.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import psoft.arena.model.Avaliacao;
import psoft.arena.model.StatusSubmissao;
import psoft.arena.model.Submissao;

public record DetalheSubmissaoResponse(Long id, Long atividadeId, String atividadeTitulo, Long turmaId,
        String turmaNome, String turmaCodigo, String periodoLetivo, String matricula, String estudanteNome,
        LocalDateTime dataHora,
        int versao, StatusSubmissao status, BigDecimal nota, String codigoFonte,
        List<HistoricoSubmissaoResponse> historico, ResultadoAvaliacaoResponse avaliacao) {

    public static DetalheSubmissaoResponse de(Submissao submissao, Avaliacao avaliacao) {
        ResumoSubmissaoResponse resumo = ResumoSubmissaoResponse.de(submissao, avaliacao);
        boolean resultadoDisponivel = avaliacao != null && avaliacao.resultadoDisponivel();
        return new DetalheSubmissaoResponse(resumo.id(), resumo.atividadeId(), resumo.atividadeTitulo(),
                resumo.turmaId(), resumo.turmaNome(), resumo.turmaCodigo(), resumo.periodoLetivo(),
                resumo.matricula(), resumo.estudanteNome(), resumo.dataHora(), resumo.versao(), resumo.status(), resumo.nota(),
                submissao.getCodigoFonte(),
                submissao.getHistorico().stream().map(HistoricoSubmissaoResponse::de).toList(),
                resultadoDisponivel ? ResultadoAvaliacaoResponse.de(avaliacao) : null);
    }
}

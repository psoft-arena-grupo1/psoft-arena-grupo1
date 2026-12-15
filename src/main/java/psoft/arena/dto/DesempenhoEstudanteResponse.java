package psoft.arena.dto;

import java.math.BigDecimal;

import psoft.arena.model.StatusSubmissao;

public record DesempenhoEstudanteResponse(String matricula, String estudanteNome, Integer versao,
        StatusSubmissao status, BigDecimal nota, ResultadoAvaliacaoResponse avaliacao) {
}

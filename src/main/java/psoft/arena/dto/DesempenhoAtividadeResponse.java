package psoft.arena.dto;

import java.math.BigDecimal;

public record DesempenhoAtividadeResponse(Long atividadeId, int qtdEstudantes, int qtdComSubmissoes,
        int avaliacoesConcluidas, BigDecimal media, BigDecimal maiorNota, BigDecimal menorNota) {
}

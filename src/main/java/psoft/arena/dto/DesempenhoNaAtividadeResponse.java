package psoft.arena.dto;

import java.math.BigDecimal;

import psoft.arena.model.StatusAtividade;
import psoft.arena.model.StatusSubmissao;

public record DesempenhoNaAtividadeResponse(Long atividadeId, String atividadeTitulo,
        StatusAtividade atividadeStatus, int quantidadeSubmissoes, StatusSubmissao statusUltimaSubmissao,
        BigDecimal nota) {
}
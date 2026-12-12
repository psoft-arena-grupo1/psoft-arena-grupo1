package psoft.arena.dto;

import java.util.List;

import psoft.arena.model.StatusAtividade;

public record RankingAtividadeResponse(Long atividadeId, String atividadeTitulo, StatusAtividade atividadeStatus,
        List<RankingEntradaResponse> entradas) {
}

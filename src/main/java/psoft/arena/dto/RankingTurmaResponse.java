package psoft.arena.dto;

import java.util.List;

public record RankingTurmaResponse(Long turmaId, String turmaNome, String turmaCodigo, String periodoLetivo,
        List<RankingEntradaResponse> entradas) {
}

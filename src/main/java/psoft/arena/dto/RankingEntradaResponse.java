package psoft.arena.dto;

import java.math.BigDecimal;

public record RankingEntradaResponse(int posicao, String matricula, String estudanteNome, BigDecimal pontuacao) {
}

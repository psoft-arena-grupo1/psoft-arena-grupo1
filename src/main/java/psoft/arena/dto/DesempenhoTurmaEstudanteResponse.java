package psoft.arena.dto;

import java.math.BigDecimal;
import java.util.List;

public record DesempenhoTurmaEstudanteResponse(String matricula, Long turmaId, String turmaNome,
        String turmaCodigo, String periodoLetivo, int quantidadeAtividades, int atividadesAvaliadas,
        BigDecimal media, BigDecimal maiorNota, BigDecimal menorNota,
        List<DesempenhoNaAtividadeResponse> atividades) {
}
package psoft.arena.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Component;

import psoft.arena.dto.RankingEntradaResponse;
import psoft.arena.model.Estudante;

@Component
public class GeradorRanking {

    public List<RankingEntradaResponse> gerar(List<LinhaRanking> linhas, EstrategiaPontuacao estrategia) {
        List<Pontuada> pontuadas = linhas.stream()
                .map(linha -> new Pontuada(linha.estudante(), estrategia.calcular(linha)))
                .sorted(Comparator.comparing(Pontuada::pontuacao).reversed()
                        .thenComparing(pontuada -> pontuada.estudante().getNome())
                        .thenComparing(pontuada -> pontuada.estudante().getMatricula()))
                .toList();
        return posicionar(pontuadas);
    }

    private List<RankingEntradaResponse> posicionar(List<Pontuada> pontuadas) {
        List<RankingEntradaResponse> entradas = new ArrayList<>();
        int posicao = 1;
        for (int i = 0; i < pontuadas.size(); i++) {
            Pontuada atual = pontuadas.get(i);
            if (i > 0 && atual.pontuacao().compareTo(pontuadas.get(i - 1).pontuacao()) != 0) {
                posicao = i + 1;
            }
            Estudante estudante = atual.estudante();
            entradas.add(new RankingEntradaResponse(posicao, estudante.getMatricula(), estudante.getNome(),
                    atual.pontuacao()));
        }
        return entradas;
    }

    private record Pontuada(Estudante estudante, BigDecimal pontuacao) {
    }
}

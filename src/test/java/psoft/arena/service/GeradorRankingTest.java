package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import psoft.arena.dto.RankingEntradaResponse;
import psoft.arena.model.Estudante;

class GeradorRankingTest {

    private GeradorRanking gerador;
    private EstrategiaPontuacao estrategia;

    @BeforeEach
    void setUp() {
        gerador = new GeradorRanking();
        estrategia = new PontuacaoNotaUnica();
    }

    private LinhaRanking linha(String nome, String matricula, String nota) {
        Estudante estudante = new Estudante(nome, matricula, matricula + "@email.com");
        return new LinhaRanking(estudante, nota == null ? List.of() : List.of(new BigDecimal(nota)));
    }

    @Test
    void ordenaPontuacoesEmpatadasComPosicoesCompartilhadas() {
        List<RankingEntradaResponse> entradas = gerador.gerar(
                List.of(linha("Maria", "123", "8.00"), linha("João", "456", "9.00"),
                        linha("Ana", "789", "8.00"), linha("Pedro", "012", "7.00")),
                estrategia);

        assertEquals(4, entradas.size());
        assertEquals(1, entradas.get(0).posicao());
        assertEquals("456", entradas.get(0).matricula());
        assertEquals(new BigDecimal("9.00"), entradas.get(0).pontuacao());
        assertEquals(2, entradas.get(1).posicao());
        assertEquals("789", entradas.get(1).matricula());
        assertEquals(2, entradas.get(2).posicao());
        assertEquals("123", entradas.get(2).matricula());
        assertEquals(4, entradas.get(3).posicao());
        assertEquals("012", entradas.get(3).matricula());
    }

    @Test
    void empateGeralAtribuiPrimeiraPosicaoParaTodos() {
        List<RankingEntradaResponse> entradas = gerador.gerar(
                List.of(linha("Maria", "123", "5.00"), linha("João", "456", "5.00"), linha("Ana", "789", "5.00")),
                estrategia);

        entradas.forEach(entrada -> assertEquals(1, entrada.posicao()));
        assertEquals(List.of("789", "456", "123"), entradas.stream().map(RankingEntradaResponse::matricula).toList());
    }

    @Test
    void desempataEmpatesPorNomeEMatricula() {
        List<RankingEntradaResponse> entradas = gerador.gerar(
                List.of(linha("Bruno", "555", "6.00"), linha("Ana", "222", "6.00"), linha("Ana", "111", "6.00")),
                estrategia);

        assertEquals(List.of("111", "222", "555"), entradas.stream().map(RankingEntradaResponse::matricula).toList());
    }

    @Test
    void semNotasEmpataComPontuacaoZero() {
        List<RankingEntradaResponse> entradas = gerador.gerar(
                List.of(linha("Maria", "123", null), linha("João", "456", null)),
                estrategia);

        assertEquals(1, entradas.get(0).posicao());
        assertEquals(1, entradas.get(1).posicao());
        assertEquals(new BigDecimal("0.00"), entradas.get(0).pontuacao());
        assertEquals(new BigDecimal("0.00"), entradas.get(1).pontuacao());
        assertEquals(List.of("456", "123"), entradas.stream().map(RankingEntradaResponse::matricula).toList());
    }

    @Test
    void listaVaziaGeraRankingVazio() {
        assertEquals(List.of(), gerador.gerar(List.of(), estrategia));
    }

    @Test
    void pontuacaoMediaDivideASomaPeloNumeroDeNotas() {
        PontuacaoMedia media = new PontuacaoMedia();

        BigDecimal calculada = media.calcular(
                new LinhaRanking(new Estudante("Maria", "123", "m@email.com"),
                        List.of(new BigDecimal("8.00"), new BigDecimal("9.01"))));

        assertEquals(new BigDecimal("8.51"), calculada);
        assertEquals(new BigDecimal("0.00"), media.calcular(new LinhaRanking(
                new Estudante("Maria", "123", "m@email.com"), List.of())));
    }

    @Test
    void pontuacaoNotaUnicaMantemNotaComDuasCasas() {
        BigDecimal calculada = estrategia.calcular(
                new LinhaRanking(new Estudante("Maria", "123", "m@email.com"), List.of(new BigDecimal("8.5"))));

        assertEquals(new BigDecimal("8.50"), calculada);
    }
}

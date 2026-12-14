package psoft.arena.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class FeedbackAvaliacaoTest {

    private Avaliacao novaAvaliacao() {
        Turma turma = new Turma("POO", "POO-1", "2026.1", "Ana");
        Estudante estudante = new Estudante("123", "Maria", "maria@email.com");
        turma.adicionarEstudante(estudante);
        Problema problema = new Problema("Biblioteca", "d", "rf", "rp");
        EstrategiaAvaliacao estrategia = new EstrategiaAvaliacao("Smells", TipoEstrategia.CODE_SMELLS, "d", "p");
        ModeloLlm llm = new ModeloLlm("grok-3", "https://api.x.ai/v1", "chave");
        Atividade atividade = new Atividade(problema, turma, estrategia, llm, "Lab 1", "d",
                LocalDateTime.of(2999, 12, 31, 23, 59));
        Submissao submissao = new Submissao(estudante, atividade, "public class A {}", 1);
        return new Avaliacao(submissao);
    }

    @Test
    void criaFeedbackParaAvaliacaoConcluidaERemoveEspacosDoComentario() {
        Avaliacao avaliacao = novaAvaliacao();
        avaliacao.concluir(new BigDecimal("8.5"), "e1", "j1");

        FeedbackAvaliacao feedback = new FeedbackAvaliacao(avaliacao, true, "  Avaliação justa e clara.  ");

        assertEquals(avaliacao, feedback.getAvaliacao());
        assertTrue(feedback.isConcorda());
        assertEquals("Avaliação justa e clara.", feedback.getComentario());
        assertNotNull(feedback.getDataHora());
    }

    @Test
    void criaFeedbackDeDiscordancia() {
        Avaliacao avaliacao = novaAvaliacao();
        avaliacao.concluir(new BigDecimal("4.0"), "e1", "j1");

        FeedbackAvaliacao feedback = new FeedbackAvaliacao(avaliacao, false, "Discordo da penalidade.");

        assertFalse(feedback.isConcorda());
        assertEquals("Discordo da penalidade.", feedback.getComentario());
    }

    @Test
    void recusaAvaliacaoNula() {
        assertThrows(IllegalArgumentException.class, () -> new FeedbackAvaliacao(null, true, "ok"));
    }

    @Test
    void recusaAvaliacaoEmProcessamento() {
        Avaliacao avaliacao = novaAvaliacao();

        assertThrows(IllegalArgumentException.class, () -> new FeedbackAvaliacao(avaliacao, true, "ok"));
    }

    @Test
    void recusaAvaliacaoComFalha() {
        Avaliacao avaliacao = novaAvaliacao();
        avaliacao.falhar("timeout");

        assertThrows(IllegalArgumentException.class, () -> new FeedbackAvaliacao(avaliacao, false, "falhou"));
    }

    @Test
    void recusaConcordanciaNula() {
        Avaliacao avaliacao = novaAvaliacao();
        avaliacao.concluir(new BigDecimal("9.0"), "e1", "j1");

        assertThrows(IllegalArgumentException.class, () -> new FeedbackAvaliacao(avaliacao, null, "ok"));
    }

    @Test
    void recusaComentarioNuloOuEmBranco() {
        Avaliacao avaliacao = novaAvaliacao();
        avaliacao.concluir(new BigDecimal("9.0"), "e1", "j1");

        assertThrows(IllegalArgumentException.class, () -> new FeedbackAvaliacao(avaliacao, true, null));
        assertThrows(IllegalArgumentException.class, () -> new FeedbackAvaliacao(avaliacao, true, "   "));
    }
}

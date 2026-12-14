package psoft.arena.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.FeedbackAvaliacao;
import psoft.arena.model.Submissao;
import psoft.arena.model.Turma;

public record FeedbackAvaliacaoResponse(
        Long id,
        Long avaliacaoId,
        Long submissaoId,
        int versao,
        Long atividadeId,
        String tituloAtividade,
        Long turmaId,
        String matriculaEstudante,
        String nomeEstudante,
        BigDecimal notaAvaliacao,
        boolean concorda,
        String comentario,
        LocalDateTime dataHora) {

    public static FeedbackAvaliacaoResponse de(FeedbackAvaliacao feedback) {
        Avaliacao avaliacao = feedback.getAvaliacao();
        Submissao submissao = avaliacao.getSubmissao();
        Atividade atividade = submissao.getAtividade();
        Turma turma = atividade.getTurma();
        Estudante estudante = submissao.getEstudante();
        return new FeedbackAvaliacaoResponse(
                feedback.getId(),
                avaliacao.getId(),
                submissao.getId(),
                submissao.getVersao(),
                atividade.getId(),
                atividade.getTitulo(),
                turma.getId(),
                estudante.getMatricula(),
                estudante.getNome(),
                avaliacao.getNota(),
                feedback.isConcorda(),
                feedback.getComentario(),
                feedback.getDataHora());
    }
}

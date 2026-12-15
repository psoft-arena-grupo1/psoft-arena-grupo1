package psoft.arena.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.StatusSubmissao;
import psoft.arena.model.Submissao;
import psoft.arena.model.Turma;

public record ResumoSubmissaoResponse(Long id, Long atividadeId, String atividadeTitulo, Long turmaId,
        String turmaNome, String turmaCodigo, String periodoLetivo, String matricula, String estudanteNome,
        LocalDateTime dataHora,
        int versao, StatusSubmissao status, BigDecimal nota) {

    public static ResumoSubmissaoResponse de(Submissao submissao, Avaliacao avaliacao) {
        Atividade atividade = submissao.getAtividade();
        Turma turma = atividade.getTurma();
        return new ResumoSubmissaoResponse(submissao.getId(), atividade.getId(), atividade.getTitulo(),
                turma.getId(), turma.getNome(), turma.getCodigo(), turma.getPeriodoLetivo(),
                submissao.getEstudante().getMatricula(), submissao.getEstudante().getNome(), submissao.getDataHora(), submissao.getVersao(),
                submissao.getStatus(), 
                avaliacao != null && avaliacao.resultadoDisponivel() ? avaliacao.getNota() : null);
    }
}

package psoft.arena.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import psoft.arena.model.FeedbackAvaliacao;

public interface FeedbackAvaliacaoRepository extends JpaRepository<FeedbackAvaliacao, Long> {

    List<FeedbackAvaliacao> findByAvaliacaoSubmissaoIdOrderByDataHoraAscIdAsc(Long submissaoId);

    List<FeedbackAvaliacao> findByAvaliacaoSubmissaoEstudanteMatriculaOrderByDataHoraAscIdAsc(String matricula);

    List<FeedbackAvaliacao> findByAvaliacaoSubmissaoAtividadeTurmaIdOrderByDataHoraAscIdAsc(Long turmaId);

    List<FeedbackAvaliacao> findByAvaliacaoSubmissaoAtividadeIdOrderByDataHoraAscIdAsc(Long atividadeId);
}

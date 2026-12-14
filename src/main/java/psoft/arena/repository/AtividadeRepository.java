package psoft.arena.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import psoft.arena.model.Atividade;

public interface AtividadeRepository extends JpaRepository<Atividade, Long> {

    boolean existsByProblemaId(Long problemaId);

    boolean existsByLlmPadraoId(Long llmId);

    boolean existsByLlmsAdicionaisId(Long llmId);

    List<Atividade> findByTurmaEstudantesMatricula(String matricula);

    List<Atividade> findByTurmaIdOrderByIdAsc(Long turmaId);
}

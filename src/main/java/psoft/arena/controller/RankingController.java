package psoft.arena.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import psoft.arena.dto.RankingAtividadeResponse;
import psoft.arena.dto.RankingTurmaResponse;
import psoft.arena.service.RankingService;

@RestController
@Tag(name = "Ranking", description = "US17 - Ranking de desempenho dos estudantes em uma atividade ou turma")
public class RankingController {

    private final RankingService rankingService;

    public RankingController(RankingService rankingService) {
        this.rankingService = rankingService;
    }

    @GetMapping("/atividades/{atividadeId}/ranking")
    @Operation(summary = "US17 - Professor responsável consulta o ranking da atividade")
    public RankingAtividadeResponse rankingDaAtividade(@PathVariable Long atividadeId,
            @RequestHeader(name = SubmissaoController.CABECALHO_PROFESSOR, required = false) String professor) {
        return rankingService.rankingDaAtividade(atividadeId, professor);
    }

    @GetMapping("/turmas/{turmaId}/ranking")
    @Operation(summary = "US17 - Professor responsável consulta o ranking da turma")
    public RankingTurmaResponse rankingDaTurma(@PathVariable Long turmaId,
            @RequestHeader(name = SubmissaoController.CABECALHO_PROFESSOR, required = false) String professor) {
        return rankingService.rankingDaTurma(turmaId, professor);
    }
}

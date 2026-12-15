package psoft.arena.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import psoft.arena.dto.FeedbackAvaliacaoRequest;
import psoft.arena.dto.FeedbackAvaliacaoResponse;
import psoft.arena.service.FeedbackAvaliacaoService;

@RestController
@Tag(name = "Feedbacks", description = "US19 - Feedback sobre a avaliação")
public class FeedbackAvaliacaoController {

    private final FeedbackAvaliacaoService feedbackService;

    public FeedbackAvaliacaoController(FeedbackAvaliacaoService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @PostMapping("/estudantes/{matricula}/submissoes/{submissaoId}/feedbacks")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "US19 - Estudante envia feedback sobre a avaliação concluída de sua submissão")
    public FeedbackAvaliacaoResponse enviar(@PathVariable String matricula, @PathVariable Long submissaoId,
            @RequestBody FeedbackAvaliacaoRequest req) {
        return feedbackService.enviar(matricula, submissaoId, req);
    }

    @GetMapping("/estudantes/{matricula}/submissoes/{submissaoId}/feedbacks")
    @Operation(summary = "US19 - Estudante consulta o histórico de feedbacks enviados para a avaliação de sua submissão")
    public List<FeedbackAvaliacaoResponse> listarDaSubmissao(@PathVariable String matricula,
            @PathVariable Long submissaoId) {
        return feedbackService.listarDaSubmissaoDoEstudante(matricula, submissaoId);
    }

    @GetMapping("/estudantes/{matricula}/feedbacks")
    @Operation(summary = "US19 - Estudante consulta o histórico de todos os feedbacks que enviou")
    public List<FeedbackAvaliacaoResponse> listarDoEstudante(@PathVariable String matricula) {
        return feedbackService.listarDoEstudante(matricula);
    }

    @GetMapping("/turmas/{turmaId}/feedbacks")
    @Operation(summary = "US19 - Professor responsável consulta os feedbacks enviados pelos estudantes da turma")
    public List<FeedbackAvaliacaoResponse> listarDaTurma(@PathVariable Long turmaId,
            @RequestHeader(name = SubmissaoController.CABECALHO_PROFESSOR, required = false) String professor) {
        return feedbackService.listarDaTurma(turmaId, professor);
    }

    @GetMapping("/atividades/{atividadeId}/feedbacks")
    @Operation(summary = "US19 - Professor responsável consulta os feedbacks enviados pelos estudantes na atividade")
    public List<FeedbackAvaliacaoResponse> listarDaAtividade(@PathVariable Long atividadeId,
            @RequestHeader(name = SubmissaoController.CABECALHO_PROFESSOR, required = false) String professor) {
        return feedbackService.listarDaAtividade(atividadeId, professor);
    }
}

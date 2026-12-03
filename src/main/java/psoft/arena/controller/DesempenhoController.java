package psoft.arena.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import psoft.arena.dto.DesempenhoAtividadeResponse;
import psoft.arena.dto.DesempenhoEstudanteResponse;
import psoft.arena.service.DesempenhoService;

@RestController
@RequestMapping("/atividades/{atividadeId}/desempenho")
@Tag(name = "Desempenho", description = "US15 - Desempenho dos estudantes em uma atividade")
public class DesempenhoController {

    private final DesempenhoService desempenhoService;

    public DesempenhoController(DesempenhoService desempenhoService) {
        this.desempenhoService = desempenhoService;
    }

    @GetMapping
    @Operation(summary = "US15 - Professor responsável consulta o desempenho agregado da atividade concluída")
    public DesempenhoAtividadeResponse desempenho(@PathVariable Long atividadeId,
            @RequestHeader(name = SubmissaoController.CABECALHO_PROFESSOR, required = false) String professor) {
        return desempenhoService.desempenhoDaAtividade(atividadeId, professor);
    }

    @GetMapping("/estudantes")
    @Operation(summary = "US15 - Professor responsável consulta o desempenho individual dos estudantes da atividade concluída")
    public List<DesempenhoEstudanteResponse> porEstudante(@PathVariable Long atividadeId,
            @RequestHeader(name = SubmissaoController.CABECALHO_PROFESSOR, required = false) String professor) {
        return desempenhoService.desempenhoPorEstudante(atividadeId, professor);
    }
}

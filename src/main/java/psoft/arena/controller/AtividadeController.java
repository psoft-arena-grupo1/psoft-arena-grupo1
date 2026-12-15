package psoft.arena.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import psoft.arena.dto.AtividadeRequest;
import psoft.arena.dto.LlmAdicionalRequest;
import psoft.arena.model.Atividade;
import psoft.arena.service.AtividadeService;

@RestController
@RequestMapping("/atividades")
@Tag(name = "Atividades", description = "US06 e US18 - Criação de atividades e configuração de LLMs")
public class AtividadeController {

    private final AtividadeService atividadeService;

    public AtividadeController(AtividadeService atividadeService) {
        this.atividadeService = atividadeService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cria uma atividade aberta para uma turma ativa e um problema ativo")
    public Atividade criar(@RequestBody AtividadeRequest dados) {
        return atividadeService.criar(dados);
    }

    @GetMapping
    @Operation(summary = "Lista as atividades")
    public List<Atividade> listar() {
        return atividadeService.listar();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulta uma atividade")
    public Atividade buscar(@PathVariable Long id) {
        return atividadeService.buscar(id);
    }

    @PatchMapping("/{id}/encerrar")
    @Operation(summary = "Encerra uma atividade, alterando seu status para concluída")
    public Atividade encerrar(@PathVariable Long id) {
        return atividadeService.encerrar(id);
    }

    @PostMapping("/{id}/llms")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Adiciona à atividade um modelo de LLM já cadastrado, mantendo o LLM padrão")
    public Atividade adicionarLlm(@PathVariable Long id, @RequestBody LlmAdicionalRequest dados) {
        return atividadeService.adicionarLlm(id, dados);
    }

    @DeleteMapping("/{id}/llms/{llmId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove um LLM adicional da atividade, sem removê-lo do cadastro")
    public void removerLlm(@PathVariable Long id, @PathVariable Long llmId) {
        atividadeService.removerLlm(id, llmId);
    }
}

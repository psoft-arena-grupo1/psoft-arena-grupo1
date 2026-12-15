package psoft.arena.controller;

import java.nio.charset.StandardCharsets;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import psoft.arena.service.ExportacaoResultadosService;

@RestController
@Tag(name = "Exportação", description = "US20 - Exportação dos resultados de uma atividade ou turma em CSV")
public class ExportacaoController {

    static final MediaType TEXT_CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);
    /** BOM UTF-8 para que planilhas (ex.: Excel) reconheçam os acentos. */
    private static final String BOM = "﻿";

    private final ExportacaoResultadosService exportacaoService;

    public ExportacaoController(ExportacaoResultadosService exportacaoService) {
        this.exportacaoService = exportacaoService;
    }

    @GetMapping("/atividades/{atividadeId}/resultados/csv")
    @Operation(summary = "US20 - Professor responsável exporta os resultados da atividade em CSV")
    public ResponseEntity<byte[]> exportarAtividade(@PathVariable Long atividadeId,
            @RequestHeader(name = SubmissaoController.CABECALHO_PROFESSOR, required = false) String professor) {
        return csv("resultados-atividade-" + atividadeId + ".csv",
                exportacaoService.exportarAtividade(atividadeId, professor));
    }

    @GetMapping("/turmas/{turmaId}/resultados/csv")
    @Operation(summary = "US20 - Professor responsável exporta os resultados da turma em CSV")
    public ResponseEntity<byte[]> exportarTurma(@PathVariable Long turmaId,
            @RequestHeader(name = SubmissaoController.CABECALHO_PROFESSOR, required = false) String professor) {
        return csv("resultados-turma-" + turmaId + ".csv", exportacaoService.exportarTurma(turmaId, professor));
    }

    private ResponseEntity<byte[]> csv(String nomeArquivo, String conteudo) {
        return ResponseEntity.ok()
                .contentType(TEXT_CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(nomeArquivo).build().toString())
                .body((BOM + conteudo).getBytes(StandardCharsets.UTF_8));
    }
}

package psoft.arena.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import psoft.arena.model.Avaliacao;
import psoft.arena.model.Submissao;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.SubmissaoRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExportacaoApiTest {

    private static final String CODIGO = "public class Biblioteca { }";
    private static final String PROFESSOR = "Ana";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private SubmissaoRepository submissaoRepository;
    @Autowired
    private AvaliacaoRepository avaliacaoRepository;

    private Integer turmaId;
    private Integer problemaId;
    private Integer estrategiaId;
    private Integer llmId;
    private Integer atividadeId;

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder req, String corpo) {
        return req.contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private Integer criarId(String url, String corpo) throws Exception {
        String resposta = mvc.perform(json(post(url), corpo)).andReturn().getResponse().getContentAsString();
        return JsonPath.read(resposta, "$.id");
    }

    private Integer criarAtividade(String titulo) throws Exception {
        return criarId("/atividades", "{\"problemaId\":" + problemaId + ",\"turmaId\":" + turmaId
                + ",\"estrategiaId\":" + estrategiaId + ",\"llmPadraoId\":" + llmId
                + ",\"titulo\":\"" + titulo + "\",\"descricao\":\"d\",\"prazo\":\"2999-12-31T23:59:00\"}");
    }

    private void criarEstudanteNaTurma(String matricula, String nome) throws Exception {
        mvc.perform(json(post("/estudantes"),
                "{\"nome\":\"" + nome + "\",\"matricula\":\"" + matricula + "\",\"email\":\"" + matricula
                        + "@email.com\"}"))
                .andExpect(status().isCreated());
        mvc.perform(json(post("/turmas/" + turmaId + "/estudantes"), "{\"matricula\":\"" + matricula + "\"}"))
                .andExpect(status().is2xxSuccessful());
    }

    private Integer submeter(Integer atividade, String matricula) throws Exception {
        String resposta = mvc.perform(json(post("/atividades/" + atividade + "/submissoes"),
                "{\"matricula\":\"" + matricula + "\",\"codigoFonte\":\"" + CODIGO + "\"}")
                .header("X-Matricula", matricula)).andReturn().getResponse().getContentAsString();
        return JsonPath.read(resposta, "$.id");
    }

    private void concluirAvaliacao(Integer submissaoId, String nota) {
        Submissao submissao = submissaoRepository.findById(submissaoId.longValue()).orElseThrow();
        submissao.encaminhar();
        submissao.iniciarProcessamento();
        submissao.concluir();
        Avaliacao avaliacao = new Avaliacao(submissao);
        avaliacao.concluir(new BigDecimal(nota), "Usa State", "Bom projeto.");
        avaliacaoRepository.save(avaliacao);
    }

    private String[] baixarCsv(String url) throws Exception {
        byte[] corpo = mvc.perform(get(url).header("X-Professor", PROFESSOR))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        String csv = new String(corpo, StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("﻿"), "CSV deve começar com BOM UTF-8");
        return csv.substring(1).split("\r\n");
    }

    @BeforeEach
    void setUp() throws Exception {
        turmaId = criarId("/turmas", "{\"nome\":\"POO\",\"codigo\":\"P1\",\"periodoLetivo\":\"2026.1\","
                + "\"professorResponsavel\":\"" + PROFESSOR + "\"}");
        problemaId = criarId("/problemas",
                "{\"titulo\":\"Biblioteca\",\"descricao\":\"d\",\"requisitosFuncionais\":\"rf\",\"requisitosDeProjeto\":\"rp\"}");
        estrategiaId = criarId("/estrategias",
                "{\"nome\":\"Smells\",\"tipo\":\"CODE_SMELLS\",\"descricao\":\"d\",\"prompt\":\"p\"}");
        llmId = criarId("/llms",
                "{\"nome\":\"grok-3\",\"urlApi\":\"https://api.x.ai/v1\",\"chaveApi\":\"segredo-123\"}");
        criarEstudanteNaTurma("123", "Maria");
        criarEstudanteNaTurma("456", "João");
        atividadeId = criarAtividade("Lab 1");
    }

    @Test
    void exportaResultadosDaAtividadeComoArquivoCsv() throws Exception {
        mvc.perform(get("/atividades/" + atividadeId + "/resultados/csv").header("X-Professor", PROFESSOR))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, startsWith("text/csv")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        containsString("attachment; filename=\"resultados-atividade-" + atividadeId + ".csv\"")));
    }

    @Test
    void csvDaAtividadeTrazUmaLinhaPorEstudante() throws Exception {
        submeter(atividadeId, "123");
        Integer segunda = submeter(atividadeId, "123");
        concluirAvaliacao(segunda, "8.50");

        String[] linhas = baixarCsv("/atividades/" + atividadeId + "/resultados/csv");

        assertEquals(3, linhas.length);
        assertEquals("estudante,matricula,atividade,quantidade_submissoes,ultima_submissao,status,nota", linhas[0]);
        assertEquals("João,456,Lab 1,0,,,", linhas[1]);
        assertTrue(linhas[2].startsWith("Maria,123,Lab 1,2,"), linhas[2]);
        assertTrue(linhas[2].endsWith(",CONCLUIDA,8.50"), linhas[2]);
    }

    @Test
    void csvDaTurmaTrazTodasAsAtividades() throws Exception {
        Integer lab2 = criarAtividade("Lab 2");
        submeter(lab2, "456");

        mvc.perform(get("/turmas/" + turmaId + "/resultados/csv").header("X-Professor", PROFESSOR))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        containsString("resultados-turma-" + turmaId + ".csv")));
        String[] linhas = baixarCsv("/turmas/" + turmaId + "/resultados/csv");

        assertEquals(5, linhas.length);
        assertEquals("João,456,Lab 1,0,,,", linhas[1]);
        assertEquals("Maria,123,Lab 1,0,,,", linhas[2]);
        assertTrue(linhas[3].startsWith("João,456,Lab 2,1,"), linhas[3]);
        assertTrue(linhas[3].endsWith(",SUBMETIDA,"), linhas[3]);
        assertEquals("Maria,123,Lab 2,0,,,", linhas[4]);
    }

    @Test
    void semProfessorRetorna401() throws Exception {
        mvc.perform(get("/atividades/" + atividadeId + "/resultados/csv")).andExpect(status().isUnauthorized());
        mvc.perform(get("/turmas/" + turmaId + "/resultados/csv")).andExpect(status().isUnauthorized());
    }

    @Test
    void professorDeOutraTurmaRetorna403() throws Exception {
        mvc.perform(get("/atividades/" + atividadeId + "/resultados/csv").header("X-Professor", "Bruno"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").exists());
        mvc.perform(get("/turmas/" + turmaId + "/resultados/csv").header("X-Professor", "Bruno"))
                .andExpect(status().isForbidden());
    }

    @Test
    void estudanteNaoPodeExportar() throws Exception {
        mvc.perform(get("/atividades/" + atividadeId + "/resultados/csv").header("X-Matricula", "123"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/turmas/" + turmaId + "/resultados/csv").header("X-Matricula", "123"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void exportaAtividadeConcluida() throws Exception {
        Integer submissao = submeter(atividadeId, "456");
        concluirAvaliacao(submissao, "10.00");
        mvc.perform(patch("/atividades/" + atividadeId + "/encerrar")).andExpect(status().is2xxSuccessful());

        String[] linhas = baixarCsv("/atividades/" + atividadeId + "/resultados/csv");

        assertTrue(linhas[1].endsWith(",CONCLUIDA,10.00"), linhas[1]);
    }

    @Test
    void mantemAcentosEmUtf8() throws Exception {
        String[] linhas = baixarCsv("/atividades/" + atividadeId + "/resultados/csv");

        assertTrue(linhas[1].startsWith("João,"), linhas[1]);
    }

    @Test
    void idInvalidoRetorna400() throws Exception {
        mvc.perform(get("/atividades/abc/resultados/csv").header("X-Professor", PROFESSOR))
                .andExpect(status().isBadRequest());
    }

    @Test
    void errosSaoJsonMesmoQuandoClienteAceitaApenasCsv() throws Exception {
        mvc.perform(get("/turmas/999999/resultados/csv").header("X-Professor", PROFESSOR)
                .accept("text/csv"))
                .andExpect(status().isNotFound())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, startsWith("application/json")))
                .andExpect(jsonPath("$.mensagem").value("Turma não encontrada."));
        mvc.perform(get("/atividades/" + atividadeId + "/resultados/csv").header("X-Professor", "Bruno")
                .accept("text/csv"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").exists());
        mvc.perform(get("/atividades/" + atividadeId + "/resultados/csv").accept("text/csv"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").exists());
    }

    @Test
    void sucessoComAcceptCsv() throws Exception {
        mvc.perform(get("/atividades/" + atividadeId + "/resultados/csv").header("X-Professor", PROFESSOR)
                .accept("text/csv"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, startsWith("text/csv")));
    }

    @Test
    void nomeComFormulaEhNeutralizadoNoCsv() throws Exception {
        criarEstudanteNaTurma("666", "=HYPERLINK(1)");

        String[] linhas = baixarCsv("/atividades/" + atividadeId + "/resultados/csv");

        assertEquals("'=HYPERLINK(1),666,Lab 1,0,,,", linhas[1]);
    }

    @Test
    void recursoInexistenteRetorna404() throws Exception {
        mvc.perform(get("/atividades/999999/resultados/csv").header("X-Professor", PROFESSOR))
                .andExpect(status().isNotFound());
        mvc.perform(get("/turmas/999999/resultados/csv").header("X-Professor", PROFESSOR))
                .andExpect(status().isNotFound());
    }
}

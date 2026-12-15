package psoft.arena.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
class DesempenhoAtividadeApiTest {

    private static final String CODIGO = "public class Biblioteca { }";
    private static final String PROFESSOR = "Ana";
    private static final String OUTRO_PROFESSOR = "Bruno";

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

    private Integer criarAtividade(Integer turma, String titulo) throws Exception {
        return criarId("/atividades", "{\"problemaId\":" + problemaId + ",\"turmaId\":" + turma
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

    private Submissao submissao(Integer id) {
        return submissaoRepository.findById(id.longValue()).orElseThrow();
    }

    private void concluirAvaliacao(Integer submissaoId, String nota) {
        Submissao submissao = submissao(submissaoId);
        submissao.encaminhar();
        submissao.iniciarProcessamento();
        submissao.concluir();
        Avaliacao avaliacao = new Avaliacao(submissao);
        avaliacao.concluir(new BigDecimal(nota), "Usa State\nUsa Observer", "Bom projeto.");
        avaliacaoRepository.save(avaliacao);
    }

    private void falharAvaliacao(Integer submissaoId, String motivo) {
        Submissao submissao = submissao(submissaoId);
        submissao.encaminhar();
        submissao.iniciarProcessamento();
        submissao.falhar();
        Avaliacao avaliacao = new Avaliacao(submissao);
        avaliacao.falhar(motivo);
        avaliacaoRepository.save(avaliacao);
    }

    private void avaliacaoEmProcessamento(Integer submissaoId) {
        Submissao submissao = submissao(submissaoId);
        submissao.encaminhar();
        submissao.iniciarProcessamento();
        submissao.concluir();
        avaliacaoRepository.save(new Avaliacao(submissao));
    }

    private void encerrar(Integer atividade) throws Exception {
        mvc.perform(patch("/atividades/" + atividade + "/encerrar")).andExpect(status().isOk());
    }

    private MockHttpServletRequestBuilder comoProfessor(String url) {
        return get(url).header("X-Professor", PROFESSOR);
    }

    private String urlDesempenho() {
        return "/atividades/" + atividadeId + "/desempenho";
    }

    private String urlDesempenho(Integer atividade) {
        return "/atividades/" + atividade + "/desempenho";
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
        atividadeId = criarAtividade(turmaId, "Lab 1");
    }

    @Test
    void agregaDesempenhoDosEstudantesComNotasDisponiveis() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        Integer deJoao = submeter(atividadeId, "456");
        concluirAvaliacao(deMaria, "8.5");
        concluirAvaliacao(deJoao, "9");
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlDesempenho()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atividadeId").value(atividadeId))
                .andExpect(jsonPath("$.qtdEstudantes").value(2))
                .andExpect(jsonPath("$.qtdComSubmissoes").value(2))
                .andExpect(jsonPath("$.avaliacoesConcluidas").value(2))
                .andExpect(jsonPath("$.media").value(8.75))
                .andExpect(jsonPath("$.maiorNota").value(9))
                .andExpect(jsonPath("$.menorNota").value(8.5));
    }

    @Test
    void atividadeConcluidaSemSubmissoesRetornaZerosENotasNulas() throws Exception {
        Integer turmaVazia = criarId("/turmas", "{\"nome\":\"POO 2\",\"codigo\":\"P2\",\"periodoLetivo\":\"2026.1\","
                + "\"professorResponsavel\":\"" + PROFESSOR + "\"}");
        Integer atividadeVazia = criarAtividade(turmaVazia, "Lab vazio");
        encerrar(atividadeVazia);

        mvc.perform(comoProfessor(urlDesempenho(atividadeVazia)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atividadeId").value(atividadeVazia))
                .andExpect(jsonPath("$.qtdEstudantes").value(0))
                .andExpect(jsonPath("$.qtdComSubmissoes").value(0))
                .andExpect(jsonPath("$.avaliacoesConcluidas").value(0))
                .andExpect(jsonPath("$.media").value(nullValue()))
                .andExpect(jsonPath("$.maiorNota").value(nullValue()))
                .andExpect(jsonPath("$.menorNota").value(nullValue()));
    }

    @Test
    void atividadeSemAvaliacoesConcluidasRetornaNotasNulas() throws Exception {
        submeter(atividadeId, "123");
        submeter(atividadeId, "456");
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlDesempenho()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.qtdEstudantes").value(2))
                .andExpect(jsonPath("$.qtdComSubmissoes").value(2))
                .andExpect(jsonPath("$.avaliacoesConcluidas").value(0))
                .andExpect(jsonPath("$.media").value(nullValue()))
                .andExpect(jsonPath("$.maiorNota").value(nullValue()))
                .andExpect(jsonPath("$.menorNota").value(nullValue()));
    }

    @Test
    void atividadeAbertaRetorna409() throws Exception {
        mvc.perform(comoProfessor(urlDesempenho()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensagem")
                        .value("O desempenho só pode ser consultado para atividades concluídas."));
    }

    @Test
    void semHeaderDoProfessorRetorna401() throws Exception {
        mvc.perform(get(urlDesempenho()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Identifique o professor pelo cabeçalho X-Professor."));
    }

    @Test
    void professorDeOutraTurmaRetorna403() throws Exception {
        encerrar(atividadeId);

        mvc.perform(get(urlDesempenho()).header("X-Professor", OUTRO_PROFESSOR))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem")
                        .value("O professor só pode consultar dados das turmas pelas quais é responsável."));
    }

    @Test
    void atividadeInexistenteRetorna404() throws Exception {
        mvc.perform(comoProfessor("/atividades/999999/desempenho"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("Atividade não encontrada."));
    }

    @Test
    void consideraSomenteAUltimaVersaoDeCadaEstudante() throws Exception {
        Integer primeiraVersao = submeter(atividadeId, "123");
        Integer segundaVersao = submeter(atividadeId, "123");
        concluirAvaliacao(primeiraVersao, "3");
        concluirAvaliacao(segundaVersao, "9");
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlDesempenho()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.qtdEstudantes").value(2))
                .andExpect(jsonPath("$.qtdComSubmissoes").value(1))
                .andExpect(jsonPath("$.avaliacoesConcluidas").value(1))
                .andExpect(jsonPath("$.media").value(9.0))
                .andExpect(jsonPath("$.maiorNota").value(9))
                .andExpect(jsonPath("$.menorNota").value(9));
    }

    @Test
    void avaliacaoComFalhaEhExcluidaDasNotas() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        falharAvaliacao(deMaria, "O modelo respondeu com erro HTTP 500.");
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlDesempenho()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.qtdEstudantes").value(2))
                .andExpect(jsonPath("$.qtdComSubmissoes").value(1))
                .andExpect(jsonPath("$.avaliacoesConcluidas").value(0))
                .andExpect(jsonPath("$.media").value(nullValue()))
                .andExpect(jsonPath("$.maiorNota").value(nullValue()))
                .andExpect(jsonPath("$.menorNota").value(nullValue()));
    }

    @Test
    void estudanteSemSubmissaoContaEmQtdEstudantesMasNaoEmQtdComSubmissoes() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        concluirAvaliacao(deMaria, "7.5");
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlDesempenho()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.qtdEstudantes").value(2))
                .andExpect(jsonPath("$.qtdComSubmissoes").value(1))
                .andExpect(jsonPath("$.avaliacoesConcluidas").value(1))
                .andExpect(jsonPath("$.media").value(7.5))
                .andExpect(jsonPath("$.maiorNota").value(7.5))
                .andExpect(jsonPath("$.menorNota").value(7.5));
    }

    @Test
    void avaliacaoAindaEmProcessamentoNaoEntraNasNotasNoNivelApi() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        avaliacaoEmProcessamento(deMaria);
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlDesempenho()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.qtdEstudantes").value(2))
                .andExpect(jsonPath("$.qtdComSubmissoes").value(1))
                .andExpect(jsonPath("$.avaliacoesConcluidas").value(0))
                .andExpect(jsonPath("$.media").value(nullValue()))
                .andExpect(jsonPath("$.maiorNota").value(nullValue()))
                .andExpect(jsonPath("$.menorNota").value(nullValue()));
    }

    @Test
    void limitesZeroEDezMantemMaiorDezEMenorZeroComEscalaDeDuasCasas() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        Integer deJoao = submeter(atividadeId, "456");
        concluirAvaliacao(deMaria, "10");
        concluirAvaliacao(deJoao, "0");
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlDesempenho()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avaliacoesConcluidas").value(2))
                .andExpect(jsonPath("$.media").value(5.0))
                .andExpect(jsonPath("$.maiorNota").value(10.0))
                .andExpect(jsonPath("$.menorNota").value(0.0))
                .andExpect(content().string(containsString("\"maiorNota\":10.00")))
                .andExpect(content().string(containsString("\"menorNota\":0.00")));
    }

    @Test
    void notaUnicaMantemMediaMaiorEMenorIguais() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        concluirAvaliacao(deMaria, "8.5");
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlDesempenho()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avaliacoesConcluidas").value(1))
                .andExpect(jsonPath("$.media").value(8.5))
                .andExpect(jsonPath("$.maiorNota").value(8.5))
                .andExpect(jsonPath("$.menorNota").value(8.5));
    }

    @Test
    void submissaoDeEstudanteRemovidoDaTurmaEhIgnoradaNoAgregado() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        Integer deJoao = submeter(atividadeId, "456");
        concluirAvaliacao(deMaria, "7");
        concluirAvaliacao(deJoao, "10");
        mvc.perform(delete("/turmas/" + turmaId + "/estudantes/456"))
                .andExpect(status().isNoContent());
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlDesempenho()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.qtdEstudantes").value(1))
                .andExpect(jsonPath("$.qtdComSubmissoes").value(1))
                .andExpect(jsonPath("$.avaliacoesConcluidas").value(1))
                .andExpect(jsonPath("$.media").value(7.0))
                .andExpect(jsonPath("$.maiorNota").value(7.0))
                .andExpect(jsonPath("$.menorNota").value(7.0));
    }
}

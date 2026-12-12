package psoft.arena.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;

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
class RankingApiTest {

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

    private MockHttpServletRequestBuilder comoProfessor(String url) {
        return get(url).header("X-Professor", PROFESSOR);
    }

    private MockHttpServletRequestBuilder comoEstudante(String url) {
        return get(url).header("X-Matricula", "123");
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
    void rankingDaAtividadePosicionaEstudantesPorNota() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        Integer deJoao = submeter(atividadeId, "456");
        concluirAvaliacao(deMaria, "8.50");
        concluirAvaliacao(deJoao, "9.01");

        mvc.perform(comoProfessor("/atividades/" + atividadeId + "/ranking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atividadeId").value(atividadeId))
                .andExpect(jsonPath("$.entradas[0].posicao").value(1))
                .andExpect(jsonPath("$.entradas[0].matricula").value("456"))
                .andExpect(jsonPath("$.entradas[0].pontuacao").value(9.01))
                .andExpect(jsonPath("$.entradas[1].posicao").value(2))
                .andExpect(jsonPath("$.entradas[1].matricula").value("123"))
                .andExpect(jsonPath("$.entradas[1].pontuacao").value(8.50));
    }

    @Test
    void estudanteSemNotaTemPontuacaoZero() throws Exception {
        submeter(atividadeId, "123");

        mvc.perform(comoProfessor("/atividades/" + atividadeId + "/ranking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entradas", Matchers.hasSize(2)))
                .andExpect(jsonPath("$.entradas[*].matricula", Matchers.contains("456", "123")))
                .andExpect(jsonPath("$.entradas[*].pontuacao", Matchers.contains(0.0, 0.0)));
    }

    @Test
    void rankingDaTurmaUsaMediaDasNotasDasAtividades() throws Exception {
        Integer deMariaLab1 = submeter(atividadeId, "123");
        Integer deJoaoLab1 = submeter(atividadeId, "456");
        Integer atividade2Id = criarAtividade(turmaId, "Lab 2");
        Integer deMariaLab2 = submeter(atividade2Id, "123");
        concluirAvaliacao(deMariaLab1, "8.00");
        concluirAvaliacao(deJoaoLab1, "9.00");
        concluirAvaliacao(deMariaLab2, "7.00");

        mvc.perform(comoProfessor("/turmas/" + turmaId + "/ranking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turmaId").value(turmaId))
                .andExpect(jsonPath("$.turmaNome").value("POO"))
                .andExpect(jsonPath("$.entradas", Matchers.hasSize(2)))
                .andExpect(jsonPath("$.entradas[0].matricula").value("456"))
                .andExpect(jsonPath("$.entradas[0].pontuacao").value(9.0))
                .andExpect(jsonPath("$.entradas[1].matricula").value("123"))
                .andExpect(jsonPath("$.entradas[1].pontuacao").value(7.5));
    }

    @Test
    void estudanteConsultaRankingDaAtividadeDaSuaTurma() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        concluirAvaliacao(deMaria, "8.00");

        mvc.perform(comoEstudante("/estudantes/123/atividades/" + atividadeId + "/ranking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atividadeId").value(atividadeId))
                .andExpect(jsonPath("$.entradas[0].matricula").value("123"))
                .andExpect(jsonPath("$.entradas[0].pontuacao").value(8.0));
    }

    @Test
    void estudanteConsultaRankingDaSuaTurma() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        concluirAvaliacao(deMaria, "8.00");

        mvc.perform(comoEstudante("/estudantes/123/turmas/" + turmaId + "/ranking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turmaId").value(turmaId))
                .andExpect(jsonPath("$.entradas[0].matricula").value("123"))
                .andExpect(jsonPath("$.entradas[0].pontuacao").value(8.0));
    }

    @Test
    void estudanteNaoPodeConsultarTurmaDaQualNaoParticipa() throws Exception {
        mvc.perform(json(post("/estudantes"),
                "{\"nome\":\"Outro\",\"matricula\":\"777\",\"email\":\"777@email.com\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/estudantes/777/turmas/" + turmaId + "/ranking").header("X-Matricula", "777"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").value("O estudante não participa desta turma."));
    }

    @Test
    void semHeaderDoProfessorRetorna401() throws Exception {
        mvc.perform(get("/atividades/" + atividadeId + "/ranking"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/turmas/" + turmaId + "/ranking"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void professorDeOutraTurmaRetorna403() throws Exception {
        mvc.perform(get("/atividades/" + atividadeId + "/ranking").header("X-Professor", OUTRO_PROFESSOR))
                .andExpect(status().isForbidden());
        mvc.perform(get("/turmas/" + turmaId + "/ranking").header("X-Professor", OUTRO_PROFESSOR))
                .andExpect(status().isForbidden());
    }

    @Test
    void atividadeInexistenteRetorna404() throws Exception {
        mvc.perform(comoProfessor("/atividades/999999/ranking"))
                .andExpect(status().isNotFound());
        mvc.perform(comoProfessor("/turmas/999999/ranking"))
                .andExpect(status().isNotFound());
    }

    @Test
    void empatesCompartilhamPosicao() throws Exception {
        criarEstudanteNaTurma("789", "Pedro");
        Integer deMaria = submeter(atividadeId, "123");
        Integer deJoao = submeter(atividadeId, "456");
        Integer dePedro = submeter(atividadeId, "789");
        concluirAvaliacao(deMaria, "8.00");
        concluirAvaliacao(deJoao, "8.00");
        concluirAvaliacao(dePedro, "7.00");

        mvc.perform(comoProfessor("/atividades/" + atividadeId + "/ranking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entradas[0].posicao").value(1))
                .andExpect(jsonPath("$.entradas[1].posicao").value(1))
                .andExpect(jsonPath("$.entradas[2].posicao").value(3));
    }
}

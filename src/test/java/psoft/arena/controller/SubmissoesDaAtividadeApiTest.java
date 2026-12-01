package psoft.arena.controller;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class SubmissoesDaAtividadeApiTest {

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

    private String urlSubmissoes() {
        return "/atividades/" + atividadeId + "/submissoes";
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

    // Listagem

    @Test
    void professorListaAsSubmissoesComEstudanteDataVersaoEStatus() throws Exception {
        submeter(atividadeId, "123");
        submeter(atividadeId, "123");
        submeter(atividadeId, "456");

        mvc.perform(comoProfessor(urlSubmissoes()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].matricula", containsInAnyOrder("123", "123", "456")))
                .andExpect(jsonPath("$[*].estudanteNome", containsInAnyOrder("Maria", "Maria", "João")))
                .andExpect(jsonPath("$[*].versao", containsInAnyOrder(1, 2, 1)))
                .andExpect(jsonPath("$[*].status", containsInAnyOrder("SUBMETIDA", "SUBMETIDA", "SUBMETIDA")))
                .andExpect(jsonPath("$[0].dataHora").value(notNullValue()))
                .andExpect(jsonPath("$[0].nota").doesNotExist());
    }

    @Test
    void notaApareceQuandoAAvaliacaoFoiConcluida() throws Exception {
        Integer avaliada = submeter(atividadeId, "123");
        concluirAvaliacao(avaliada, "8.5");

        mvc.perform(comoProfessor(urlSubmissoes()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("CONCLUIDA"))
                .andExpect(jsonPath("$[0].nota").value(8.5));
    }

    @Test
    void atividadeSemSubmissoesRetornaListaVazia() throws Exception {
        mvc.perform(comoProfessor(urlSubmissoes()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void naoListaSubmissoesDeOutraAtividade() throws Exception {
        Integer outraAtividade = criarAtividade("Lab 2");
        submeter(outraAtividade, "123");
        submeter(atividadeId, "456");

        mvc.perform(comoProfessor(urlSubmissoes()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].matricula").value("456"));
    }

    // Filtro por status

    @Test
    void filtraAsSubmissoesPorStatus() throws Exception {
        Integer emFila = submeter(atividadeId, "123");
        submeter(atividadeId, "456");
        submissao(emFila).encaminhar();

        mvc.perform(comoProfessor(urlSubmissoes() + "?status=EM_FILA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].matricula").value("123"))
                .andExpect(jsonPath("$[0].status").value("EM_FILA"));
        mvc.perform(comoProfessor(urlSubmissoes() + "?status=SUBMETIDA"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].matricula").value("456"));
    }

    @Test
    void filtroSemCorrespondenciaRetornaListaVazia() throws Exception {
        submeter(atividadeId, "123");

        mvc.perform(comoProfessor(urlSubmissoes() + "?status=FALHA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void statusInvalidoNoFiltroRetorna400() throws Exception {
        mvc.perform(comoProfessor(urlSubmissoes() + "?status=QUALQUER"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Valor inválido para o parâmetro 'status'."));
    }

    // Detalhe e resultado

    @Test
    void detalheTrazCodigoHistoricoEResultadoQuandoDisponivel() throws Exception {
        Integer id = submeter(atividadeId, "123");
        concluirAvaliacao(id, "9");

        mvc.perform(comoProfessor(urlSubmissoes() + "/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matricula").value("123"))
                .andExpect(jsonPath("$.estudanteNome").value("Maria"))
                .andExpect(jsonPath("$.codigoFonte").value(CODIGO))
                .andExpect(jsonPath("$.status").value("CONCLUIDA"))
                .andExpect(jsonPath("$.historico", hasSize(4)))
                .andExpect(jsonPath("$.nota").value(9))
                .andExpect(jsonPath("$.avaliacao.nota").value(9))
                .andExpect(jsonPath("$.avaliacao.justificativa").value("Bom projeto."))
                .andExpect(jsonPath("$.avaliacao.evidencias", hasSize(2)));
    }

    @Test
    void detalheSemResultadoEnquantoAAvaliacaoNaoFoiConcluida() throws Exception {
        Integer id = submeter(atividadeId, "123");

        mvc.perform(comoProfessor(urlSubmissoes() + "/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMETIDA"))
                .andExpect(jsonPath("$.nota").doesNotExist())
                .andExpect(jsonPath("$.avaliacao").doesNotExist());
    }

    @Test
    void detalheDeSubmissaoDeOutraAtividadeRetorna404() throws Exception {
        Integer outraAtividade = criarAtividade("Lab 2");
        Integer id = submeter(outraAtividade, "123");

        mvc.perform(comoProfessor(urlSubmissoes() + "/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("Submissão não encontrada."));
    }

    @Test
    void detalheDeSubmissaoInexistenteRetorna404() throws Exception {
        mvc.perform(comoProfessor(urlSubmissoes() + "/999999"))
                .andExpect(status().isNotFound());
    }

    // Controle de acesso

    @Test
    void semIdentificarOProfessorRetorna401() throws Exception {
        Integer id = submeter(atividadeId, "123");

        mvc.perform(get(urlSubmissoes()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Identifique o professor pelo cabeçalho X-Professor."));
        mvc.perform(get(urlSubmissoes() + "/" + id))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void professorDeOutraTurmaRecebe403() throws Exception {
        Integer id = submeter(atividadeId, "123");

        mvc.perform(get(urlSubmissoes()).header("X-Professor", "Bruno"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem")
                        .value("O professor só pode consultar submissões das turmas pelas quais é responsável."));
        mvc.perform(get(urlSubmissoes() + "/" + id).header("X-Professor", "Bruno"))
                .andExpect(status().isForbidden());
    }

    @Test
    void atividadeInexistenteRetorna404() throws Exception {
        mvc.perform(comoProfessor("/atividades/999999/submissoes"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("Atividade não encontrada."));
    }
}

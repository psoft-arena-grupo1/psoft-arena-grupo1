package psoft.arena.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
class DesempenhoPorEstudanteApiTest {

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

    private String urlEstudantes() {
        return "/atividades/" + atividadeId + "/desempenho/estudantes";
    }

    private String urlEstudantes(Integer atividade) {
        return "/atividades/" + atividade + "/desempenho/estudantes";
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
    void listaEstudantesComNotasEAvaliacaoDetalhada() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        Integer deJoao = submeter(atividadeId, "456");
        concluirAvaliacao(deMaria, "8.5");
        concluirAvaliacao(deJoao, "9");
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlEstudantes()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].matricula").value("456"))
                .andExpect(jsonPath("$[0].estudanteNome").value("João"))
                .andExpect(jsonPath("$[0].versao").value(1))
                .andExpect(jsonPath("$[0].status").value("CONCLUIDA"))
                .andExpect(jsonPath("$[0].nota").value(9))
                .andExpect(jsonPath("$[0].avaliacao.nota").value(9))
                .andExpect(jsonPath("$[0].avaliacao.evidencias", contains("Usa State", "Usa Observer")))
                .andExpect(jsonPath("$[0].avaliacao.justificativa").value("Bom projeto."))
                .andExpect(jsonPath("$[1].matricula").value("123"))
                .andExpect(jsonPath("$[1].estudanteNome").value("Maria"))
                .andExpect(jsonPath("$[1].versao").value(1))
                .andExpect(jsonPath("$[1].status").value("CONCLUIDA"))
                .andExpect(jsonPath("$[1].nota").value(8.5))
                .andExpect(jsonPath("$[1].avaliacao.nota").value(8.5));
    }

    @Test
    void estudanteSemSubmissaoApareceNaListaComCamposNulos() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        concluirAvaliacao(deMaria, "7");
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlEstudantes()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].matricula").value("456"))
                .andExpect(jsonPath("$[0].estudanteNome").value("João"))
                .andExpect(jsonPath("$[0].versao").value(nullValue()))
                .andExpect(jsonPath("$[0].status").value(nullValue()))
                .andExpect(jsonPath("$[0].nota").value(nullValue()))
                .andExpect(jsonPath("$[0].avaliacao").value(nullValue()))
                .andExpect(jsonPath("$[1].matricula").value("123"))
                .andExpect(jsonPath("$[1].nota").value(7));
    }

    @Test
    void estudanteSemResultadoMantemStatusSubmetidaComNotaEAvaliacaoNulas() throws Exception {
        submeter(atividadeId, "123");
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlEstudantes()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].matricula").value("456"))
                .andExpect(jsonPath("$[0].versao").value(nullValue()))
                .andExpect(jsonPath("$[1].matricula").value("123"))
                .andExpect(jsonPath("$[1].versao").value(1))
                .andExpect(jsonPath("$[1].status").value("SUBMETIDA"))
                .andExpect(jsonPath("$[1].nota").value(nullValue()))
                .andExpect(jsonPath("$[1].avaliacao").value(nullValue()));
    }

    @Test
    void ultimaVersaoSobrepõeAsAnteriores() throws Exception {
        Integer primeiraVersao = submeter(atividadeId, "123");
        Integer segundaVersao = submeter(atividadeId, "123");
        concluirAvaliacao(primeiraVersao, "3");
        concluirAvaliacao(segundaVersao, "9");
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlEstudantes()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].matricula").value("123"))
                .andExpect(jsonPath("$[1].versao").value(2))
                .andExpect(jsonPath("$[1].nota").value(9))
                .andExpect(jsonPath("$[1].avaliacao.nota").value(9));
    }

    @Test
    void listaOrdenadaPeloNomeDoEstudante() throws Exception {
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlEstudantes()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].estudanteNome").value("João"))
                .andExpect(jsonPath("$[1].estudanteNome").value("Maria"));
    }

    @Test
    void semHeaderDoProfessorRetorna401() throws Exception {
        mvc.perform(get(urlEstudantes()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Identifique o professor pelo cabeçalho X-Professor."));
    }

    @Test
    void professorDeOutraTurmaRetorna403() throws Exception {
        encerrar(atividadeId);

        mvc.perform(get(urlEstudantes()).header("X-Professor", OUTRO_PROFESSOR))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem")
                        .value("O professor só pode consultar dados das turmas pelas quais é responsável."));
    }

    @Test
    void atividadeInexistenteRetorna404() throws Exception {
        mvc.perform(comoProfessor("/atividades/999999/desempenho/estudantes"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("Atividade não encontrada."));
    }

    @Test
    void atividadeAbertaRetorna409() throws Exception {
        mvc.perform(comoProfessor(urlEstudantes()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensagem")
                        .value("O desempenho só pode ser consultado para atividades concluídas."));
    }

    @Test
    void avaliacaoAindaEmProcessamentoMantemSubmissaoComNotaEAvaliacaoNulas() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        avaliacaoEmProcessamento(deMaria);
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlEstudantes()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].matricula").value("456"))
                .andExpect(jsonPath("$[0].avaliacao").value(nullValue()))
                .andExpect(jsonPath("$[1].matricula").value("123"))
                .andExpect(jsonPath("$[1].versao").value(1))
                .andExpect(jsonPath("$[1].status").value("CONCLUIDA"))
                .andExpect(jsonPath("$[1].nota").value(nullValue()))
                .andExpect(jsonPath("$[1].avaliacao").value(nullValue()));
    }

    @Test
    void submissaoDeEstudanteRemovidoDaTurmaNaoApareceNasLinhas() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        Integer deJoao = submeter(atividadeId, "456");
        concluirAvaliacao(deMaria, "7");
        concluirAvaliacao(deJoao, "10");
        mvc.perform(delete("/turmas/" + turmaId + "/estudantes/456"))
                .andExpect(status().isNoContent());
        encerrar(atividadeId);

        mvc.perform(comoProfessor(urlEstudantes()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].matricula").value("123"))
                .andExpect(jsonPath("$[0].estudanteNome").value("Maria"))
                .andExpect(jsonPath("$[0].nota").value(7));
    }
}

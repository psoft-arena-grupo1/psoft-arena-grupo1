package psoft.arena.controller;

import static org.hamcrest.Matchers.hasSize;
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
class DesempenhoPrecedenciaApiTest {

    private static final String CODIGO = "public class Biblioteca { }";
    private static final String PROFESSOR = "Ana";
    private static final String OUTRO_PROFESSOR = "Bruno";
    private static final int ATIVIDADE_INEXISTENTE = 999999;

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

    private void encerrar(Integer atividade) throws Exception {
        mvc.perform(patch("/atividades/" + atividade + "/encerrar")).andExpect(status().isOk());
    }

    private static String urlDesempenho(Integer atividade) {
        return "/atividades/" + atividade + "/desempenho";
    }

    private static String urlEstudantes(Integer atividade) {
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

    // Precedência 401 vence 404: cabeçalho ausente é validado antes de buscar a atividade.

    @Test
    void semHeaderVenceAtividadeInexistenteNoAgregado() throws Exception {
        mvc.perform(get(urlDesempenho(ATIVIDADE_INEXISTENTE)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Identifique o professor pelo cabeçalho X-Professor."));
    }

    @Test
    void semHeaderVenceAtividadeInexistenteNasLinhas() throws Exception {
        mvc.perform(get(urlEstudantes(ATIVIDADE_INEXISTENTE)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Identifique o professor pelo cabeçalho X-Professor."));
    }

    // Precedência 404 vence 403: atividade inexistente é 404 mesmo para professor sem vínculo.

    @Test
    void atividadeInexistenteVenceProfessorSemVinculoNoAgregado() throws Exception {
        mvc.perform(get(urlDesempenho(ATIVIDADE_INEXISTENTE)).header("X-Professor", OUTRO_PROFESSOR))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("Atividade não encontrada."));
    }

    @Test
    void atividadeInexistenteVenceProfessorSemVinculoNasLinhas() throws Exception {
        mvc.perform(get(urlEstudantes(ATIVIDADE_INEXISTENTE)).header("X-Professor", OUTRO_PROFESSOR))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("Atividade não encontrada."));
    }

    // Precedência 403 vence 409: vínculo é validado antes do status da atividade.

    @Test
    void professorSemVinculoVenceAtividadeAbertaNoAgregado() throws Exception {
        mvc.perform(get(urlDesempenho(atividadeId)).header("X-Professor", OUTRO_PROFESSOR))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem")
                        .value("O professor só pode consultar dados das turmas pelas quais é responsável."));
    }

    @Test
    void professorSemVinculoVenceAtividadeAbertaNasLinhas() throws Exception {
        mvc.perform(get(urlEstudantes(atividadeId)).header("X-Professor", OUTRO_PROFESSOR))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem")
                        .value("O professor só pode consultar dados das turmas pelas quais é responsável."));
    }

    // 409 somente com o professor responsável e a atividade ainda ABERTA.

    @Test
    void professorResponsavelEmAtividadeAbertaRecebe409NoAgregado() throws Exception {
        mvc.perform(get(urlDesempenho(atividadeId)).header("X-Professor", PROFESSOR))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensagem")
                        .value("O desempenho só pode ser consultado para atividades concluídas."));
    }

    @Test
    void professorResponsavelEmAtividadeAbertaRecebe409NasLinhas() throws Exception {
        mvc.perform(get(urlEstudantes(atividadeId)).header("X-Professor", PROFESSOR))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensagem")
                        .value("O desempenho só pode ser consultado para atividades concluídas."));
    }

    // Isolamento: submissões e notas de outra atividade não vazam para esta atividade.

    @Test
    void submissoesDeOutraAtividadeNaoVazamNoAgregado() throws Exception {
        Integer outraAtividade = criarAtividade(turmaId, "Lab 2");
        Integer deMaria = submeter(atividadeId, "123");
        Integer deJoao = submeter(atividadeId, "456");
        Integer deMariaOutra = submeter(outraAtividade, "123");
        Integer deJoaoOutra = submeter(outraAtividade, "456");
        concluirAvaliacao(deMaria, "4");
        concluirAvaliacao(deJoao, "6");
        concluirAvaliacao(deMariaOutra, "10");
        concluirAvaliacao(deJoaoOutra, "10");
        encerrar(atividadeId);
        encerrar(outraAtividade);

        mvc.perform(get(urlDesempenho(atividadeId)).header("X-Professor", PROFESSOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atividadeId").value(atividadeId))
                .andExpect(jsonPath("$.qtdEstudantes").value(2))
                .andExpect(jsonPath("$.qtdComSubmissoes").value(2))
                .andExpect(jsonPath("$.avaliacoesConcluidas").value(2))
                .andExpect(jsonPath("$.media").value(5.0))
                .andExpect(jsonPath("$.maiorNota").value(6))
                .andExpect(jsonPath("$.menorNota").value(4));
    }

    @Test
    void submissoesDeOutraAtividadeNaoVazamNasLinhas() throws Exception {
        Integer outraAtividade = criarAtividade(turmaId, "Lab 2");
        Integer deMaria = submeter(atividadeId, "123");
        Integer deJoao = submeter(atividadeId, "456");
        Integer deMariaOutra = submeter(outraAtividade, "123");
        Integer deJoaoOutra = submeter(outraAtividade, "456");
        concluirAvaliacao(deMaria, "4");
        concluirAvaliacao(deJoao, "6");
        concluirAvaliacao(deMariaOutra, "10");
        concluirAvaliacao(deJoaoOutra, "10");
        encerrar(atividadeId);
        encerrar(outraAtividade);

        mvc.perform(get(urlEstudantes(atividadeId)).header("X-Professor", PROFESSOR))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].matricula").value("456"))
                .andExpect(jsonPath("$[0].nota").value(6))
                .andExpect(jsonPath("$[1].matricula").value("123"))
                .andExpect(jsonPath("$[1].nota").value(4));
    }
}

package psoft.arena.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import psoft.arena.model.ModeloLlm;
import psoft.arena.model.ResultadoAvaliacaoModelo;
import psoft.arena.model.Submissao;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.ModeloLlmRepository;
import psoft.arena.repository.SubmissaoRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LlmApiTest {

    private static final String CHAVE_PADRAO = "segredo-padrao-123";
    private static final String CHAVE_ADICIONAL = "segredo-adicional-456";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ModeloLlmRepository modeloLlmRepository;
    @Autowired
    private SubmissaoRepository submissaoRepository;
    @Autowired
    private AvaliacaoRepository avaliacaoRepository;

    private Integer turmaId;
    private Integer problemaId;
    private Integer estrategiaId;
    private Integer llmPadraoId;
    private Integer llmAdicionalId;
    private Integer atividadeId;

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder req, String corpo) {
        return req.contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private Integer criarId(String url, String corpo) throws Exception {
        String resposta = mvc.perform(json(post(url), corpo)).andReturn().getResponse().getContentAsString();
        return JsonPath.read(resposta, "$.id");
    }

    private Integer criarLlm(String nome, String chave) throws Exception {
        return criarId("/llms",
                "{\"nome\":\"" + nome + "\",\"urlApi\":\"https://api.exemplo.com/v1\",\"chaveApi\":\"" + chave + "\"}");
    }

    private Integer criarAtividade(Integer llmPadrao) throws Exception {
        return criarId("/atividades", "{\"problemaId\":" + problemaId + ",\"turmaId\":" + turmaId
                + ",\"estrategiaId\":" + estrategiaId + ",\"llmPadraoId\":" + llmPadrao
                + ",\"titulo\":\"Lab 1\",\"descricao\":\"d\",\"prazo\":\"2999-12-31T23:59:00\"}");
    }

    private String corpoLlm(Integer llmId) {
        return "{\"llmId\":" + llmId + "}";
    }

    private void adicionarNaAtividade(Integer atividade, Integer llmId) throws Exception {
        mvc.perform(json(post("/atividades/" + atividade + "/llms"), corpoLlm(llmId)))
                .andExpect(status().isCreated());
    }

    @BeforeEach
    void setUp() throws Exception {
        turmaId = criarId("/turmas",
                "{\"nome\":\"POO\",\"codigo\":\"P1\",\"periodoLetivo\":\"2026.1\",\"professorResponsavel\":\"Ana\"}");
        problemaId = criarId("/problemas",
                "{\"titulo\":\"Biblioteca\",\"descricao\":\"d\",\"requisitosFuncionais\":\"rf\",\"requisitosDeProjeto\":\"rp\"}");
        estrategiaId = criarId("/estrategias",
                "{\"nome\":\"Smells\",\"tipo\":\"CODE_SMELLS\",\"descricao\":\"d\",\"prompt\":\"p\"}");
        llmPadraoId = criarLlm("grok-3", CHAVE_PADRAO);
        llmAdicionalId = criarLlm("gpt-4o", CHAVE_ADICIONAL);
        atividadeId = criarAtividade(llmPadraoId);
    }

    // ---------- edição do LLM ----------

    @Test
    void editarLlmAtualizaNomeEUrlSemRetornarAChave() throws Exception {
        mvc.perform(json(put("/llms/" + llmAdicionalId),
                "{\"nome\":\"gpt-5\",\"urlApi\":\"https://api.novo.com/v2\",\"chaveApi\":\"chave-nova-789\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(llmAdicionalId))
                .andExpect(jsonPath("$.nome").value("gpt-5"))
                .andExpect(jsonPath("$.urlApi").value("https://api.novo.com/v2"))
                .andExpect(content().string(not(containsString("chave-nova-789"))))
                .andExpect(content().string(not(containsString(CHAVE_ADICIONAL))));
    }

    @Test
    void editarLlmComChaveInformadaTrocaAChaveArmazenada() throws Exception {
        mvc.perform(json(put("/llms/" + llmAdicionalId),
                "{\"nome\":\"gpt-4o\",\"urlApi\":\"https://api.exemplo.com/v1\",\"chaveApi\":\"chave-nova-789\"}"))
                .andExpect(status().isOk());

        ModeloLlm salvo = modeloLlmRepository.findById(llmAdicionalId.longValue()).orElseThrow();
        assertEquals("chave-nova-789", salvo.getChaveApi());
    }

    @Test
    void editarLlmSemChaveMantemAChaveArmazenada() throws Exception {
        mvc.perform(json(put("/llms/" + llmAdicionalId),
                "{\"nome\":\"gpt-5\",\"urlApi\":\"https://api.novo.com/v2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("gpt-5"));

        ModeloLlm salvo = modeloLlmRepository.findById(llmAdicionalId.longValue()).orElseThrow();
        assertEquals(CHAVE_ADICIONAL, salvo.getChaveApi());
    }

    @Test
    void editarLlmComUrlSemHttpsRetorna400() throws Exception {
        mvc.perform(json(put("/llms/" + llmAdicionalId), "{\"nome\":\"gpt-5\",\"urlApi\":\"http://api.novo.com/v2\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("A URL da API do LLM deve usar HTTPS."));
    }

    @Test
    void editarLlmSemNomeRetorna400() throws Exception {
        mvc.perform(json(put("/llms/" + llmAdicionalId), "{\"urlApi\":\"https://api.novo.com/v2\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Nome do modelo e URL da API são obrigatórios."));
    }

    @Test
    void editarLlmInexistenteRetorna404() throws Exception {
        mvc.perform(json(put("/llms/999999"), "{\"nome\":\"gpt-5\",\"urlApi\":\"https://api.novo.com/v2\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("Modelo de LLM não encontrado."));
    }

    // ---------- remoção do LLM do cadastro ----------

    @Test
    void removerLlmNaoUtilizadoRetorna204ESaiDoCadastro() throws Exception {
        mvc.perform(delete("/llms/" + llmAdicionalId)).andExpect(status().isNoContent());

        mvc.perform(get("/llms/" + llmAdicionalId)).andExpect(status().isNotFound());
    }

    @Test
    void removerLlmUsadoComoPadraoDeAtividadeRetorna400() throws Exception {
        mvc.perform(delete("/llms/" + llmPadraoId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem")
                        .value("Modelos de LLM já utilizados em atividades ou avaliações não podem ser removidos."));

        mvc.perform(get("/llms/" + llmPadraoId)).andExpect(status().isOk());
    }

    @Test
    void removerLlmUsadoComoAdicionalDeAtividadeRetorna400() throws Exception {
        adicionarNaAtividade(atividadeId, llmAdicionalId);

        mvc.perform(delete("/llms/" + llmAdicionalId)).andExpect(status().isBadRequest());

        mvc.perform(get("/llms/" + llmAdicionalId)).andExpect(status().isOk());
    }

    @Test
    void removerLlmDepoisDeTiraloDaAtividadeRetorna204() throws Exception {
        adicionarNaAtividade(atividadeId, llmAdicionalId);
        mvc.perform(delete("/atividades/" + atividadeId + "/llms/" + llmAdicionalId))
                .andExpect(status().isNoContent());

        mvc.perform(delete("/llms/" + llmAdicionalId)).andExpect(status().isNoContent());
    }

    @Test
    void removerLlmComResultadoDeAvaliacaoNoHistoricoRetorna400() throws Exception {
        Submissao submissao = novaSubmissao();
        ModeloLlm adicional = modeloLlmRepository.findById(llmAdicionalId.longValue()).orElseThrow();
        Avaliacao avaliacao = new Avaliacao(submissao);
        avaliacao.adicionarResultado(new ResultadoAvaliacaoModelo(avaliacao, adicional, new BigDecimal("8"), "e", "j"));
        avaliacaoRepository.save(avaliacao);

        mvc.perform(delete("/llms/" + llmAdicionalId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem")
                        .value("Modelos de LLM já utilizados em atividades ou avaliações não podem ser removidos."));
    }

    @Test
    void removerLlmInexistenteRetorna404() throws Exception {
        mvc.perform(delete("/llms/999999")).andExpect(status().isNotFound());
    }

    // ---------- LLMs adicionais da atividade ----------

    @Test
    void adicionarLlmRetorna201MantendoOPadraoIdentificadoSemExporChaves() throws Exception {
        mvc.perform(json(post("/atividades/" + atividadeId + "/llms"), corpoLlm(llmAdicionalId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.llmPadrao.id").value(llmPadraoId))
                .andExpect(jsonPath("$.llmPadrao.nome").value("grok-3"))
                .andExpect(jsonPath("$.llmsAdicionais", hasSize(1)))
                .andExpect(jsonPath("$.llmsAdicionais[0].id").value(llmAdicionalId))
                .andExpect(jsonPath("$.llmsAdicionais[0].nome").value("gpt-4o"))
                .andExpect(content().string(not(containsString(CHAVE_PADRAO))))
                .andExpect(content().string(not(containsString(CHAVE_ADICIONAL))));
    }

    @Test
    void adicionarLlmJaAdicionadoRetorna400() throws Exception {
        adicionarNaAtividade(atividadeId, llmAdicionalId);

        mvc.perform(json(post("/atividades/" + atividadeId + "/llms"), corpoLlm(llmAdicionalId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("O modelo de LLM já está configurado nesta atividade."));
    }

    @Test
    void adicionarOLlmPadraoComoAdicionalRetorna400() throws Exception {
        mvc.perform(json(post("/atividades/" + atividadeId + "/llms"), corpoLlm(llmPadraoId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("O modelo de LLM já está configurado nesta atividade."));
    }

    @Test
    void adicionarLlmSemIdRetorna400() throws Exception {
        mvc.perform(json(post("/atividades/" + atividadeId + "/llms"), "{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("O modelo de LLM a ser adicionado é obrigatório."));
    }

    @Test
    void adicionarLlmNaoCadastradoRetorna404() throws Exception {
        mvc.perform(json(post("/atividades/" + atividadeId + "/llms"), corpoLlm(999999)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("Modelo de LLM não encontrado."));
    }

    @Test
    void adicionarLlmEmAtividadeInexistenteRetorna404() throws Exception {
        mvc.perform(json(post("/atividades/999999/llms"), corpoLlm(llmAdicionalId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("Atividade não encontrada."));
    }

    @Test
    void mesmoLlmPodeSerUsadoEmVariasAtividades() throws Exception {
        Integer outraAtividadeId = criarAtividade(llmPadraoId);

        adicionarNaAtividade(atividadeId, llmAdicionalId);
        adicionarNaAtividade(outraAtividadeId, llmAdicionalId);

        mvc.perform(get("/atividades/" + atividadeId)).andExpect(jsonPath("$.llmsAdicionais", hasSize(1)));
        mvc.perform(get("/atividades/" + outraAtividadeId)).andExpect(jsonPath("$.llmsAdicionais", hasSize(1)));
    }

    @Test
    void removerLlmAdicionalDaAtividadeNaoRemoveDoCadastro() throws Exception {
        adicionarNaAtividade(atividadeId, llmAdicionalId);

        mvc.perform(delete("/atividades/" + atividadeId + "/llms/" + llmAdicionalId))
                .andExpect(status().isNoContent());

        mvc.perform(get("/atividades/" + atividadeId))
                .andExpect(jsonPath("$.llmPadrao.id").value(llmPadraoId))
                .andExpect(jsonPath("$.llmsAdicionais", hasSize(0)));
        mvc.perform(get("/llms/" + llmAdicionalId)).andExpect(status().isOk());
    }

    @Test
    void removerOLlmPadraoDaAtividadeRetorna400() throws Exception {
        mvc.perform(delete("/atividades/" + atividadeId + "/llms/" + llmPadraoId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("O LLM padrão não pode ser removido da atividade."));
    }

    @Test
    void removerLlmQueNaoEstaNaAtividadeRetorna400() throws Exception {
        mvc.perform(delete("/atividades/" + atividadeId + "/llms/" + llmAdicionalId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("O modelo de LLM não é um LLM adicional desta atividade."));
    }

    @Test
    void removerLlmDeAtividadeInexistenteRetorna404() throws Exception {
        mvc.perform(delete("/atividades/999999/llms/" + llmAdicionalId)).andExpect(status().isNotFound());
    }

    private Submissao novaSubmissao() throws Exception {
        mvc.perform(json(post("/estudantes"), "{\"nome\":\"Ana\",\"matricula\":\"123\",\"email\":\"ana@email.com\"}"))
                .andExpect(status().isCreated());
        mvc.perform(json(post("/turmas/" + turmaId + "/estudantes"), "{\"matricula\":\"123\"}"))
                .andExpect(status().is2xxSuccessful());
        String resposta = mvc.perform(json(post("/atividades/" + atividadeId + "/submissoes"),
                "{\"matricula\":\"123\",\"codigoFonte\":\"public class A { }\"}")
                .header("X-Matricula", "123")).andReturn().getResponse().getContentAsString();
        Integer submissaoId = JsonPath.read(resposta, "$.id");
        return submissaoRepository.findById(submissaoId.longValue()).orElseThrow();
    }
}

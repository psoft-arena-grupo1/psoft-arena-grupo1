package psoft.arena.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
class FeedbackAvaliacaoApiTest {

    private static final String CODIGO = "public class Biblioteca { }";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private AvaliacaoRepository avaliacaoRepository;
    @Autowired
    private SubmissaoRepository submissaoRepository;

    private Integer turmaId;
    private Integer atividadeId;
    private Integer problemaId;
    private Integer estrategiaId;
    private Integer llmId;

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder req, String corpo) {
        return req.contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private Integer criarId(String url, String corpo) throws Exception {
        String resposta = mvc.perform(json(post(url), corpo)).andReturn().getResponse().getContentAsString();
        return JsonPath.read(resposta, "$.id");
    }

    private void criarEstudanteNaTurma(String matricula, Integer alvoTurmaId) throws Exception {
        mvc.perform(json(post("/estudantes"),
                "{\"nome\":\"Aluno " + matricula + "\",\"matricula\":\"" + matricula + "\",\"email\":\"" + matricula
                        + "@email.com\"}"))
                .andExpect(status().isCreated());
        mvc.perform(json(post("/turmas/" + alvoTurmaId + "/estudantes"), "{\"matricula\":\"" + matricula + "\"}"))
                .andExpect(status().is2xxSuccessful());
    }

    private Integer submeter(Integer alvoAtividadeId, String matricula) throws Exception {
        String resposta = mvc.perform(json(post("/atividades/" + alvoAtividadeId + "/submissoes"),
                "{\"matricula\":\"" + matricula + "\",\"codigoFonte\":\"" + CODIGO + "\"}")
                .header("X-Matricula", matricula)).andReturn().getResponse().getContentAsString();
        return JsonPath.read(resposta, "$.id");
    }

    private Avaliacao concluirAvaliacao(Integer submissaoId, String nota) {
        Submissao submissao = submissaoRepository.findById(submissaoId.longValue()).orElseThrow();
        Avaliacao avaliacao = new Avaliacao(submissao);
        avaliacao.concluir(new BigDecimal(nota), "evidencia 1", "justificativa clara");
        return avaliacaoRepository.save(avaliacao);
    }

    private String urlFeedbacksSubmissao(String matricula, Integer submissaoId) {
        return "/estudantes/" + matricula + "/submissoes/" + submissaoId + "/feedbacks";
    }

    @BeforeEach
    void setUp() throws Exception {
        turmaId = criarId("/turmas",
                "{\"nome\":\"POO\",\"codigo\":\"P1\",\"periodoLetivo\":\"2026.1\",\"professorResponsavel\":\"Ana\"}");
        problemaId = criarId("/problemas",
                "{\"titulo\":\"Biblioteca\",\"descricao\":\"d\",\"requisitosFuncionais\":\"rf\",\"requisitosDeProjeto\":\"rp\"}");
        estrategiaId = criarId("/estrategias",
                "{\"nome\":\"Smells\",\"tipo\":\"CODE_SMELLS\",\"descricao\":\"d\",\"prompt\":\"p\"}");
        llmId = criarId("/llms",
                "{\"nome\":\"grok-3\",\"urlApi\":\"https://api.x.ai/v1\",\"chaveApi\":\"segredo-123\"}");
        criarEstudanteNaTurma("123", turmaId);
        atividadeId = criarId("/atividades", "{\"problemaId\":" + problemaId + ",\"turmaId\":" + turmaId
                + ",\"estrategiaId\":" + estrategiaId + ",\"llmPadraoId\":" + llmId
                + ",\"titulo\":\"Lab 1\",\"descricao\":\"d\",\"prazo\":\"2999-12-31T23:59:00\"}");
    }

    @Test
    void estudanteEnviaEConsultaFeedbackSobreAvaliacaoConcluida() throws Exception {
        Integer submissaoId = submeter(atividadeId, "123");
        Avaliacao avaliacao = concluirAvaliacao(submissaoId, "8.5");

        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoId)),
                "{\"concorda\":true,\"comentario\":\"Avaliação bem fundamentada.\"}")
                .header("X-Matricula", "123"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.avaliacaoId").value(avaliacao.getId()))
                .andExpect(jsonPath("$.submissaoId").value(submissaoId))
                .andExpect(jsonPath("$.versao").value(1))
                .andExpect(jsonPath("$.atividadeId").value(atividadeId))
                .andExpect(jsonPath("$.turmaId").value(turmaId))
                .andExpect(jsonPath("$.matriculaEstudante").value("123"))
                .andExpect(jsonPath("$.notaAvaliacao").value(8.5))
                .andExpect(jsonPath("$.concorda").value(true))
                .andExpect(jsonPath("$.comentario").value("Avaliação bem fundamentada."))
                .andExpect(jsonPath("$.dataHora").isNotEmpty())
                .andExpect(jsonPath("$.chaveApi").doesNotExist())
                .andExpect(jsonPath("$.motivoFalha").doesNotExist())
                .andExpect(jsonPath("$.resultados").doesNotExist())
                .andExpect(content().string(not(containsString("segredo-123"))));

        mvc.perform(get(urlFeedbacksSubmissao("123", submissaoId)).header("X-Matricula", "123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].avaliacaoId").value(avaliacao.getId()))
                .andExpect(jsonPath("$[0].concorda").value(true))
                .andExpect(jsonPath("$[0].comentario").value("Avaliação bem fundamentada."));
    }

    @Test
    void sistemaMantemHistoricoDosFeedbacksRegistrados() throws Exception {
        Integer submissaoId = submeter(atividadeId, "123");
        concluirAvaliacao(submissaoId, "6.0");

        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoId)),
                "{\"concorda\":false,\"comentario\":\"Discordo da justificativa inicial.\"}")
                .header("X-Matricula", "123"))
                .andExpect(status().isCreated());

        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoId)),
                "{\"concorda\":true,\"comentario\":\"Revisei o código e faz sentido.\"}")
                .header("X-Matricula", "123"))
                .andExpect(status().isCreated());

        mvc.perform(get(urlFeedbacksSubmissao("123", submissaoId)).header("X-Matricula", "123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].concorda").value(false))
                .andExpect(jsonPath("$[0].comentario").value("Discordo da justificativa inicial."))
                .andExpect(jsonPath("$[1].concorda").value(true))
                .andExpect(jsonPath("$[1].comentario").value("Revisei o código e faz sentido."));

        mvc.perform(get("/estudantes/123/feedbacks").header("X-Matricula", "123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void recusaFeedbackAntesDaAvaliacaoSerConcluida() throws Exception {
        Integer submissaoId = submeter(atividadeId, "123");

        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoId)),
                "{\"concorda\":true,\"comentario\":\"Ainda sem avaliação.\"}")
                .header("X-Matricula", "123"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value(containsString("concluída")));

        Submissao submissao = submissaoRepository.findById(submissaoId.longValue()).orElseThrow();
        Avaliacao avaliacao = avaliacaoRepository.save(new Avaliacao(submissao));

        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoId)),
                "{\"concorda\":true,\"comentario\":\"Em processamento.\"}")
                .header("X-Matricula", "123"))
                .andExpect(status().isBadRequest());

        avaliacao.falhar("Erro na API");
        avaliacaoRepository.save(avaliacao);

        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoId)),
                "{\"concorda\":false,\"comentario\":\"Falhou.\"}")
                .header("X-Matricula", "123"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void recusaFeedbackComDadosObrigatoriosAusentes() throws Exception {
        Integer submissaoId = submeter(atividadeId, "123");
        concluirAvaliacao(submissaoId, "8.0");

        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoId)),
                "{\"comentario\":\"Sem concordância\"}")
                .header("X-Matricula", "123"))
                .andExpect(status().isBadRequest());

        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoId)),
                "{\"concorda\":true,\"comentario\":\"   \"}")
                .header("X-Matricula", "123"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void controleDeAcessoImpedeEstudanteSemCabecalhoOuOutroEstudante() throws Exception {
        criarEstudanteNaTurma("456", turmaId);
        Integer submissaoId = submeter(atividadeId, "123");
        concluirAvaliacao(submissaoId, "8.0");

        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoId)),
                "{\"concorda\":true,\"comentario\":\"Sem header\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/estudantes/123/feedbacks"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/estudantes/123/feedbacks").header("X-Matricula", "456"))
                .andExpect(status().isForbidden());

        mvc.perform(get(urlFeedbacksSubmissao("123", submissaoId)))
                .andExpect(status().isUnauthorized());

        mvc.perform(get(urlFeedbacksSubmissao("123", submissaoId)).header("X-Matricula", "456"))
                .andExpect(status().isForbidden());

        mvc.perform(json(post(urlFeedbacksSubmissao("456", submissaoId)),
                "{\"concorda\":false,\"comentario\":\"Submissão de outro estudante\"}")
                .header("X-Matricula", "456"))
                .andExpect(status().isNotFound());
    }

    @Test
    void professorConsultaFeedbacksDaPropriaTurmaEAtividadeENaoDeOutrasTurmas() throws Exception {
        Integer outraTurmaId = criarId("/turmas",
                "{\"nome\":\"ES\",\"codigo\":\"E1\",\"periodoLetivo\":\"2026.1\",\"professorResponsavel\":\"Bruno\"}");
        criarEstudanteNaTurma("789", outraTurmaId);
        Integer outraAtividadeId = criarId("/atividades", "{\"problemaId\":" + problemaId + ",\"turmaId\":"
                + outraTurmaId + ",\"estrategiaId\":" + estrategiaId + ",\"llmPadraoId\":" + llmId
                + ",\"titulo\":\"Lab 2\",\"descricao\":\"d\",\"prazo\":\"2999-12-31T23:59:00\"}");

        Integer submissaoAna = submeter(atividadeId, "123");
        concluirAvaliacao(submissaoAna, "9.0");
        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoAna)),
                "{\"concorda\":true,\"comentario\":\"Feedback turma Ana\"}")
                .header("X-Matricula", "123"))
                .andExpect(status().isCreated());

        Integer submissaoBruno = submeter(outraAtividadeId, "789");
        concluirAvaliacao(submissaoBruno, "5.0");
        mvc.perform(json(post(urlFeedbacksSubmissao("789", submissaoBruno)),
                "{\"concorda\":false,\"comentario\":\"Feedback turma Bruno\"}")
                .header("X-Matricula", "789"))
                .andExpect(status().isCreated());

        mvc.perform(get("/turmas/" + turmaId + "/feedbacks").header("X-Professor", "Ana"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].comentario").value("Feedback turma Ana"))
                .andExpect(jsonPath("$[0].matriculaEstudante").value("123"));

        mvc.perform(get("/atividades/" + atividadeId + "/feedbacks").header("X-Professor", "Ana"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].comentario").value("Feedback turma Ana"));

        mvc.perform(get("/turmas/" + outraTurmaId + "/feedbacks").header("X-Professor", "Ana"))
                .andExpect(status().isForbidden());

        mvc.perform(get("/atividades/" + outraAtividadeId + "/feedbacks").header("X-Professor", "Ana"))
                .andExpect(status().isForbidden());

        mvc.perform(get("/turmas/999999/feedbacks"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/atividades/999999/feedbacks"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/turmas/999999/feedbacks").header("X-Professor", "Ana"))
                .andExpect(status().isNotFound());

        mvc.perform(get("/atividades/999999/feedbacks").header("X-Professor", "Ana"))
                .andExpect(status().isNotFound());
    }

    @Test
    void historicoVazioRetornaListaVaziaNosEndpointsDeConsulta() throws Exception {
        Integer submissaoId = submeter(atividadeId, "123");

        mvc.perform(get(urlFeedbacksSubmissao("123", submissaoId)).header("X-Matricula", "123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(get("/estudantes/123/feedbacks").header("X-Matricula", "123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(get("/turmas/" + turmaId + "/feedbacks").header("X-Professor", "Ana"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(get("/atividades/" + atividadeId + "/feedbacks").header("X-Professor", "Ana"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void feedbackAposReprocessamentoEMultiplasVersoesVinculaAvaliacaoCorreta() throws Exception {
        Integer submissaoV1 = submeter(atividadeId, "123");
        Submissao s1 = submissaoRepository.findById(submissaoV1.longValue()).orElseThrow();
        Avaliacao falha = new Avaliacao(s1);
        falha.falhar("timeout");
        avaliacaoRepository.save(falha);
        Avaliacao concluidaV1 = concluirAvaliacao(submissaoV1, "7.0");

        Integer submissaoV2 = submeter(atividadeId, "123");
        Avaliacao concluidaV2 = concluirAvaliacao(submissaoV2, "9.5");

        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoV1)),
                "{\"concorda\":false,\"comentario\":\"Feedback v1\"}")
                .header("X-Matricula", "123"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.avaliacaoId").value(concluidaV1.getId()))
                .andExpect(jsonPath("$.versao").value(1));

        mvc.perform(json(post(urlFeedbacksSubmissao("123", submissaoV2)),
                "{\"concorda\":true,\"comentario\":\"Feedback v2\"}")
                .header("X-Matricula", "123"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.avaliacaoId").value(concluidaV2.getId()))
                .andExpect(jsonPath("$.versao").value(2));

        mvc.perform(get("/estudantes/123/feedbacks").header("X-Matricula", "123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].versao").value(1))
                .andExpect(jsonPath("$[0].avaliacaoId").value(concluidaV1.getId()))
                .andExpect(jsonPath("$[1].versao").value(2))
                .andExpect(jsonPath("$[1].avaliacaoId").value(concluidaV2.getId()));
    }
}

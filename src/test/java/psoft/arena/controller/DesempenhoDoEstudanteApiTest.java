package psoft.arena.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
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
class DesempenhoDoEstudanteApiTest {

    private static final String CODIGO = "public class Biblioteca { }";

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

    private Integer criarTurma(String codigo, String professor) throws Exception {
        return criarId("/turmas", "{\"nome\":\"POO\",\"codigo\":\"" + codigo + "\",\"periodoLetivo\":\"2026.1\","
                + "\"professorResponsavel\":\"" + professor + "\"}");
    }

    private Integer criarAtividade(Integer turma, String titulo) throws Exception {
        return criarId("/atividades", "{\"problemaId\":" + problemaId + ",\"turmaId\":" + turma
                + ",\"estrategiaId\":" + estrategiaId + ",\"llmPadraoId\":" + llmId
                + ",\"titulo\":\"" + titulo + "\",\"descricao\":\"d\",\"prazo\":\"2999-12-31T23:59:00\"}");
    }

    private void criarEstudante(String matricula, String nome) throws Exception {
        mvc.perform(json(post("/estudantes"),
                "{\"nome\":\"" + nome + "\",\"matricula\":\"" + matricula + "\",\"email\":\"" + matricula
                        + "@email.com\"}"))
                .andExpect(status().isCreated());
    }

    private void matricular(Integer turma, String matricula) throws Exception {
        mvc.perform(json(post("/turmas/" + turma + "/estudantes"), "{\"matricula\":\"" + matricula + "\"}"))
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

    private static String url(String matricula, Integer turma) {
        return "/estudantes/" + matricula + "/turmas/" + turma + "/desempenho";
    }

    private MockHttpServletRequestBuilder comoEstudante(String matricula, Integer turma) {
        return get(url(matricula, turma)).header("X-Matricula", matricula);
    }

    @BeforeEach
    void setUp() throws Exception {
        turmaId = criarTurma("P1", "Ana");
        problemaId = criarId("/problemas",
                "{\"titulo\":\"Biblioteca\",\"descricao\":\"d\",\"requisitosFuncionais\":\"rf\",\"requisitosDeProjeto\":\"rp\"}");
        estrategiaId = criarId("/estrategias",
                "{\"nome\":\"Smells\",\"tipo\":\"CODE_SMELLS\",\"descricao\":\"d\",\"prompt\":\"p\"}");
        llmId = criarId("/llms",
                "{\"nome\":\"grok-3\",\"urlApi\":\"https://api.x.ai/v1\",\"chaveApi\":\"segredo-123\"}");
        criarEstudante("123", "Maria");
        matricular(turmaId, "123");
        criarEstudante("456", "João");
        matricular(turmaId, "456");
        atividadeId = criarAtividade(turmaId, "Lab 1");
    }

    // Indicadores e situação em cada atividade

    @Test
    void estudanteConsultaIndicadoresESituacaoEmCadaAtividadeDaTurma() throws Exception {
        Integer lab2 = criarAtividade(turmaId, "Lab 2");
        Integer lab1Versao1 = submeter(atividadeId, "123");
        Integer lab1Versao2 = submeter(atividadeId, "123");
        Integer lab2Versao1 = submeter(lab2, "123");
        Integer deJoao = submeter(atividadeId, "456");
        concluirAvaliacao(lab1Versao1, "3");
        concluirAvaliacao(lab1Versao2, "9");
        concluirAvaliacao(lab2Versao1, "8");
        concluirAvaliacao(deJoao, "10");

        mvc.perform(comoEstudante("123", turmaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matricula").value("123"))
                .andExpect(jsonPath("$.turmaId").value(turmaId))
                .andExpect(jsonPath("$.turmaNome").value("POO"))
                .andExpect(jsonPath("$.turmaCodigo").value("P1"))
                .andExpect(jsonPath("$.periodoLetivo").value("2026.1"))
                .andExpect(jsonPath("$.quantidadeAtividades").value(2))
                .andExpect(jsonPath("$.atividadesAvaliadas").value(2))
                .andExpect(jsonPath("$.media").value(8.5))
                .andExpect(jsonPath("$.maiorNota").value(9))
                .andExpect(jsonPath("$.menorNota").value(8))
                .andExpect(jsonPath("$.atividades", hasSize(2)))
                .andExpect(jsonPath("$.atividades[0].atividadeId").value(atividadeId))
                .andExpect(jsonPath("$.atividades[0].atividadeTitulo").value("Lab 1"))
                .andExpect(jsonPath("$.atividades[0].atividadeStatus").value("ABERTA"))
                .andExpect(jsonPath("$.atividades[0].quantidadeSubmissoes").value(2))
                .andExpect(jsonPath("$.atividades[0].statusUltimaSubmissao").value("CONCLUIDA"))
                .andExpect(jsonPath("$.atividades[0].nota").value(9))
                .andExpect(jsonPath("$.atividades[1].atividadeId").value(lab2))
                .andExpect(jsonPath("$.atividades[1].atividadeTitulo").value("Lab 2"))
                .andExpect(jsonPath("$.atividades[1].quantidadeSubmissoes").value(1))
                .andExpect(jsonPath("$.atividades[1].statusUltimaSubmissao").value("CONCLUIDA"))
                .andExpect(jsonPath("$.atividades[1].nota").value(8));
    }

    @Test
    void atividadeSemSubmissaoApareceComZeroSubmissoesESemStatusNemNota() throws Exception {
        mvc.perform(comoEstudante("456", turmaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeAtividades").value(1))
                .andExpect(jsonPath("$.atividadesAvaliadas").value(0))
                .andExpect(jsonPath("$.media").value(nullValue()))
                .andExpect(jsonPath("$.maiorNota").value(nullValue()))
                .andExpect(jsonPath("$.menorNota").value(nullValue()))
                .andExpect(jsonPath("$.atividades", hasSize(1)))
                .andExpect(jsonPath("$.atividades[0].atividadeTitulo").value("Lab 1"))
                .andExpect(jsonPath("$.atividades[0].atividadeStatus").value("ABERTA"))
                .andExpect(jsonPath("$.atividades[0].quantidadeSubmissoes").value(0))
                .andExpect(jsonPath("$.atividades[0].statusUltimaSubmissao").value(nullValue()))
                .andExpect(jsonPath("$.atividades[0].nota").value(nullValue()));
    }

    @Test
    void avaliacaoAindaEmProcessamentoNaoGeraNotaNemEntraNosIndicadores() throws Exception {
        Integer deMaria = submeter(atividadeId, "123");
        avaliacaoEmProcessamento(deMaria);

        mvc.perform(comoEstudante("123", turmaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atividadesAvaliadas").value(0))
                .andExpect(jsonPath("$.media").value(nullValue()))
                .andExpect(jsonPath("$.atividades[0].quantidadeSubmissoes").value(1))
                .andExpect(jsonPath("$.atividades[0].statusUltimaSubmissao").value("CONCLUIDA"))
                .andExpect(jsonPath("$.atividades[0].nota").value(nullValue()));
    }

    @Test
    void notaEStatusSaoDaUltimaVersaoMesmoQueUmaVersaoAnteriorTenhaSidoAvaliada() throws Exception {
        Integer primeira = submeter(atividadeId, "123");
        submeter(atividadeId, "123");
        concluirAvaliacao(primeira, "3");

        mvc.perform(comoEstudante("123", turmaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atividadesAvaliadas").value(0))
                .andExpect(jsonPath("$.media").value(nullValue()))
                .andExpect(jsonPath("$.atividades[0].quantidadeSubmissoes").value(2))
                .andExpect(jsonPath("$.atividades[0].statusUltimaSubmissao").value("SUBMETIDA"))
                .andExpect(jsonPath("$.atividades[0].nota").value(nullValue()));
    }

    @Test
    void naoMisturaAtividadesNemSubmissoesDeOutraTurmaDoMesmoEstudante() throws Exception {
        Integer outraTurma = criarTurma("P2", "Bruno");
        matricular(outraTurma, "123");
        Integer outraAtividade = criarAtividade(outraTurma, "Lab Outra");
        Integer daTurma1 = submeter(atividadeId, "123");
        Integer daTurma2 = submeter(outraAtividade, "123");
        concluirAvaliacao(daTurma1, "4");
        concluirAvaliacao(daTurma2, "10");

        mvc.perform(comoEstudante("123", turmaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeAtividades").value(1))
                .andExpect(jsonPath("$.atividadesAvaliadas").value(1))
                .andExpect(jsonPath("$.media").value(4.0))
                .andExpect(jsonPath("$.atividades", hasSize(1)))
                .andExpect(jsonPath("$.atividades[0].atividadeTitulo").value("Lab 1"));
        mvc.perform(comoEstudante("123", outraTurma))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeAtividades").value(1))
                .andExpect(jsonPath("$.media").value(10.0))
                .andExpect(jsonPath("$.atividades", hasSize(1)))
                .andExpect(jsonPath("$.atividades[0].atividadeTitulo").value("Lab Outra"));
    }

    @Test
    void turmaSemAtividadesRetornaListaVaziaEIndicadoresNulos() throws Exception {
        Integer outraTurma = criarTurma("P2", "Bruno");
        matricular(outraTurma, "123");

        mvc.perform(comoEstudante("123", outraTurma))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeAtividades").value(0))
                .andExpect(jsonPath("$.atividadesAvaliadas").value(0))
                .andExpect(jsonPath("$.media").value(nullValue()))
                .andExpect(jsonPath("$.maiorNota").value(nullValue()))
                .andExpect(jsonPath("$.menorNota").value(nullValue()))
                .andExpect(jsonPath("$.atividades", hasSize(0)));
    }

    // Controle de acesso e erros

    @Test
    void estudanteSoConsultaOProprioDesempenho() throws Exception {
        mvc.perform(get(url("123", turmaId)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem")
                        .value("Identifique o estudante autenticado pelo cabeçalho X-Matricula."));
        mvc.perform(get(url("123", turmaId)).header("X-Matricula", "456"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").value("O estudante só pode acessar os próprios recursos."));
    }

    @Test
    void estudanteForaDaTurmaRecebe403() throws Exception {
        criarEstudante("789", "Pedro");

        mvc.perform(comoEstudante("789", turmaId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").value("O estudante não participa desta turma."));
    }

    @Test
    void turmaInexistenteRetorna404() throws Exception {
        mvc.perform(comoEstudante("123", 999999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("Turma não encontrada."));
    }

    @Test
    void estudanteInexistenteRetorna404() throws Exception {
        mvc.perform(comoEstudante("999", turmaId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("Estudante não encontrado."));
    }
}

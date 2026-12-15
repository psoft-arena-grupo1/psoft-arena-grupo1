package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;

import psoft.arena.model.ModeloLlm;

class ClienteLlmOpenAiTest {

    private static final String URL_COMPLETIONS = "https://api.x.ai/v1/chat/completions";
    private static final String PROMPT = "Avalie o código.";

    private MockRestServiceServer servidor;
    private ClienteLlmOpenAi cliente;
    private final ModeloLlm modelo = new ModeloLlm("grok-3", "https://api.x.ai/v1/", "chave-secreta");

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        servidor = MockRestServiceServer.bindTo(builder).build();
        ObjectMapper objectMapper = new ObjectMapper();
        cliente = new ClienteLlmOpenAi(builder, new RespostaAvaliacaoLlmParser(objectMapper), objectMapper);
    }

    private static String respostaComConteudo(String conteudo) throws Exception {
        return new ObjectMapper().writeValueAsString(
                Map.of("choices", List.of(Map.of("message", Map.of("content", conteudo)))));
    }

    private FalhaAvaliacaoException avaliarComFalha() {
        return assertThrows(FalhaAvaliacaoException.class, () -> cliente.avaliar(modelo, PROMPT));
    }

    @Test
    void enviaPromptAoModeloEConverteARespostaEmAvaliacao() throws Exception {
        servidor.expect(requestTo(URL_COMPLETIONS))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer chave-secreta"))
                .andExpect(jsonPath("$.model").value("grok-3"))
                .andExpect(jsonPath("$.temperature").value(0))
                .andExpect(jsonPath("$.messages[0].role").value("user"))
                .andExpect(jsonPath("$.messages[0].content").value(PROMPT))
                .andRespond(withSuccess(respostaComConteudo(
                        "{\"nota\": 8.5, \"evidencias\": [\"Usa State\"], \"justificativa\": \"Bom projeto.\"}"),
                        MediaType.APPLICATION_JSON));

        RespostaAvaliacaoLlm resposta = cliente.avaliar(modelo, PROMPT);

        assertEquals(new BigDecimal("8.5"), resposta.nota());
        assertEquals(List.of("Usa State"), resposta.evidencias());
        assertEquals("Bom projeto.", resposta.justificativa());
        servidor.verify();
    }

    @Test
    void erroHttpDaApiResultaEmFalha() {
        servidor.expect(requestTo(URL_COMPLETIONS)).andRespond(withServerError());

        assertEquals("O modelo grok-3 respondeu com erro HTTP 500.", avaliarComFalha().getMessage());
    }

    @Test
    void chaveInvalidaResultaEmFalhaComOCodigoHttp() {
        servidor.expect(requestTo(URL_COMPLETIONS)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertEquals("O modelo grok-3 respondeu com erro HTTP 401.", avaliarComFalha().getMessage());
    }

    @Test
    void falhaDeComunicacaoResultaEmFalha() {
        servidor.expect(requestTo(URL_COMPLETIONS)).andRespond(withException(new IOException("timeout")));

        assertEquals("Não foi possível acessar o modelo grok-3.", avaliarComFalha().getMessage());
    }

    @Test
    void respostaVaziaResultaEmFalha() {
        servidor.expect(requestTo(URL_COMPLETIONS)).andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        assertEquals("O modelo grok-3 retornou uma resposta vazia.", avaliarComFalha().getMessage());
    }

    @Test
    void respostaSemConteudoDeAvaliacaoResultaEmFalha() {
        servidor.expect(requestTo(URL_COMPLETIONS))
                .andRespond(withSuccess("{\"choices\": []}", MediaType.APPLICATION_JSON));

        assertEquals("O modelo grok-3 retornou uma resposta sem conteúdo de avaliação.",
                avaliarComFalha().getMessage());
    }

    @Test
    void respostaQueNaoEhJsonResultaEmFalha() {
        servidor.expect(requestTo(URL_COMPLETIONS)).andRespond(withSuccess("isto não é json", MediaType.TEXT_PLAIN));

        assertEquals("A resposta do modelo grok-3 não pôde ser interpretada como JSON.",
                avaliarComFalha().getMessage());
    }

    @Test
    void avaliacaoInvalidaDoModeloResultaEmFalha() throws Exception {
        servidor.expect(requestTo(URL_COMPLETIONS)).andRespond(withSuccess(respostaComConteudo(
                "{\"nota\": 15, \"evidencias\": [\"x\"], \"justificativa\": \"y\"}"), MediaType.APPLICATION_JSON));

        FalhaAvaliacaoException erro = avaliarComFalha();

        assertTrue(erro.getMessage().startsWith("Falha ao avaliar com o modelo grok-3:"));
        assertTrue(erro.getMessage().contains("entre 0 e 10"));
    }
}

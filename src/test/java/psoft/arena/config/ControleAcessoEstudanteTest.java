package psoft.arena.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.HandlerMapping;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;

class ControleAcessoEstudanteTest {

    private final ControleAcessoEstudante controle = new ControleAcessoEstudante();
    private final HttpServletResponse response = mock(HttpServletResponse.class);

    @Test
    void matriculaIgualLibera() {
        assertDoesNotThrow(() -> ControleAcessoEstudante.verificar("111", "111"));
    }

    @Test
    void matriculaDiferenteLancaAcessoNegado() {
        AcessoNegadoException erro = assertThrows(AcessoNegadoException.class,
                () -> ControleAcessoEstudante.verificar("111", "222"));

        assertEquals("O estudante só pode acessar os próprios recursos.", erro.getMessage());
    }

    @Test
    void matriculaAutenticadaNulaOuBrancaLancaNaoAutenticado() {
        assertThrows(NaoAutenticadoException.class, () -> ControleAcessoEstudante.verificar(null, "111"));
        assertThrows(NaoAutenticadoException.class, () -> ControleAcessoEstudante.verificar("   ", "111"));
    }

    @Test
    void matriculaAlvoNulaOuBrancaLancaAcessoNegado() {
        assertThrows(AcessoNegadoException.class, () -> ControleAcessoEstudante.verificar("111", null));
        assertThrows(AcessoNegadoException.class, () -> ControleAcessoEstudante.verificar("111", "   "));
    }

    @Test
    void espacosNasExtremidadesSaoIgnorados() {
        assertDoesNotThrow(() -> ControleAcessoEstudante.verificar(" 111 ", "111"));
    }

    @Test
    void preHandleSemVariavelDeRotaLiberaMesmoSemCabecalho() {
        // Rota sem {matricula}: o interceptor não verifica nada, então requisição
        // sem o cabeçalho X-Matricula (ex.: corpo sem matrícula) passa livremente.
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE)).thenReturn(null);
        when(request.getHeader(ControleAcessoEstudante.CABECALHO)).thenReturn(null);

        assertTrue(controle.preHandle(request, response, new Object()));
    }

    @Test
    void preHandleComMatriculaNaRotaSemCabecalhoLancaNaoAutenticado() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE))
                .thenReturn(Map.of("matricula", "111"));
        when(request.getHeader(ControleAcessoEstudante.CABECALHO)).thenReturn(null);

        assertThrows(NaoAutenticadoException.class,
                () -> controle.preHandle(request, response, new Object()));
    }

    @Test
    void preHandleComMatriculaNaRotaECabecalhoIgualLibera() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE))
                .thenReturn(Map.of("matricula", "111"));
        when(request.getHeader(ControleAcessoEstudante.CABECALHO)).thenReturn("111");

        assertTrue(controle.preHandle(request, response, new Object()));
    }
}

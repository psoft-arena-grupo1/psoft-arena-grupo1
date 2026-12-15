package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.model.Turma;

class AutorizacaoProfessorTest {

    private final Turma turma = new Turma("POO", "P1", "2026.1", "Prof. Silva");

    @Test
    void professorNaoInformadoLanca401() {
        for (String professor : new String[] { null, "", "   " }) {
            NaoAutenticadoException erro = assertThrows(NaoAutenticadoException.class,
                    () -> AutorizacaoProfessor.exigirIdentificado(professor));
            assertEquals("Identifique o professor pelo cabeçalho X-Professor.", erro.getMessage());
        }
    }

    @Test
    void professorInformadoPassa() {
        assertDoesNotThrow(() -> AutorizacaoProfessor.exigirIdentificado("Prof. Souza"));
    }

    @Test
    void professorDeOutraTurmaLanca403() {
        AcessoNegadoException erro = assertThrows(AcessoNegadoException.class,
                () -> AutorizacaoProfessor.exigirResponsavel(turma, "Prof. Souza"));
        assertEquals("O professor só pode consultar dados das turmas pelas quais é responsável.", erro.getMessage());
    }

    @Test
    void professorResponsavelPassaMesmoComEspacos() {
        assertDoesNotThrow(() -> AutorizacaoProfessor.exigirResponsavel(turma, "Prof. Silva"));
        assertDoesNotThrow(() -> AutorizacaoProfessor.exigirResponsavel(turma, "  Prof. Silva "));
    }
}

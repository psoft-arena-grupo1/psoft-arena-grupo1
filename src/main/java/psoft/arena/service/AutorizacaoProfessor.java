package psoft.arena.service;

import static psoft.arena.service.Validacao.vazio;

import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.model.Turma;

/**
 * Regras de acesso do professor (cabeçalho X-Professor), compartilhadas pelos services que expõem dados de turmas.
 * São dois passos separados para preservar a precedência dos erros: 401 antes de buscar o recurso (404), e só
 * depois 403.
 */
public final class AutorizacaoProfessor {

    private AutorizacaoProfessor() {
    }

    /** Lança 401 quando o professor não foi identificado. */
    public static void exigirIdentificado(String professor) {
        if (vazio(professor)) {
            throw new NaoAutenticadoException("Identifique o professor pelo cabeçalho X-Professor.");
        }
    }

    /** Lança 403 quando o professor não é o responsável pela turma. */
    public static void exigirResponsavel(Turma turma, String professor) {
        if (!turma.ehResponsavel(professor)) {
            throw new AcessoNegadoException(
                    "O professor só pode consultar dados das turmas pelas quais é responsável.");
        }
    }
}

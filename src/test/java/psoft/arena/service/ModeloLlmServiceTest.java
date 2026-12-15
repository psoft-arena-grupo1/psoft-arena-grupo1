package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import psoft.arena.dto.ModeloLlmRequest;
import psoft.arena.exception.RecursoNaoEncontradoException;
import psoft.arena.model.ModeloLlm;
import psoft.arena.repository.ModeloLlmRepository;

@ExtendWith(MockitoExtension.class)
class ModeloLlmServiceTest {

    @Mock
    private ModeloLlmRepository modeloLlmRepository;

    @InjectMocks
    private ModeloLlmService modeloLlmService;

    private static ModeloLlm modelo(String nome) {
        return new ModeloLlm(nome, "https://api.exemplo.com/v1", "chave-secreta");
    }

    @Test
    void criarPersisteERetornaOModelo() {
        when(modeloLlmRepository.save(any(ModeloLlm.class))).thenAnswer(invocacao -> invocacao.getArgument(0));

        ModeloLlm criado = modeloLlmService.criar(
                new ModeloLlmRequest("grok-3", "https://api.exemplo.com/v1", "chave-secreta"));

        assertEquals("grok-3", criado.getNome());
        assertEquals("https://api.exemplo.com/v1", criado.getUrlApi());
        assertEquals("chave-secreta", criado.getChaveApi());
        verify(modeloLlmRepository).save(criado);
    }

    @Test
    void criarSemNomeRejeitaENaoPersiste() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> modeloLlmService.criar(new ModeloLlmRequest("  ", "https://api.exemplo.com/v1", "chave")));

        assertEquals("Nome do modelo, URL da API e chave de acesso são obrigatórios.", erro.getMessage());
        verify(modeloLlmRepository, never()).save(any(ModeloLlm.class));
    }

    @Test
    void criarSemChaveRejeitaENaoPersiste() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> modeloLlmService.criar(new ModeloLlmRequest("grok-3", "https://api.exemplo.com/v1", null)));

        assertEquals("Nome do modelo, URL da API e chave de acesso são obrigatórios.", erro.getMessage());
        verify(modeloLlmRepository, never()).save(any(ModeloLlm.class));
    }

    @Test
    void buscarExistenteRetornaOModelo() {
        ModeloLlm salvo = modelo("grok-3");
        when(modeloLlmRepository.findById(1L)).thenReturn(Optional.of(salvo));

        assertSame(salvo, modeloLlmService.buscar(1L));
    }

    @Test
    void buscarInexistenteLancaRecursoNaoEncontrado() {
        when(modeloLlmRepository.findById(99L)).thenReturn(Optional.empty());

        RecursoNaoEncontradoException erro = assertThrows(RecursoNaoEncontradoException.class,
                () -> modeloLlmService.buscar(99L));

        assertEquals("Modelo de LLM não encontrado.", erro.getMessage());
    }

    @Test
    void listarVaziaRetornaListaVazia() {
        when(modeloLlmRepository.findAll()).thenReturn(List.of());

        assertTrue(modeloLlmService.listar().isEmpty());
    }

    @Test
    void listarComItensRetornaTodosOsModelos() {
        ModeloLlm primeiro = modelo("grok-3");
        ModeloLlm segundo = modelo("gpt-4o");
        when(modeloLlmRepository.findAll()).thenReturn(List.of(primeiro, segundo));

        List<ModeloLlm> modelos = modeloLlmService.listar();

        assertEquals(2, modelos.size());
        assertSame(primeiro, modelos.get(0));
        assertSame(segundo, modelos.get(1));
    }
}

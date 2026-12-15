package psoft.arena.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import psoft.arena.repository.AtividadeRepository;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.ModeloLlmRepository;

@ExtendWith(MockitoExtension.class)
class ModeloLlmServiceTest {

    @Mock
    private ModeloLlmRepository modeloLlmRepository;

    @Mock
    private AtividadeRepository atividadeRepository;

    @Mock
    private AvaliacaoRepository avaliacaoRepository;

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

    // Edição (US18)

    @Test
    void atualizarAlteraNomeUrlEChave() {
        ModeloLlm salvo = modelo("grok-3");
        when(modeloLlmRepository.findById(1L)).thenReturn(Optional.of(salvo));

        ModeloLlm atualizado = modeloLlmService.atualizar(1L,
                new ModeloLlmRequest("grok-4", "https://api.novo.com/v2", "chave-nova"));

        assertSame(salvo, atualizado);
        assertEquals("grok-4", atualizado.getNome());
        assertEquals("https://api.novo.com/v2", atualizado.getUrlApi());
        assertEquals("chave-nova", atualizado.getChaveApi());
    }

    @Test
    void atualizarSemChaveMantemAChaveAtual() {
        ModeloLlm salvo = modelo("grok-3");
        when(modeloLlmRepository.findById(1L)).thenReturn(Optional.of(salvo));

        ModeloLlm atualizado = modeloLlmService.atualizar(1L,
                new ModeloLlmRequest("grok-4", "https://api.novo.com/v2", null));

        assertEquals("grok-4", atualizado.getNome());
        assertEquals("chave-secreta", atualizado.getChaveApi());
    }

    @Test
    void atualizarSemNomeRejeitaENaoBuscaOModelo() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> modeloLlmService.atualizar(1L, new ModeloLlmRequest("  ", "https://api.novo.com/v2", null)));

        assertEquals("Nome do modelo e URL da API são obrigatórios.", erro.getMessage());
        verifyNoInteractions(modeloLlmRepository);
    }

    @Test
    void atualizarSemUrlRejeitaENaoBuscaOModelo() {
        assertThrows(IllegalArgumentException.class,
                () -> modeloLlmService.atualizar(1L, new ModeloLlmRequest("grok-4", null, null)));

        verifyNoInteractions(modeloLlmRepository);
    }

    @Test
    void atualizarSemCorpoRejeita() {
        assertThrows(IllegalArgumentException.class, () -> modeloLlmService.atualizar(1L, null));
    }

    @Test
    void atualizarComUrlSemHttpsRejeitaEMantemOModelo() {
        ModeloLlm salvo = modelo("grok-3");
        when(modeloLlmRepository.findById(1L)).thenReturn(Optional.of(salvo));

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class, () -> modeloLlmService
                .atualizar(1L, new ModeloLlmRequest("grok-4", "http://api.novo.com/v2", "chave-nova")));

        assertEquals("A URL da API do LLM deve usar HTTPS.", erro.getMessage());
        assertEquals("grok-3", salvo.getNome());
        assertEquals("chave-secreta", salvo.getChaveApi());
    }

    @Test
    void atualizarInexistenteLancaRecursoNaoEncontrado() {
        when(modeloLlmRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNaoEncontradoException.class, () -> modeloLlmService.atualizar(99L,
                new ModeloLlmRequest("grok-4", "https://api.novo.com/v2", null)));
    }

    // Remoção (US18)

    @Test
    void removerModeloNaoUtilizadoRemoveDoCadastro() {
        ModeloLlm salvo = modelo("grok-3");
        when(modeloLlmRepository.findById(1L)).thenReturn(Optional.of(salvo));
        when(atividadeRepository.existsByLlmPadraoId(1L)).thenReturn(false);
        when(atividadeRepository.existsByLlmsAdicionaisId(1L)).thenReturn(false);
        when(avaliacaoRepository.existsByResultadosModeloId(1L)).thenReturn(false);

        modeloLlmService.remover(1L);

        verify(modeloLlmRepository).delete(salvo);
    }

    @Test
    void removerModeloUsadoComoLlmPadraoRejeita() {
        when(modeloLlmRepository.findById(1L)).thenReturn(Optional.of(modelo("grok-3")));
        when(atividadeRepository.existsByLlmPadraoId(1L)).thenReturn(true);

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> modeloLlmService.remover(1L));

        assertEquals("Modelos de LLM já utilizados em atividades ou avaliações não podem ser removidos.",
                erro.getMessage());
        verify(modeloLlmRepository, never()).delete(any(ModeloLlm.class));
    }

    @Test
    void removerModeloUsadoComoLlmAdicionalRejeita() {
        when(modeloLlmRepository.findById(1L)).thenReturn(Optional.of(modelo("grok-3")));
        when(atividadeRepository.existsByLlmPadraoId(1L)).thenReturn(false);
        when(atividadeRepository.existsByLlmsAdicionaisId(1L)).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> modeloLlmService.remover(1L));

        verify(modeloLlmRepository, never()).delete(any(ModeloLlm.class));
    }

    @Test
    void removerModeloComResultadosDeAvaliacaoRejeita() {
        when(modeloLlmRepository.findById(1L)).thenReturn(Optional.of(modelo("grok-3")));
        when(atividadeRepository.existsByLlmPadraoId(1L)).thenReturn(false);
        when(atividadeRepository.existsByLlmsAdicionaisId(1L)).thenReturn(false);
        when(avaliacaoRepository.existsByResultadosModeloId(1L)).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> modeloLlmService.remover(1L));

        verify(modeloLlmRepository, never()).delete(any(ModeloLlm.class));
    }

    @Test
    void removerInexistenteLancaRecursoNaoEncontrado() {
        when(modeloLlmRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNaoEncontradoException.class, () -> modeloLlmService.remover(99L));

        verifyNoInteractions(atividadeRepository, avaliacaoRepository);
        verify(modeloLlmRepository, never()).delete(any(ModeloLlm.class));
    }
}

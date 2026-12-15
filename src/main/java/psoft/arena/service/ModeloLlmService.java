package psoft.arena.service;

import static psoft.arena.service.Validacao.vazio;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import psoft.arena.dto.ModeloLlmRequest;
import psoft.arena.exception.RecursoNaoEncontradoException;
import psoft.arena.model.ModeloLlm;
import psoft.arena.repository.AtividadeRepository;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.ModeloLlmRepository;

@Service
@Transactional
public class ModeloLlmService {

    private final ModeloLlmRepository modeloLlmRepository;
    private final AtividadeRepository atividadeRepository;
    private final AvaliacaoRepository avaliacaoRepository;

    public ModeloLlmService(ModeloLlmRepository modeloLlmRepository, AtividadeRepository atividadeRepository,
            AvaliacaoRepository avaliacaoRepository) {
        this.modeloLlmRepository = modeloLlmRepository;
        this.atividadeRepository = atividadeRepository;
        this.avaliacaoRepository = avaliacaoRepository;
    }

    public ModeloLlm criar(ModeloLlmRequest dados) {
        if (dados == null || vazio(dados.nome()) || vazio(dados.urlApi()) || vazio(dados.chaveApi())) {
            throw new IllegalArgumentException("Nome do modelo, URL da API e chave de acesso são obrigatórios.");
        }
        return modeloLlmRepository.save(new ModeloLlm(dados.nome(), dados.urlApi(), dados.chaveApi()));
    }

    public ModeloLlm buscar(Long id) {
        return modeloLlmRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Modelo de LLM não encontrado."));
    }

    public List<ModeloLlm> listar() {
        return modeloLlmRepository.findAll();
    }

    public ModeloLlm atualizar(Long id, ModeloLlmRequest dados) {
        if (dados == null || vazio(dados.nome()) || vazio(dados.urlApi())) {
            throw new IllegalArgumentException("Nome do modelo e URL da API são obrigatórios.");
        }
        ModeloLlm modelo = buscar(id);
        modelo.atualizar(dados.nome(), dados.urlApi(), dados.chaveApi());
        return modelo;
    }

    public void remover(Long id) {
        ModeloLlm modelo = buscar(id);
        if (emUso(id)) {
            throw new IllegalArgumentException(
                    "Modelos de LLM já utilizados em atividades ou avaliações não podem ser removidos.");
        }
        modeloLlmRepository.delete(modelo);
    }

    private boolean emUso(Long id) {
        return atividadeRepository.existsByLlmPadraoId(id)
                || atividadeRepository.existsByLlmsAdicionaisId(id)
                || avaliacaoRepository.existsByResultadosModeloId(id);
    }
}

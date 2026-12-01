package psoft.arena.service;

import static psoft.arena.service.Validacao.vazio;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import psoft.arena.dto.AcompanhamentoSubmissaoResponse;
import psoft.arena.dto.DetalheSubmissaoResponse;
import psoft.arena.dto.ResumoSubmissaoResponse;
import psoft.arena.dto.SubmissaoRequest;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.RecursoNaoEncontradoException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.Submissao;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.SubmissaoRepository;

@Service
@Transactional
public class SubmissaoService {

    private final SubmissaoRepository submissaoRepository;
    private final AtividadeService atividadeService;
    private final EstudanteService estudanteService;
    private final ApplicationEventPublisher eventos;
    private final NotificadorSubmissao notificador;
    private final AvaliacaoRepository avaliacaoRepository;

    public SubmissaoService(SubmissaoRepository submissaoRepository, AtividadeService atividadeService,
            EstudanteService estudanteService, ApplicationEventPublisher eventos,
            NotificadorSubmissao notificador, AvaliacaoRepository avaliacaoRepository) {
        this.submissaoRepository = submissaoRepository;
        this.atividadeService = atividadeService;
        this.estudanteService = estudanteService;
        this.eventos = eventos;
        this.notificador = notificador;
        this.avaliacaoRepository = avaliacaoRepository;
    }

    public Submissao submeter(Long atividadeId, SubmissaoRequest dados) {
        if (dados == null || vazio(dados.matricula())) {
            throw new IllegalArgumentException("A matrícula do estudante é obrigatória.");
        }
        Atividade atividade = atividadeService.buscar(atividadeId);
        Estudante estudante = estudanteService.buscar(dados.matricula());
        if (!atividade.visivelPara(estudante)) {
            throw new AcessoNegadoException("Somente estudantes da turma da atividade podem realizar submissões.");
        }
        int versao = (int) submissaoRepository
                .countByEstudanteMatriculaAndAtividadeId(estudante.getMatricula(), atividadeId) + 1;
        Submissao submissao = submissaoRepository
                .save(new Submissao(estudante, atividade, dados.codigoFonte(), versao));
        eventos.publishEvent(new SubmissaoCriadaEvent(submissao.getId()));
        return submissao;
    }

   @Transactional(readOnly = true)
    public List<ResumoSubmissaoResponse> listarDoEstudante(String matricula) {
        Estudante estudante = estudanteService.buscar(matricula);
        return submissaoRepository.findByEstudanteMatriculaOrderByDataHoraDesc(estudante.getMatricula())
                .stream().map(submissao -> ResumoSubmissaoResponse.de(submissao, ultimaAvaliacao(submissao)))
                .toList();
    }

    @Transactional(readOnly = true)
    public DetalheSubmissaoResponse buscarDoEstudante(String matricula, Long id) {
        Estudante estudante = estudanteService.buscar(matricula);
        Submissao submissao = submissaoRepository.findByIdAndEstudanteMatricula(id, estudante.getMatricula())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Submissão não encontrada."));
        return DetalheSubmissaoResponse.de(submissao, ultimaAvaliacao(submissao));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void encaminhar(Long id) {
        notificador.notificar(buscar(id).encaminhar());
    }

    public Submissao iniciarProcessamento(Long id) {
        Submissao submissao = buscar(id);
        notificador.notificar(submissao.iniciarProcessamento());
        return submissao;
    }

    public void concluir(Long id) {
        Submissao submissao = buscar(id);
        notificador.notificar(submissao.concluir());
        notificador.notificarResultadoDisponivel(submissao);
    }

    public AcompanhamentoSubmissaoResponse reprocessar(Long id) {
        Submissao submissao = buscar(id);
        notificador.notificar(submissao.reprocessar());
        eventos.publishEvent(new SubmissaoReprocessadaEvent(submissao.getId()));
        return AcompanhamentoSubmissaoResponse.de(submissao);
    }

    public void falhar(Long id) {
        notificador.notificar(buscar(id).falhar());
    }

    private Submissao buscar(Long id) {
        return submissaoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Submissão não encontrada."));
    }

    private Avaliacao ultimaAvaliacao(Submissao submissao) {
        return avaliacaoRepository.findBySubmissaoId(submissao.getId()).orElse(null);
    }

}
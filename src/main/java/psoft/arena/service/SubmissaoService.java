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
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.exception.RecursoNaoEncontradoException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.HistoricoSubmissao;
import psoft.arena.model.StatusSubmissao;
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
    private final AvaliacaoRepository avaliacaoRepository;

    public SubmissaoService(SubmissaoRepository submissaoRepository, AtividadeService atividadeService,
            EstudanteService estudanteService, ApplicationEventPublisher eventos,
            AvaliacaoRepository avaliacaoRepository) {
        this.submissaoRepository = submissaoRepository;
        this.atividadeService = atividadeService;
        this.estudanteService = estudanteService;
        this.eventos = eventos;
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

    @Transactional(readOnly = true)
    public List<ResumoSubmissaoResponse> listarDaAtividade(Long atividadeId, String professor,
            StatusSubmissao status) {
        verificarProfessorDaAtividade(atividadeId, professor);
        List<Submissao> submissoes = status == null
                ? submissaoRepository.findByAtividadeIdOrderByDataHoraDesc(atividadeId)
                : submissaoRepository.findByAtividadeIdAndStatusOrderByDataHoraDesc(atividadeId, status);
        return submissoes.stream()
                .map(submissao -> ResumoSubmissaoResponse.de(submissao, ultimaAvaliacao(submissao)))
                .toList();
    }

    @Transactional(readOnly = true)
    public DetalheSubmissaoResponse buscarDaAtividade(Long atividadeId, Long id, String professor) {
        verificarProfessorDaAtividade(atividadeId, professor);
        Submissao submissao = submissaoRepository.findByIdAndAtividadeId(id, atividadeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Submissão não encontrada."));
        return DetalheSubmissaoResponse.de(submissao, ultimaAvaliacao(submissao));
    }

    private void verificarProfessorDaAtividade(Long atividadeId, String professor) {
        if (vazio(professor)) {
            throw new NaoAutenticadoException("Identifique o professor pelo cabeçalho X-Professor.");
        }
        Atividade atividade = atividadeService.buscar(atividadeId);
        if (!atividade.getTurma().ehResponsavel(professor)) {
            throw new AcessoNegadoException(
                    "O professor só pode consultar submissões das turmas pelas quais é responsável.");
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void encaminhar(Long id) {
        publicarMudanca(buscar(id).encaminhar());
    }

    public Submissao iniciarProcessamento(Long id) {
        Submissao submissao = buscar(id);
        publicarMudanca(submissao.iniciarProcessamento());
        return submissao;
    }

    public void concluir(Long id) {
        Submissao submissao = buscar(id);
        publicarMudanca(submissao.concluir());
    }

    public AcompanhamentoSubmissaoResponse reprocessar(Long id) {
        Submissao submissao = buscar(id);
        publicarMudanca(submissao.reprocessar());
        eventos.publishEvent(new SubmissaoReprocessadaEvent(submissao.getId()));
        return AcompanhamentoSubmissaoResponse.de(submissao);
    }

    public void falhar(Long id) {
        publicarMudanca(buscar(id).falhar());
    }

    private void publicarMudanca(HistoricoSubmissao registro) {
        eventos.publishEvent(new StatusSubmissaoAlteradoEvent(registro));
    }

    private Submissao buscar(Long id) {
        return submissaoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Submissão não encontrada."));
    }

    private Avaliacao ultimaAvaliacao(Submissao submissao) {
        return avaliacaoRepository.findBySubmissaoId(submissao.getId()).orElse(null);
    }

}
package psoft.arena.service;

import static psoft.arena.service.Validacao.vazio;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import psoft.arena.dto.FeedbackAvaliacaoRequest;
import psoft.arena.dto.FeedbackAvaliacaoResponse;
import psoft.arena.exception.AcessoNegadoException;
import psoft.arena.exception.NaoAutenticadoException;
import psoft.arena.exception.RecursoNaoEncontradoException;
import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.FeedbackAvaliacao;
import psoft.arena.model.Submissao;
import psoft.arena.model.Turma;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.FeedbackAvaliacaoRepository;
import psoft.arena.repository.SubmissaoRepository;

@Service
@Transactional
public class FeedbackAvaliacaoService {

    private final FeedbackAvaliacaoRepository feedbackRepository;
    private final EstudanteService estudanteService;
    private final SubmissaoRepository submissaoRepository;
    private final AvaliacaoRepository avaliacaoRepository;
    private final TurmaService turmaService;
    private final AtividadeService atividadeService;

    public FeedbackAvaliacaoService(FeedbackAvaliacaoRepository feedbackRepository, EstudanteService estudanteService,
            SubmissaoRepository submissaoRepository, AvaliacaoRepository avaliacaoRepository, TurmaService turmaService,
            AtividadeService atividadeService) {
        this.feedbackRepository = feedbackRepository;
        this.estudanteService = estudanteService;
        this.submissaoRepository = submissaoRepository;
        this.avaliacaoRepository = avaliacaoRepository;
        this.turmaService = turmaService;
        this.atividadeService = atividadeService;
    }

    public FeedbackAvaliacaoResponse enviar(String matricula, Long submissaoId, FeedbackAvaliacaoRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Os dados do feedback são obrigatórios.");
        }
        Estudante estudante = estudanteService.buscar(matricula);
        Submissao submissao = buscarSubmissaoDoEstudante(estudante, submissaoId);
        Avaliacao avaliacao = avaliacaoRepository.findBySubmissaoId(submissao.getId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Só é possível enviar feedback após a avaliação ser concluída."));
        FeedbackAvaliacao feedback = new FeedbackAvaliacao(avaliacao, req.concorda(), req.comentario());
        return FeedbackAvaliacaoResponse.de(feedbackRepository.save(feedback));
    }

    @Transactional(readOnly = true)
    public List<FeedbackAvaliacaoResponse> listarDaSubmissaoDoEstudante(String matricula, Long submissaoId) {
        Estudante estudante = estudanteService.buscar(matricula);
        Submissao submissao = buscarSubmissaoDoEstudante(estudante, submissaoId);
        return mapear(feedbackRepository.findByAvaliacaoSubmissaoIdOrderByDataHoraAscIdAsc(submissao.getId()));
    }

    @Transactional(readOnly = true)
    public List<FeedbackAvaliacaoResponse> listarDoEstudante(String matricula) {
        Estudante estudante = estudanteService.buscar(matricula);
        return mapear(feedbackRepository
                .findByAvaliacaoSubmissaoEstudanteMatriculaOrderByDataHoraAscIdAsc(estudante.getMatricula()));
    }

    @Transactional(readOnly = true)
    public List<FeedbackAvaliacaoResponse> listarDaTurma(Long turmaId, String professor) {
        exigirProfessorInformado(professor);
        Turma turma = turmaService.buscar(turmaId);
        exigirProfessorResponsavel(turma, professor);
        return mapear(feedbackRepository.findByAvaliacaoSubmissaoAtividadeTurmaIdOrderByDataHoraAscIdAsc(turma.getId()));
    }

    @Transactional(readOnly = true)
    public List<FeedbackAvaliacaoResponse> listarDaAtividade(Long atividadeId, String professor) {
        exigirProfessorInformado(professor);
        Atividade atividade = atividadeService.buscar(atividadeId);
        exigirProfessorResponsavel(atividade.getTurma(), professor);
        return mapear(
                feedbackRepository.findByAvaliacaoSubmissaoAtividadeIdOrderByDataHoraAscIdAsc(atividade.getId()));
    }

    private Submissao buscarSubmissaoDoEstudante(Estudante estudante, Long submissaoId) {
        return submissaoRepository.findByIdAndEstudanteMatricula(submissaoId, estudante.getMatricula())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Submissão não encontrada."));
    }

    private void exigirProfessorInformado(String professor) {
        if (vazio(professor)) {
            throw new NaoAutenticadoException("Identifique o professor pelo cabeçalho X-Professor.");
        }
    }

    private void exigirProfessorResponsavel(Turma turma, String professor) {
        if (!turma.ehResponsavel(professor)) {
            throw new AcessoNegadoException(
                    "O professor só pode consultar feedbacks das turmas pelas quais é responsável.");
        }
    }

    private static List<FeedbackAvaliacaoResponse> mapear(List<FeedbackAvaliacao> feedbacks) {
        return feedbacks.stream().map(FeedbackAvaliacaoResponse::de).toList();
    }
}

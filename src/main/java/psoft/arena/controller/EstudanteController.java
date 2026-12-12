package psoft.arena.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import psoft.arena.dto.AtividadeEstudanteResponse;
import psoft.arena.dto.DetalheSubmissaoResponse;
import psoft.arena.dto.DesempenhoTurmaEstudanteResponse;
import psoft.arena.dto.RankingAtividadeResponse;
import psoft.arena.dto.RankingTurmaResponse;
import psoft.arena.dto.ResumoSubmissaoResponse;
import psoft.arena.dto.EstudanteRequest;
import psoft.arena.dto.EstudanteUpdateRequest;
import psoft.arena.model.Estudante;
import psoft.arena.service.AtividadeService;
import psoft.arena.service.DesempenhoService;
import psoft.arena.service.EstudanteService;
import psoft.arena.service.RankingService;
import psoft.arena.service.SubmissaoService;

@RestController
@RequestMapping("/estudantes")
@Tag(name = "Estudantes", description = "US02 - Cadastro de estudantes")
public class EstudanteController {

    private final EstudanteService estudanteService;
    private final AtividadeService atividadeService;
    private final SubmissaoService submissaoService;
    private final DesempenhoService desempenhoService;
    private final RankingService rankingService;

    public EstudanteController(EstudanteService estudanteService, AtividadeService atividadeService,
        SubmissaoService submissaoService, DesempenhoService desempenhoService, RankingService rankingService) {
        this.estudanteService = estudanteService;
        this.atividadeService = atividadeService;
        this.submissaoService = submissaoService;
        this.desempenhoService = desempenhoService;
        this.rankingService = rankingService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cadastra um estudante (matrícula única)")
    public Estudante criar(@RequestBody EstudanteRequest dados) {
        return estudanteService.criar(dados);
    }

    @GetMapping
    @Operation(summary = "Lista os estudantes, opcionalmente filtrando por trecho do nome")
    public List<Estudante> listar(@RequestParam(required = false) String nome) {
        return nome == null ? estudanteService.listar() : estudanteService.buscarPorNome(nome);
    }

    @GetMapping("/{matricula}")
    @Operation(summary = "Consulta um estudante pela matrícula")
    public Estudante buscar(@PathVariable String matricula) {
        return estudanteService.buscar(matricula);
    }

    @PutMapping("/{matricula}")
    @Operation(summary = "Edita nome e e-mail de um estudante")
    public Estudante atualizar(@PathVariable String matricula, @RequestBody EstudanteUpdateRequest dados) {
        return estudanteService.atualizar(matricula, dados);
    }

    @GetMapping("/{matricula}/atividades")
    @Operation(summary = "US07 - Lista as atividades das turmas das quais o estudante participa")
    public List<AtividadeEstudanteResponse> listarAtividades(@PathVariable String matricula) {
        return atividadeService.listarDoEstudante(matricula);
    }

    @GetMapping("/{matricula}/atividades/{id}")
    @Operation(summary = "US07 - Consulta uma atividade de uma turma da qual o estudante participa")
    public AtividadeEstudanteResponse buscarAtividade(@PathVariable String matricula, @PathVariable Long id) {
        return atividadeService.buscarDoEstudante(matricula, id);
    }

    @GetMapping("/{matricula}/submissoes")
    @Operation(summary = "US13 - Histórico de submissões do estudante, da mais recente para a mais antiga, com atividade, turma, data e hora, versão, status e nota")
    public List<ResumoSubmissaoResponse> listarSubmissoes(@PathVariable String matricula) {
        return submissaoService.listarDoEstudante(matricula);
    }

    @GetMapping("/{matricula}/submissoes/{id}")
    @Operation(summary = "US13 - Detalhes de uma submissão do estudante: código-fonte, histórico de estados e avaliação")
    public DetalheSubmissaoResponse buscarSubmissao(@PathVariable String matricula, @PathVariable Long id) {
        return submissaoService.buscarDoEstudante(matricula, id);
    }

    @GetMapping("/{matricula}/turmas/{turmaId}/desempenho")
    @Operation(summary = "US16 - Estudante consulta o próprio desempenho em uma turma: situação em cada atividade e indicadores gerais")
    public DesempenhoTurmaEstudanteResponse desempenhoNaTurma(@PathVariable String matricula,
            @PathVariable Long turmaId) {
        return desempenhoService.desempenhoDoEstudanteNaTurma(matricula, turmaId);
    }

    @GetMapping("/{matricula}/atividades/{atividadeId}/ranking")
    @Operation(summary = "US17 - Estudante consulta o ranking de uma atividade da turma da qual participa")
    public RankingAtividadeResponse rankingDaAtividade(@PathVariable String matricula,
            @PathVariable Long atividadeId) {
        return rankingService.rankingDaAtividadeDoEstudante(matricula, atividadeId);
    }

    @GetMapping("/{matricula}/turmas/{turmaId}/ranking")
    @Operation(summary = "US17 - Estudante consulta o ranking de uma turma da qual participa")
    public RankingTurmaResponse rankingDaTurma(@PathVariable String matricula, @PathVariable Long turmaId) {
        return rankingService.rankingDaTurmaDoEstudante(matricula, turmaId);
    }
}

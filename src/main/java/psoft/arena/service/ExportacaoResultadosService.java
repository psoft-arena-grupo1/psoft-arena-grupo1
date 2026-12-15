package psoft.arena.service;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import psoft.arena.model.Atividade;
import psoft.arena.model.Avaliacao;
import psoft.arena.model.Estudante;
import psoft.arena.model.Submissao;
import psoft.arena.model.Turma;
import psoft.arena.repository.AvaliacaoRepository;
import psoft.arena.repository.SubmissaoRepository;

/**
 * US20 - Gera o CSV com os resultados dos estudantes de uma atividade ou de todas as atividades de uma turma.
 * Cada linha corresponde a um estudante da turma em uma atividade, incluindo quem não enviou submissão.
 */
@Service
@Transactional(readOnly = true)
public class ExportacaoResultadosService {

    static final String SEPARADOR = ",";
    static final String CABECALHO = String.join(SEPARADOR, "estudante", "matricula", "atividade",
            "quantidade_submissoes", "ultima_submissao", "status", "nota");
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Comparator<Estudante> POR_NOME_E_MATRICULA = Comparator
            .comparing(Estudante::getNome, Comparator.nullsLast(String::compareTo))
            .thenComparing(Estudante::getMatricula);

    private final SubmissaoRepository submissaoRepository;
    private final AvaliacaoRepository avaliacaoRepository;
    private final AtividadeService atividadeService;
    private final TurmaService turmaService;

    public ExportacaoResultadosService(SubmissaoRepository submissaoRepository,
            AvaliacaoRepository avaliacaoRepository, AtividadeService atividadeService, TurmaService turmaService) {
        this.submissaoRepository = submissaoRepository;
        this.avaliacaoRepository = avaliacaoRepository;
        this.atividadeService = atividadeService;
        this.turmaService = turmaService;
    }

    public String exportarAtividade(Long atividadeId, String professor) {
        AutorizacaoProfessor.exigirIdentificado(professor);
        Atividade atividade = atividadeService.buscar(atividadeId);
        AutorizacaoProfessor.exigirResponsavel(atividade.getTurma(), professor);
        return gerarCsv(atividade.getTurma(), List.of(atividade));
    }

    public String exportarTurma(Long turmaId, String professor) {
        AutorizacaoProfessor.exigirIdentificado(professor);
        Turma turma = turmaService.buscar(turmaId);
        AutorizacaoProfessor.exigirResponsavel(turma, professor);
        return gerarCsv(turma, atividadeService.listarDaTurma(turmaId));
    }

    private String gerarCsv(Turma turma, List<Atividade> atividades) {
        List<Estudante> estudantes = turma.getEstudantes().stream().sorted(POR_NOME_E_MATRICULA).toList();
        StringBuilder csv = new StringBuilder(CABECALHO).append("\r\n");
        for (Atividade atividade : atividades) {
            Map<String, List<Submissao>> porEstudante = submissaoRepository
                    .findByAtividadeIdOrderByDataHoraDesc(atividade.getId()).stream()
                    .collect(Collectors.groupingBy(submissao -> submissao.getEstudante().getMatricula()));
            for (Estudante estudante : estudantes) {
                List<Submissao> submissoes = porEstudante.getOrDefault(estudante.getMatricula(), List.of());
                csv.append(linha(estudante, atividade, submissoes)).append("\r\n");
            }
        }
        return csv.toString();
    }

    private String linha(Estudante estudante, Atividade atividade, List<Submissao> submissoes) {
        Submissao ultima = Submissao.ultimaVersao(submissoes).orElse(null);
        String dataHora = ultima == null ? "" : ultima.getDataHora().format(FORMATO_DATA);
        String status = ultima == null ? "" : ultima.getStatus().name();
        String nota = ultima == null ? "" : avaliacaoRepository.findBySubmissaoId(ultima.getId())
                .map(Avaliacao::notaDisponivel)
                .map(BigDecimal::toPlainString)
                .orElse("");
        return String.join(SEPARADOR, campo(estudante.getNome()), campo(estudante.getMatricula()),
                campo(atividade.getTitulo()), String.valueOf(submissoes.size()), dataHora, status, nota);
    }

    /**
     * Escapa o campo conforme a RFC 4180: envolve em aspas quando contém separador, aspas ou quebra de linha.
     * Textos que começam com caracteres de fórmula (=, +, -, @, tab, CR) recebem um apóstrofo na frente para que
     * planilhas não os executem como fórmula (CSV injection), já que nomes e títulos são informados por usuários.
     */
    static String campo(String valor) {
        if (valor == null) {
            return "";
        }
        if (!valor.isEmpty() && "=+-@\t\r".indexOf(valor.charAt(0)) >= 0) {
            valor = "'" + valor;
        }
        if (valor.contains(SEPARADOR) || valor.contains("\"") || valor.contains("\n") || valor.contains("\r")) {
            return "\"" + valor.replace("\"", "\"\"") + "\"";
        }
        return valor;
    }
}

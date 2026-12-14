package psoft.arena.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Entity
public class FeedbackAvaliacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(nullable = false)
    private Avaliacao avaliacao;

    @Column(nullable = false)
    private boolean concorda;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String comentario;

    @Column(nullable = false)
    private LocalDateTime dataHora;

    protected FeedbackAvaliacao() {
    }

    public FeedbackAvaliacao(Avaliacao avaliacao, Boolean concorda, String comentario) {
        if (avaliacao == null) {
            throw new IllegalArgumentException("A avaliação do feedback é obrigatória.");
        }
        if (!avaliacao.resultadoDisponivel()) {
            throw new IllegalArgumentException("Só é possível enviar feedback após a avaliação ser concluída.");
        }
        if (concorda == null) {
            throw new IllegalArgumentException("A indicação de concordância ou discordância é obrigatória.");
        }
        if (comentario == null || comentario.isBlank()) {
            throw new IllegalArgumentException("O comentário do feedback é obrigatório.");
        }
        this.avaliacao = avaliacao;
        this.concorda = concorda;
        this.comentario = comentario.strip();
        this.dataHora = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Avaliacao getAvaliacao() {
        return avaliacao;
    }

    public boolean isConcorda() {
        return concorda;
    }

    public String getComentario() {
        return comentario;
    }

    public LocalDateTime getDataHora() {
        return dataHora;
    }

    @Override
    public String toString() {
        return "Feedback " + id + " - avaliação: " + (avaliacao == null ? null : avaliacao.getId()) + " - concorda: "
                + concorda;
    }
}

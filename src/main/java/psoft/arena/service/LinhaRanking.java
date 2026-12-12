package psoft.arena.service;

import java.math.BigDecimal;
import java.util.List;

import psoft.arena.model.Estudante;

public record LinhaRanking(Estudante estudante, List<BigDecimal> notas) {
}

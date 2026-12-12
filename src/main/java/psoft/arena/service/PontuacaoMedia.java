package psoft.arena.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

@Component
public class PontuacaoMedia implements EstrategiaPontuacao {

    @Override
    public BigDecimal calcular(LinhaRanking linha) {
        if (linha.notas().isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal soma = linha.notas().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return soma.divide(BigDecimal.valueOf(linha.notas().size()), 2, RoundingMode.HALF_UP);
    }
}

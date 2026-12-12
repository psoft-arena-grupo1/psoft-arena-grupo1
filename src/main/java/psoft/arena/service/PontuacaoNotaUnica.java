package psoft.arena.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

@Component
public class PontuacaoNotaUnica implements EstrategiaPontuacao {

    @Override
    public BigDecimal calcular(LinhaRanking linha) {
        if (linha.notas().isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return linha.notas().get(0).setScale(2, RoundingMode.HALF_UP);
    }
}

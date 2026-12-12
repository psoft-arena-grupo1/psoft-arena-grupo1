package psoft.arena.service;

import java.math.BigDecimal;

public interface EstrategiaPontuacao {

    BigDecimal calcular(LinhaRanking linha);
}

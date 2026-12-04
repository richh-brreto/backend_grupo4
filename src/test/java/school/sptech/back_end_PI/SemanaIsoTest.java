package school.sptech.back_end_PI;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import school.sptech.back_end_PI.exception.BusinessRuleException;
import school.sptech.back_end_PI.services.agenda.SemanaIso;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/** A semana compõe a chave do cache: precisa ser estável e calculada no fuso de São Paulo. */
class SemanaIsoTest {

    @Test
    @DisplayName("Converte '2026-W49' para segunda a domingo da semana")
    void deveCalcularInicioEFim() {
        SemanaIso semana = SemanaIso.parse("2026-W49");

        Assertions.assertEquals(LocalDate.of(2026, 11, 30), semana.inicio());
        Assertions.assertEquals(LocalDate.of(2026, 12, 6), semana.fim());
        Assertions.assertEquals("2026-W49", semana.toString());
    }

    @Test
    @DisplayName("Texto da semana é normalizado, gerando sempre a mesma chave")
    void deveNormalizarTexto() {
        Assertions.assertEquals("2026-W01", SemanaIso.parse(" 2026-W01 ").toString());
        Assertions.assertEquals(SemanaIso.parse("2026-W49"), SemanaIso.daData(LocalDate.of(2026, 12, 2)));
    }

    @Test
    @DisplayName("Semana ISO que atravessa a virada do ano pertence ao ano ISO")
    void deveTratarViradaDeAno() {
        // 01/01/2027 é sexta: ainda está na semana 53 de 2026
        Assertions.assertEquals("2026-W53", SemanaIso.daData(LocalDate.of(2027, 1, 1)).toString());
        Assertions.assertEquals(LocalDate.of(2026, 12, 28), SemanaIso.parse("2026-W53").inicio());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "2026-49", "2026-W4", "2026W49", "26-W49", "2026-W00", "2025-W53", "2026-W54", "abc"})
    @DisplayName("Rejeita semanas mal formatadas ou inexistentes")
    void deveRejeitarSemanaInvalida(String valor) {
        Assertions.assertThrows(BusinessRuleException.class, () -> SemanaIso.parse(valor));
    }

    @Test
    @DisplayName("Rejeita semana nula")
    void deveRejeitarNulo() {
        Assertions.assertThrows(BusinessRuleException.class, () -> SemanaIso.parse(null));
    }

    @Test
    @DisplayName("Semana atual usa o fuso de São Paulo, não o do servidor")
    void deveUsarFusoDeSaoPaulo() {
        // Segunda 07/12 01:30 em UTC = domingo 06/12 22:30 em São Paulo (UTC-3)
        Clock relogioUtc = Clock.fixed(Instant.parse("2026-12-07T01:30:00Z"), ZoneOffset.UTC);

        Assertions.assertEquals("2026-W49", SemanaIso.atual(relogioUtc).toString());
    }

    @Test
    @DisplayName("Semana atual vira na segunda 00:00 de São Paulo")
    void deveVirarSemanaNaMeiaNoiteDeSaoPaulo() {
        Clock segundaMeiaNoite = Clock.fixed(Instant.parse("2026-12-07T03:00:00Z"), ZoneOffset.UTC);

        Assertions.assertEquals("2026-W50", SemanaIso.atual(segundaMeiaNoite).toString());
    }
}

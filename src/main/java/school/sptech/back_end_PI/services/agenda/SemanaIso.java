package school.sptech.back_end_PI.services.agenda;

import school.sptech.back_end_PI.exception.BusinessRuleException;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.IsoFields;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Semana no padrão ISO-8601 (ex.: "2026-W49"): começa na segunda e termina no domingo.
 * O texto dela compõe a chave do cache da agenda semanal.
 */
public record SemanaIso(int ano, int numero) {

    // Fuso fixo: "semana atual" é a de São Paulo, independente do fuso do servidor
    public static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private static final Pattern FORMATO = Pattern.compile("^(\\d{4})-W(\\d{2})$");
    private static final String MENSAGEM_INVALIDA = "Semana inválida: use o formato AAAA-Wss (ex.: 2026-W49).";

    public SemanaIso {
        // Alguns anos ISO têm 53 semanas, outros 52
        long ultimaSemana = LocalDate.of(ano, 1, 4).range(IsoFields.WEEK_OF_WEEK_BASED_YEAR).getMaximum();
        if (numero < 1 || numero > ultimaSemana) {
            throw new BusinessRuleException(MENSAGEM_INVALIDA);
        }
    }

    public static SemanaIso parse(String valor) {
        if (valor == null) {
            throw new BusinessRuleException(MENSAGEM_INVALIDA);
        }
        Matcher matcher = FORMATO.matcher(valor.trim());
        if (!matcher.matches()) {
            throw new BusinessRuleException(MENSAGEM_INVALIDA);
        }
        return new SemanaIso(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));
    }

    public static SemanaIso daData(LocalDate data) {
        return new SemanaIso(data.get(IsoFields.WEEK_BASED_YEAR), data.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    }

    // Ignora o fuso do relógio recebido: o dia é sempre o de São Paulo
    public static SemanaIso atual(Clock clock) {
        return daData(LocalDate.now(clock.withZone(FUSO)));
    }

    public LocalDate inicio() {
        return LocalDate.of(ano, 1, 4)
                .with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, numero)
                .with(DayOfWeek.MONDAY);
    }

    public LocalDate fim() {
        return inicio().plusDays(6);
    }

    @Override
    public String toString() {
        return String.format("%04d-W%02d", ano, numero);
    }
}

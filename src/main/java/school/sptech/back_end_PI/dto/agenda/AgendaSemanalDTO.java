package school.sptech.back_end_PI.dto.agenda;

import school.sptech.back_end_PI.dto.aula.AulaResponse;
import school.sptech.back_end_PI.services.agenda.SemanaIso;

import java.time.LocalDate;
import java.util.List;

/**
 * Agenda de uma semana ISO. É o valor guardado no Redis, por isso é um record
 * imutável que carrega só DTOs (nada de entidade JPA).
 */
public record AgendaSemanalDTO(
        String semana,
        LocalDate inicio,
        LocalDate fim,
        List<AulaResponse> aulas
) {

    public AgendaSemanalDTO {
        aulas = aulas == null ? List.of() : List.copyOf(aulas);
    }

    public static AgendaSemanalDTO vazia(SemanaIso semana) {
        return new AgendaSemanalDTO(semana.toString(), semana.inicio(), semana.fim(), List.of());
    }
}

package school.sptech.back_end_PI.services.agenda;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import school.sptech.back_end_PI.config.CacheConfig;
import school.sptech.back_end_PI.dto.agenda.AgendaSemanalDTO;
import school.sptech.back_end_PI.dto.aula.AulaResponse;
import school.sptech.back_end_PI.services.AulaService;

import java.time.LocalDate;
import java.util.List;

@Service
public class AgendaSemanalService {

    private final AulaService aulaService;

    public AgendaSemanalService(AulaService aulaService) {
        this.aulaService = aulaService;
    }

    // Chave: "<escopo>:<semana>", ex.: "PROFESSOR:3:2026-W49". A semana sempre chega
    // resolvida pelo controller, então a mesma consulta cai sempre na mesma entrada.
    @Cacheable(cacheNames = CacheConfig.AGENDA_SEMANAL, key = "#escopo.chave() + ':' + #semana.toString()")
    public AgendaSemanalDTO buscarAgenda(EscopoAgenda escopo, SemanaIso semana) {
        LocalDate inicio = semana.inicio();
        LocalDate fim = semana.fim();

        List<AulaResponse> aulas = switch (escopo.tipo()) {
            case TODAS -> aulaService.listarAulasPorPeriodo(inicio, fim);
            case PROFESSOR -> aulaService.listarAulasDoProfessorPorPeriodo(escopo.id(), inicio, fim);
            case ALUNO -> aulaService.listarAulasDoAlunoPorPeriodo(escopo.id(), inicio, fim);
        };

        return new AgendaSemanalDTO(semana.toString(), inicio, fim, aulas);
    }
}

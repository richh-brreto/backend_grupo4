package school.sptech.back_end_PI.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import school.sptech.back_end_PI.dto.agenda.AgendaSemanalDTO;
import school.sptech.back_end_PI.security.AccessGuard;
import school.sptech.back_end_PI.services.agenda.AgendaSemanalService;
import school.sptech.back_end_PI.services.agenda.EscopoAgenda;
import school.sptech.back_end_PI.services.agenda.SemanaIso;

import java.time.Clock;

@RestController
@RequestMapping("/agenda")
@Tag(name = "Agenda", description = "Agenda semanal de aulas (com cache)")
public class AgendaController {

    private final AgendaSemanalService agendaSemanalService;
    private final AccessGuard accessGuard;
    private final Clock clock;

    public AgendaController(AgendaSemanalService agendaSemanalService, AccessGuard accessGuard, Clock clock) {
        this.agendaSemanalService = agendaSemanalService;
        this.accessGuard = accessGuard;
        this.clock = clock;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Agenda da semana",
            description = "Coordenador vê todas as aulas; professor e aluno veem somente as próprias. "
                    + "Sem o parâmetro 'semana', usa a semana atual no fuso America/Sao_Paulo.")
    public ResponseEntity<AgendaSemanalDTO> buscarSemana(
            @Parameter(description = "Semana ISO-8601, ex.: 2026-W49", example = "2026-W49")
            @RequestParam(required = false) String semana,
            Authentication authentication) {

        // A semana é resolvida aqui para que o service (e a chave do cache) receba sempre uma semana explícita
        SemanaIso semanaIso = (semana == null || semana.isBlank())
                ? SemanaIso.atual(clock)
                : SemanaIso.parse(semana);

        EscopoAgenda escopo = resolverEscopo(authentication);
        if (escopo == null) {
            return ResponseEntity.ok(AgendaSemanalDTO.vazia(semanaIso));
        }
        return ResponseEntity.ok(agendaSemanalService.buscarAgenda(escopo, semanaIso));
    }

    // Mesma regra de GET /aulas. A identidade vem do principal montado a partir do JWT.
    private EscopoAgenda resolverEscopo(Authentication authentication) {
        // Precisa vir antes da checagem de permissão: o aluno também tem TELA_AGENDA
        Long alunoId = accessGuard.currentAlunoId(authentication);
        if (alunoId != null) {
            return EscopoAgenda.aluno(alunoId);
        }

        if (accessGuard.podeVerAulas(authentication)) {
            return EscopoAgenda.todas();
        }

        Long professorId = accessGuard.currentProfessorId(authentication);
        return professorId != null ? EscopoAgenda.professor(professorId) : null;
    }
}

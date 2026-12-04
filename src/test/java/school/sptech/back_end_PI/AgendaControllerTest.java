package school.sptech.back_end_PI;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import school.sptech.back_end_PI.controller.AgendaController;
import school.sptech.back_end_PI.dto.agenda.AgendaSemanalDTO;
import school.sptech.back_end_PI.exception.BusinessRuleException;
import school.sptech.back_end_PI.security.AccessGuard;
import school.sptech.back_end_PI.services.agenda.AgendaSemanalService;
import school.sptech.back_end_PI.services.agenda.EscopoAgenda;
import school.sptech.back_end_PI.services.agenda.SemanaIso;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

/** O controller monta a chave do cache: semana explícita e identidade vinda do JWT. */
@ExtendWith(MockitoExtension.class)
class AgendaControllerTest {

    // Domingo 06/12/2026 23:00 em São Paulo (já é segunda em UTC)
    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-12-07T02:00:00Z"), ZoneOffset.UTC);

    @Mock
    private AgendaSemanalService agendaSemanalService;

    @Mock
    private AccessGuard accessGuard;

    @Mock
    private Authentication authentication;

    private AgendaController controller;

    @BeforeEach
    void setUp() {
        controller = new AgendaController(agendaSemanalService, accessGuard, RELOGIO);
    }

    @Test
    @DisplayName("Sem o parâmetro, resolve a semana atual de São Paulo antes de chamar o service")
    void deveResolverSemanaAtualQuandoParametroAusente() {
        Mockito.when(accessGuard.currentAlunoId(authentication)).thenReturn(7L);

        controller.buscarSemana(null, authentication);
        controller.buscarSemana("  ", authentication);

        Mockito.verify(agendaSemanalService, Mockito.times(2))
                .buscarAgenda(EscopoAgenda.aluno(7L), SemanaIso.parse("2026-W49"));
    }

    @Test
    @DisplayName("Usa a semana informada no parâmetro")
    void deveUsarSemanaInformada() {
        Mockito.when(accessGuard.currentAlunoId(authentication)).thenReturn(7L);

        controller.buscarSemana("2027-W02", authentication);

        Mockito.verify(agendaSemanalService).buscarAgenda(EscopoAgenda.aluno(7L), SemanaIso.parse("2027-W02"));
    }

    @Test
    @DisplayName("Semana inválida é rejeitada sem consultar o cache")
    void deveRejeitarSemanaInvalida() {
        Assertions.assertThrows(BusinessRuleException.class, () -> controller.buscarSemana("2026-49", authentication));
        Mockito.verifyNoInteractions(agendaSemanalService);
    }

    @Test
    @DisplayName("Aluno consulta a própria agenda, mesmo tendo TELA_AGENDA")
    void alunoDeveUsarEscopoProprio() {
        Mockito.when(accessGuard.currentAlunoId(authentication)).thenReturn(7L);

        controller.buscarSemana("2026-W49", authentication);

        Mockito.verify(agendaSemanalService).buscarAgenda(EscopoAgenda.aluno(7L), SemanaIso.parse("2026-W49"));
        Mockito.verify(accessGuard, Mockito.never()).podeVerAulas(ArgumentMatchers.any());
    }

    @Test
    @DisplayName("Coordenação usa a entrada compartilhada de todas as aulas")
    void coordenacaoDeveUsarEscopoTodas() {
        Mockito.when(accessGuard.currentAlunoId(authentication)).thenReturn(null);
        Mockito.when(accessGuard.podeVerAulas(authentication)).thenReturn(true);

        controller.buscarSemana("2026-W49", authentication);

        Mockito.verify(agendaSemanalService).buscarAgenda(EscopoAgenda.todas(), SemanaIso.parse("2026-W49"));
    }

    @Test
    @DisplayName("Professor sem TELA_AGENDA consulta só as próprias aulas")
    void professorDeveUsarEscopoProprio() {
        Mockito.when(accessGuard.currentAlunoId(authentication)).thenReturn(null);
        Mockito.when(accessGuard.currentProfessorId(authentication)).thenReturn(3L);

        controller.buscarSemana("2026-W49", authentication);

        Mockito.verify(agendaSemanalService).buscarAgenda(EscopoAgenda.professor(3L), SemanaIso.parse("2026-W49"));
    }

    @Test
    @DisplayName("Usuário sem identidade reconhecida recebe agenda vazia e nada é cacheado")
    void semIdentidadeDeveRetornarVazio() {
        Mockito.when(accessGuard.currentAlunoId(authentication)).thenReturn(null);
        Mockito.when(accessGuard.currentProfessorId(authentication)).thenReturn(null);
        AgendaSemanalDTO agenda = controller.buscarSemana("2026-W49", authentication).getBody();

        Assertions.assertNotNull(agenda);
        Assertions.assertEquals("2026-W49", agenda.semana());
        Assertions.assertTrue(agenda.aulas().isEmpty());
        Mockito.verifyNoInteractions(agendaSemanalService);
    }
}

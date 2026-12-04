package school.sptech.back_end_PI;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import school.sptech.back_end_PI.config.CacheConfig;
import school.sptech.back_end_PI.dto.agenda.AgendaSemanalDTO;
import school.sptech.back_end_PI.dto.aula.AulaResponse;
import school.sptech.back_end_PI.services.AulaService;
import school.sptech.back_end_PI.services.agenda.AgendaSemanalService;
import school.sptech.back_end_PI.services.agenda.EscopoAgenda;
import school.sptech.back_end_PI.services.agenda.SemanaIso;

import java.time.LocalDate;
import java.util.List;

/**
 * Comportamento do @Cacheable da agenda semanal com a configuração real de cache
 * (CacheConfig). Um CacheManager em memória substitui o Redis, que fica coberto
 * em AgendaSemanalCacheConfigTest.
 */
@SpringJUnitConfig(AgendaSemanalCacheTest.Config.class)
class AgendaSemanalCacheTest {

    private static final SemanaIso W49 = SemanaIso.parse("2026-W49");
    private static final SemanaIso W50 = SemanaIso.parse("2026-W50");

    @Configuration
    @Import(CacheConfig.class)
    static class Config {

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager(CacheConfig.AGENDA_SEMANAL);
        }

        @Bean
        AgendaSemanalService agendaSemanalService(AulaService aulaService) {
            return new AgendaSemanalService(aulaService);
        }
    }

    @Autowired
    private AgendaSemanalService agendaSemanalService;

    @MockitoBean
    private AulaService aulaService;

    @Autowired
    private CacheManager cacheManager;

    private Cache cache;

    @BeforeEach
    void setUp() {
        cache = cacheManager.getCache(CacheConfig.AGENDA_SEMANAL);
        cache.clear();
        Mockito.when(aulaService.listarAulasPorPeriodo(ArgumentMatchers.any(), ArgumentMatchers.any()))
                .thenAnswer(inv -> List.of(aula(100L, inv.getArgument(0))));
        Mockito.when(aulaService.listarAulasDoProfessorPorPeriodo(ArgumentMatchers.anyLong(), ArgumentMatchers.any(), ArgumentMatchers.any()))
                .thenAnswer(inv -> List.of(aula(inv.getArgument(0), inv.getArgument(1))));
        Mockito.when(aulaService.listarAulasDoAlunoPorPeriodo(ArgumentMatchers.anyLong(), ArgumentMatchers.any(), ArgumentMatchers.any()))
                .thenAnswer(inv -> List.of(aula(inv.getArgument(0), inv.getArgument(1))));
    }

    @Test
    @DisplayName("Segunda consulta da mesma semana e usuário vem do cache, sem ir ao banco")
    void deveReaproveitarCacheNaMesmaSemanaEUsuario() {
        AgendaSemanalDTO primeira = agendaSemanalService.buscarAgenda(EscopoAgenda.professor(3L), W49);
        AgendaSemanalDTO segunda = agendaSemanalService.buscarAgenda(EscopoAgenda.professor(3L), W49);

        Assertions.assertEquals(primeira, segunda);
        Mockito.verify(aulaService, Mockito.times(1))
                .listarAulasDoProfessorPorPeriodo(3L, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 6));
    }

    @Test
    @DisplayName("A chave do cache é '<escopo>:<semana>'")
    void deveGravarComChaveDeEscopoESemana() {
        AgendaSemanalDTO agenda = agendaSemanalService.buscarAgenda(EscopoAgenda.aluno(7L), W49);

        Assertions.assertEquals(agenda, cache.get("ALUNO:7:2026-W49", AgendaSemanalDTO.class));
        Assertions.assertNull(cache.get("ALUNO:7:2026-W50"));
    }

    @Test
    @DisplayName("Semanas diferentes do mesmo usuário são entradas diferentes")
    void deveSepararEntradasPorSemana() {
        AgendaSemanalDTO semana49 = agendaSemanalService.buscarAgenda(EscopoAgenda.professor(3L), W49);
        AgendaSemanalDTO semana50 = agendaSemanalService.buscarAgenda(EscopoAgenda.professor(3L), W50);

        Assertions.assertEquals("2026-W49", semana49.semana());
        Assertions.assertEquals("2026-W50", semana50.semana());
        Assertions.assertNotEquals(semana49, semana50);
        Mockito.verify(aulaService, Mockito.times(2))
                .listarAulasDoProfessorPorPeriodo(ArgumentMatchers.eq(3L), ArgumentMatchers.any(), ArgumentMatchers.any());
    }

    @Test
    @DisplayName("Um usuário nunca recebe a agenda em cache de outro")
    void deveIsolarEntradasPorUsuario() {
        AgendaSemanalDTO alunoUm = agendaSemanalService.buscarAgenda(EscopoAgenda.aluno(1L), W49);
        AgendaSemanalDTO alunoDois = agendaSemanalService.buscarAgenda(EscopoAgenda.aluno(2L), W49);

        Assertions.assertEquals(1L, alunoUm.aulas().get(0).getId());
        Assertions.assertEquals(2L, alunoDois.aulas().get(0).getId());
        Mockito.verify(aulaService, Mockito.times(2))
                .listarAulasDoAlunoPorPeriodo(ArgumentMatchers.anyLong(), ArgumentMatchers.any(), ArgumentMatchers.any());
    }

    @Test
    @DisplayName("Aluno e professor com o mesmo ID não compartilham a entrada")
    void naoDeveMisturarAlunoEProfessorComMesmoId() {
        agendaSemanalService.buscarAgenda(EscopoAgenda.aluno(5L), W49);
        agendaSemanalService.buscarAgenda(EscopoAgenda.professor(5L), W49);

        Assertions.assertNotNull(cache.get("ALUNO:5:2026-W49"));
        Assertions.assertNotNull(cache.get("PROFESSOR:5:2026-W49"));
        Mockito.verify(aulaService).listarAulasDoAlunoPorPeriodo(ArgumentMatchers.eq(5L), ArgumentMatchers.any(), ArgumentMatchers.any());
        Mockito.verify(aulaService).listarAulasDoProfessorPorPeriodo(ArgumentMatchers.eq(5L), ArgumentMatchers.any(), ArgumentMatchers.any());
    }

    @Test
    @DisplayName("A visão de todas as aulas (coordenação) é uma entrada compartilhada")
    void deveCompartilharEntradaDaVisaoGeral() {
        agendaSemanalService.buscarAgenda(EscopoAgenda.todas(), W49);
        agendaSemanalService.buscarAgenda(EscopoAgenda.todas(), W49);

        Assertions.assertNotNull(cache.get("TODAS:2026-W49"));
        Mockito.verify(aulaService, Mockito.times(1)).listarAulasPorPeriodo(ArgumentMatchers.any(), ArgumentMatchers.any());
    }

    @Test
    @DisplayName("Erro na consulta não é guardado no cache")
    void naoDeveCachearQuandoConsultaFalha() {
        Mockito.when(aulaService.listarAulasDoProfessorPorPeriodo(ArgumentMatchers.anyLong(), ArgumentMatchers.any(), ArgumentMatchers.any()))
                .thenThrow(new RuntimeException("banco fora"));

        Assertions.assertThrows(RuntimeException.class,
                () -> agendaSemanalService.buscarAgenda(EscopoAgenda.professor(3L), W49));
        Assertions.assertNull(cache.get("PROFESSOR:3:2026-W49"));
    }

    private static AulaResponse aula(Long id, LocalDate data) {
        AulaResponse aula = new AulaResponse();
        aula.setId(id);
        aula.setData(data);
        return aula;
    }
}

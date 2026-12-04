package school.sptech.back_end_PI;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import school.sptech.back_end_PI.config.CacheConfig;
import school.sptech.back_end_PI.dto.agenda.AgendaSemanalDTO;
import school.sptech.back_end_PI.dto.aula.AulaResponse;
import school.sptech.back_end_PI.services.AulaService;
import school.sptech.back_end_PI.services.agenda.AgendaSemanalService;
import school.sptech.back_end_PI.services.agenda.EscopoAgenda;
import school.sptech.back_end_PI.services.agenda.SemanaIso;

import java.util.List;

/**
 * Com o Redis fora do ar, a agenda continua respondendo direto do banco
 * (CacheErrorHandlerTolerante registrado em CacheConfig).
 */
@SpringJUnitConfig(AgendaSemanalCacheIndisponivelTest.Config.class)
class AgendaSemanalCacheIndisponivelTest {

    @Configuration
    @Import(CacheConfig.class)
    static class Config {

        @Bean
        Cache cacheForaDoAr() {
            Cache cache = Mockito.mock(Cache.class);
            QueryTimeoutException erro = new QueryTimeoutException("Redis command timed out");
            Mockito.when(cache.getName()).thenReturn(CacheConfig.AGENDA_SEMANAL);
            Mockito.when(cache.get(ArgumentMatchers.any())).thenThrow(erro);
            Mockito.doThrow(erro).when(cache).put(ArgumentMatchers.any(), ArgumentMatchers.any());
            return cache;
        }

        @Bean
        CacheManager cacheManager(Cache cacheForaDoAr) {
            CacheManager cacheManager = Mockito.mock(CacheManager.class);
            Mockito.when(cacheManager.getCache(CacheConfig.AGENDA_SEMANAL)).thenReturn(cacheForaDoAr);
            return cacheManager;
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

    @Test
    @DisplayName("Falha de leitura e escrita no Redis não quebra a consulta: vai ao banco")
    void deveConsultarBancoQuandoRedisFalha() {
        AulaResponse aula = new AulaResponse();
        aula.setId(1L);
        Mockito.when(aulaService.listarAulasDoAlunoPorPeriodo(ArgumentMatchers.eq(7L), ArgumentMatchers.any(), ArgumentMatchers.any()))
                .thenReturn(List.of(aula));

        AgendaSemanalDTO agenda = Assertions.assertDoesNotThrow(
                () -> agendaSemanalService.buscarAgenda(EscopoAgenda.aluno(7L), SemanaIso.parse("2026-W49")));

        Assertions.assertEquals(1, agenda.aulas().size());
        Mockito.verify(aulaService).listarAulasDoAlunoPorPeriodo(ArgumentMatchers.eq(7L), ArgumentMatchers.any(), ArgumentMatchers.any());
    }
}

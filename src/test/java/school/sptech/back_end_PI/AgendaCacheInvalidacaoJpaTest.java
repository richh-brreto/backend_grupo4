package school.sptech.back_end_PI;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import school.sptech.back_end_PI.config.CacheConfig;
import school.sptech.back_end_PI.entity.Aula;
import school.sptech.back_end_PI.entity.Contrato;
import school.sptech.back_end_PI.entity.StatusAula;
import school.sptech.back_end_PI.entity.Turma;
import school.sptech.back_end_PI.repository.AulaRepository;
import school.sptech.back_end_PI.repository.ContratoRepository;
import school.sptech.back_end_PI.repository.TurmaRepository;
import school.sptech.back_end_PI.services.agenda.AgendaCacheInvalidator;
import school.sptech.back_end_PI.services.agenda.AgendaCacheListener;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Hibernate real (H2 em memória) + listener JPA: qualquer escrita nas entidades da
 * agenda limpa o cache, e só depois do commit.
 */
@DataJpaTest(properties = {
        // Modo MySQL: o @SQLRestriction("ativo = 1") de Aluno/Professor compara boolean com inteiro
        "spring.datasource.url=jdbc:h2:mem:agenda-cache;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({AgendaCacheInvalidator.class, AgendaCacheListener.class, AgendaCacheInvalidacaoJpaTest.Config.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED) // cada teste controla os próprios commits
class AgendaCacheInvalidacaoJpaTest {

    private static final String CHAVE = "PROFESSOR:3:2026-W49";

    @TestConfiguration
    static class Config {

        @Bean
        Cache agendaSemanalCache() {
            return Mockito.spy(new ConcurrentMapCache(CacheConfig.AGENDA_SEMANAL));
        }

        @Bean
        CacheManager cacheManager(Cache agendaSemanalCache) {
            CacheManager cacheManager = Mockito.mock(CacheManager.class);
            Mockito.when(cacheManager.getCache(CacheConfig.AGENDA_SEMANAL)).thenReturn(agendaSemanalCache);
            return cacheManager;
        }
    }

    @Autowired
    private Cache agendaSemanalCache;

    @Autowired
    private AulaRepository aulaRepository;

    @Autowired
    private ContratoRepository contratoRepository;

    @Autowired
    private TurmaRepository turmaRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate tx;

    @BeforeEach
    void setUp() {
        tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(s -> {
            aulaRepository.deleteAll();
            contratoRepository.deleteAll();
            turmaRepository.deleteAll();
        });
        Mockito.clearInvocations(agendaSemanalCache);
        agendaSemanalCache.put(CHAVE, "agenda em cache");
    }

    @Test
    @DisplayName("Criar aula limpa o cache após o commit")
    void criarAulaDeveLimparCache() {
        tx.executeWithoutResult(s -> {
            aulaRepository.saveAndFlush(novaAula(novoContrato()));
            // Ainda dentro da transação: o cache continua intacto
            Assertions.assertNotNull(agendaSemanalCache.get(CHAVE));
        });

        Assertions.assertNull(agendaSemanalCache.get(CHAVE));
    }

    @Test
    @DisplayName("Alterar aula (ex.: presença, cancelamento) limpa o cache")
    void alterarAulaDeveLimparCache() {
        Long aulaId = salvarAulaECacheDeNovo();

        tx.executeWithoutResult(s -> {
            Aula aula = aulaRepository.findById(aulaId).orElseThrow();
            aula.setPresenca(true);
            aula.setStatus(StatusAula.CANCELADA);
        });

        Assertions.assertNull(agendaSemanalCache.get(CHAVE));
    }

    @Test
    @DisplayName("Excluir aula limpa o cache")
    void excluirAulaDeveLimparCache() {
        Long aulaId = salvarAulaECacheDeNovo();

        tx.executeWithoutResult(s -> aulaRepository.deleteById(aulaId));

        Assertions.assertNull(agendaSemanalCache.get(CHAVE));
    }

    @Test
    @DisplayName("Excluir contrato (aulas somem por ON DELETE CASCADE no MySQL) limpa o cache")
    void excluirContratoDeveLimparCache() {
        Long contratoId = tx.execute(s -> novoContrato().getId());
        agendaSemanalCache.put(CHAVE, "agenda em cache");

        tx.executeWithoutResult(s -> contratoRepository.deleteById(contratoId));

        Assertions.assertNull(agendaSemanalCache.get(CHAVE));
    }

    @Test
    @DisplayName("Alterar a turma (ex.: trocar o professor) limpa o cache")
    void alterarTurmaDeveLimparCache() {
        Long turmaId = tx.execute(s -> {
            Turma turma = new Turma();
            turma.setNome("Turma A");
            turma.setNivel("Básico");
            return turmaRepository.save(turma).getId();
        });
        agendaSemanalCache.put(CHAVE, "agenda em cache");

        tx.executeWithoutResult(s -> turmaRepository.findById(turmaId).orElseThrow().setNome("Turma B"));

        Assertions.assertNull(agendaSemanalCache.get(CHAVE));
    }

    @Test
    @DisplayName("Rollback não limpa o cache")
    void rollbackNaoDeveLimparCache() {
        tx.executeWithoutResult(s -> {
            aulaRepository.saveAndFlush(novaAula(novoContrato()));
            s.setRollbackOnly();
        });

        Assertions.assertNotNull(agendaSemanalCache.get(CHAVE));
        Mockito.verify(agendaSemanalCache, Mockito.never()).invalidate();
    }

    @Test
    @DisplayName("Gerar várias aulas na mesma transação limpa o cache uma vez só")
    void variasAulasNaMesmaTransacaoDevemLimparUmaVez() {
        tx.executeWithoutResult(s -> {
            Contrato contrato = novoContrato();
            List<Aula> aulas = new ArrayList<>();
            for (int semana = 0; semana < 10; semana++) {
                Aula aula = novaAula(contrato);
                aula.setData(aula.getData().plusWeeks(semana));
                aulas.add(aula);
            }
            aulaRepository.saveAll(aulas);
        });

        Assertions.assertNull(agendaSemanalCache.get(CHAVE));
        Mockito.verify(agendaSemanalCache, Mockito.times(1)).invalidate();
    }

    @Test
    @DisplayName("Apenas ler aulas não limpa o cache")
    void leituraNaoDeveLimparCache() {
        salvarAulaECacheDeNovo();
        Mockito.clearInvocations(agendaSemanalCache);

        tx.executeWithoutResult(s -> aulaRepository.findAll());

        Assertions.assertNotNull(agendaSemanalCache.get(CHAVE));
        Mockito.verify(agendaSemanalCache, Mockito.never()).invalidate();
    }

    private Long salvarAulaECacheDeNovo() {
        Long id = tx.execute(s -> aulaRepository.save(novaAula(novoContrato())).getId());
        agendaSemanalCache.put(CHAVE, "agenda em cache");
        return id;
    }

    private Contrato novoContrato() {
        Contrato contrato = new Contrato();
        contrato.setTipo("Individual");
        contrato.setDataInicio(LocalDate.of(2026, 11, 1));
        contrato.setDataFim(LocalDate.of(2027, 2, 1));
        return contratoRepository.save(contrato);
    }

    private static Aula novaAula(Contrato contrato) {
        Aula aula = new Aula();
        aula.setContrato(contrato);
        aula.setData(LocalDate.of(2026, 12, 1));
        aula.setHoraInicio(LocalTime.of(14, 0));
        aula.setHoraFim(LocalTime.of(15, 0));
        aula.setStatus(StatusAula.AGENDADA);
        aula.setPresenca(false);
        return aula;
    }
}

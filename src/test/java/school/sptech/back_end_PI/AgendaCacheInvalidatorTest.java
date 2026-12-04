package school.sptech.back_end_PI;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import school.sptech.back_end_PI.config.CacheConfig;
import school.sptech.back_end_PI.services.agenda.AgendaCacheInvalidator;

import java.util.List;

/** Quando e quantas vezes o cache da agenda é limpo em relação à transação. */
class AgendaCacheInvalidatorTest {

    private Cache cache;
    private AgendaCacheInvalidator invalidator;

    @BeforeEach
    void setUp() {
        cache = Mockito.mock(Cache.class);
        CacheManager cacheManager = Mockito.mock(CacheManager.class);
        Mockito.when(cacheManager.getCache(CacheConfig.AGENDA_SEMANAL)).thenReturn(cache);
        invalidator = new AgendaCacheInvalidator(cacheManager);
    }

    @AfterEach
    void limparTransacaoSimulada() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("Sem transação ativa, limpa o cache na hora")
    void deveLimparNaHoraSemTransacao() {
        invalidator.invalidar();

        Mockito.verify(cache).invalidate();
    }

    @Test
    @DisplayName("Com transação, só limpa depois do commit")
    void deveLimparSomenteAposCommit() {
        TransactionSynchronizationManager.initSynchronization();

        invalidator.invalidar();
        Mockito.verify(cache, Mockito.never()).invalidate();

        commit();
        Mockito.verify(cache).invalidate();
    }

    @Test
    @DisplayName("Várias alterações na mesma transação geram uma única limpeza")
    void deveLimparUmaVezPorTransacao() {
        TransactionSynchronizationManager.initSynchronization();

        invalidator.invalidar();
        invalidator.invalidar();
        invalidator.invalidar();
        commit();

        Assertions.assertEquals(1, TransactionSynchronizationManager.getSynchronizations().size());
        Mockito.verify(cache, Mockito.times(1)).invalidate();
    }

    @Test
    @DisplayName("Em rollback, o cache é mantido")
    void naoDeveLimparEmRollback() {
        TransactionSynchronizationManager.initSynchronization();

        invalidator.invalidar();
        TransactionSynchronizationUtils.invokeAfterCompletion(
                TransactionSynchronizationManager.getSynchronizations(), TransactionSynchronization.STATUS_ROLLED_BACK);

        Mockito.verify(cache, Mockito.never()).invalidate();
    }

    @Test
    @DisplayName("Falha do Redis ao limpar não propaga erro para quem já gravou no banco")
    void naoDevePropagarFalhaDoRedis() {
        Mockito.doThrow(new QueryTimeoutException("Redis fora")).when(cache).invalidate();

        Assertions.assertDoesNotThrow(() -> invalidator.invalidar());
    }

    private static void commit() {
        List<TransactionSynchronization> syncs = TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationUtils.invokeAfterCommit(syncs);
        TransactionSynchronizationUtils.invokeAfterCompletion(syncs, TransactionSynchronization.STATUS_COMMITTED);
    }
}

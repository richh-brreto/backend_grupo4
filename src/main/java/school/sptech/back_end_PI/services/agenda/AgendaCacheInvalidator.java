package school.sptech.back_end_PI.services.agenda;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import school.sptech.back_end_PI.config.CacheConfig;

/**
 * Limpa o cache da agenda semanal quando algo que aparece nela muda no banco.
 *
 * A limpeza acontece só DEPOIS do commit: se fosse antes, uma leitura concorrente
 * poderia buscar o dado antigo e gravá-lo de novo no cache. Em rollback, nada muda.
 *
 * Limpa o cache inteiro (e não chaves específicas) porque uma única aula aparece em
 * várias entradas: TODAS, ALUNO:x e PROFESSOR:y, na semana antiga e na nova (remarcação).
 */
@Component
public class AgendaCacheInvalidator {

    private static final Logger log = LoggerFactory.getLogger(AgendaCacheInvalidator.class);

    private final CacheManager cacheManager;

    // Instância única: a transação guarda as sincronizações em um Set, então várias
    // alterações na mesma transação (ex.: as ~50 aulas geradas por um contrato) viram uma limpeza só.
    private final TransactionSynchronization limparAposCommit = new TransactionSynchronization() {
        @Override
        public void afterCommit() {
            limparAgora();
        }
    };

    public AgendaCacheInvalidator(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    public void invalidar() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(limparAposCommit);
        } else {
            limparAgora();
        }
    }

    private void limparAgora() {
        Cache cache = cacheManager.getCache(CacheConfig.AGENDA_SEMANAL);
        if (cache == null) {
            return;
        }
        try {
            cache.invalidate();
        } catch (RuntimeException e) {
            // O commit já aconteceu: não dá para desfazer a escrita por causa do cache.
            // Nesse caso o TTL de 15 minutos é o limite do atraso.
            log.error("Falha ao invalidar o cache '{}'; entradas antigas expiram pelo TTL.",
                    CacheConfig.AGENDA_SEMANAL, e);
        }
    }
}

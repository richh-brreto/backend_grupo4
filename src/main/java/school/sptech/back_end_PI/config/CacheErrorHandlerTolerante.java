package school.sptech.back_end_PI.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;

/**
 * Trata o cache como otimização: se o Redis falhar, registra o erro e segue sem
 * cache (leitura vira "miss", escrita é descartada) em vez de devolver 500.
 */
public class CacheErrorHandlerTolerante implements CacheErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(CacheErrorHandlerTolerante.class);

    @Override
    public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
        log.warn("Falha ao ler o cache '{}' (chave {}); consultando o banco.", cache.getName(), key, exception);
    }

    @Override
    public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
        log.warn("Falha ao gravar no cache '{}' (chave {}).", cache.getName(), key, exception);
    }

    @Override
    public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
        log.warn("Falha ao remover a chave {} do cache '{}'.", key, cache.getName(), exception);
    }

    @Override
    public void handleCacheClearError(RuntimeException exception, Cache cache) {
        log.warn("Falha ao limpar o cache '{}'.", cache.getName(), exception);
    }
}

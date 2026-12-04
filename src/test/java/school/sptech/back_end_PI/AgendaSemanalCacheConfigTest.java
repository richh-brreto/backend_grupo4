package school.sptech.back_end_PI;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import school.sptech.back_end_PI.config.CacheConfig;
import school.sptech.back_end_PI.dto.agenda.AgendaSemanalDTO;
import school.sptech.back_end_PI.dto.aula.AulaResponse;
import school.sptech.back_end_PI.entity.StatusAula;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Configuração do cache da agenda no Redis: TTL, nulos, prefixo e serialização. */
class AgendaSemanalCacheConfigTest {

    private final RedisCacheConfiguration config = CacheConfig.agendaSemanalCacheConfiguration();

    @Test
    @DisplayName("TTL das entradas é de 15 minutos")
    void deveExpirarEm15Minutos() {
        Duration ttl = config.getTtlFunction().getTimeToLive("PROFESSOR:3:2026-W49", agendaExemplo());

        Assertions.assertEquals(Duration.ofMinutes(15), ttl);
        Assertions.assertEquals(Duration.ofMinutes(15), CacheConfig.AGENDA_SEMANAL_TTL);
    }

    @Test
    @DisplayName("Valores nulos não são cacheados")
    void naoDeveCachearNulos() {
        Assertions.assertFalse(config.getAllowCacheNullValues());
    }

    @Test
    @DisplayName("Chave no Redis fica com o prefixo do cache")
    void deveUsarPrefixoDoCache() {
        Assertions.assertEquals("agendaSemanal::PROFESSOR:3:2026-W49",
                config.getKeyPrefixFor(CacheConfig.AGENDA_SEMANAL) + "PROFESSOR:3:2026-W49");
    }

    @Test
    @DisplayName("AgendaSemanalDTO vai e volta do Redis sem perder dados")
    void deveSerializarEDesserializarAgenda() {
        AgendaSemanalDTO original = agendaExemplo();

        ByteBuffer gravado = config.getValueSerializationPair().write(original);
        Object lido = config.getValueSerializationPair().read(gravado.duplicate());

        AgendaSemanalDTO agenda = Assertions.assertInstanceOf(AgendaSemanalDTO.class, lido);
        Assertions.assertEquals(original.semana(), agenda.semana());
        Assertions.assertEquals(original.inicio(), agenda.inicio());
        Assertions.assertEquals(original.fim(), agenda.fim());
        Assertions.assertEquals(1, agenda.aulas().size());

        AulaResponse aula = agenda.aulas().get(0);
        Assertions.assertEquals(10L, aula.getId());
        Assertions.assertEquals(LocalDate.of(2026, 12, 1), aula.getData());
        Assertions.assertEquals(LocalTime.of(14, 30), aula.getHoraInicio());
        Assertions.assertEquals(LocalTime.of(15, 30), aula.getHoraFim());
        Assertions.assertEquals(StatusAula.REMARCADA, aula.getStatus());
        Assertions.assertEquals("Prof. Ana", aula.getProfessor());
        Assertions.assertEquals("Turma A", aula.getTurma());
    }

    @Test
    @DisplayName("JSON gravado não expõe nome de classe Java")
    void naoDeveGravarNomeDeClasse() {
        ByteBuffer gravado = config.getValueSerializationPair().write(agendaExemplo());
        String json = StandardCharsets.UTF_8.decode(gravado).toString();

        Assertions.assertTrue(json.contains("\"semana\":\"2026-W49\""), json);
        Assertions.assertFalse(json.contains("school.sptech"), json);
    }

    private static AgendaSemanalDTO agendaExemplo() {
        AulaResponse aula = new AulaResponse();
        aula.setId(10L);
        aula.setData(LocalDate.of(2026, 12, 1));
        aula.setHoraInicio(LocalTime.of(14, 30));
        aula.setHoraFim(LocalTime.of(15, 30));
        aula.setStatus(StatusAula.REMARCADA);
        aula.setPresenca(false);
        aula.setContratoId(4L);
        aula.setProfessor("Prof. Ana");
        aula.setTurmaId(2L);
        aula.setTurma("Turma A");
        return new AgendaSemanalDTO("2026-W49", LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 6), List.of(aula));
    }
}

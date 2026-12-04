package school.sptech.back_end_PI.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import school.sptech.back_end_PI.services.agenda.SemanaIso;

import java.time.Clock;

@Configuration
public class ClockConfiguration {

    // Injetável para que os testes possam fixar o "agora"
    @Bean
    public Clock clock() {
        return Clock.system(SemanaIso.FUSO);
    }
}

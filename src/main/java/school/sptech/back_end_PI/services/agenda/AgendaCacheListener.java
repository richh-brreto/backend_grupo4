package school.sptech.back_end_PI.services.agenda;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Listener JPA das entidades exibidas na agenda (ver @EntityListeners em Aula,
 * Contrato, Turma, Aluno e Professor). Fica na camada de persistência, então pega
 * qualquer escrita feita pelo Hibernate, venha de qual service vier.
 *
 * Por que Contrato: excluir um contrato apaga as aulas dele via ON DELETE CASCADE
 * no MySQL, sem evento JPA na Aula. Contrato e Turma também definem qual professor
 * vê cada aula; Aluno e Professor dão os nomes exibidos.
 *
 * Não pega: UPDATE/DELETE em massa (@Modifying/JPQL/SQL nativo) nem alterações feitas
 * direto no banco. Para esses casos o TTL de 15 minutos é o limite do atraso.
 */
@Component
public class AgendaCacheListener {

    // Lazy: o Hibernate cria o listener durante a inicialização do JPA
    private final ObjectProvider<AgendaCacheInvalidator> invalidator;

    public AgendaCacheListener(ObjectProvider<AgendaCacheInvalidator> invalidator) {
        this.invalidator = invalidator;
    }

    @PostPersist
    @PostUpdate
    @PostRemove
    public void aoAlterar(Object entidade) {
        invalidator.ifAvailable(AgendaCacheInvalidator::invalidar);
    }
}

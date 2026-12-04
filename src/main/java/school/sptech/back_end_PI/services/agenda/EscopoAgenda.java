package school.sptech.back_end_PI.services.agenda;

import java.util.Objects;

/**
 * De quem é a agenda consultada. Sempre montado a partir do usuário autenticado
 * (JWT), nunca de parâmetros da requisição, porque faz parte da chave do cache.
 */
public record EscopoAgenda(Tipo tipo, Long id) {

    public enum Tipo {
        // Coordenação: todas as aulas. A visão é a mesma para todos, então a entrada é compartilhada.
        TODAS,
        PROFESSOR,
        ALUNO
    }

    public EscopoAgenda {
        Objects.requireNonNull(tipo, "tipo");
        if (tipo == Tipo.TODAS) {
            id = null;
        } else {
            Objects.requireNonNull(id, "id do usuário");
        }
    }

    public static EscopoAgenda todas() {
        return new EscopoAgenda(Tipo.TODAS, null);
    }

    public static EscopoAgenda professor(Long professorId) {
        return new EscopoAgenda(Tipo.PROFESSOR, professorId);
    }

    public static EscopoAgenda aluno(Long alunoId) {
        return new EscopoAgenda(Tipo.ALUNO, alunoId);
    }

    // Parte da chave do cache: "TODAS", "PROFESSOR:3", "ALUNO:7"
    public String chave() {
        return tipo == Tipo.TODAS ? tipo.name() : tipo.name() + ":" + id;
    }
}

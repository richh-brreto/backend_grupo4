package school.sptech.back_end_PI.services;

import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import school.sptech.back_end_PI.dto.turma.TurmaResponse;
import school.sptech.back_end_PI.exception.BusinessRuleException;
import school.sptech.back_end_PI.exception.ConflictException;
import school.sptech.back_end_PI.exception.EntityNotFound;
import school.sptech.back_end_PI.dto.professor.ProfessorRequest;
import school.sptech.back_end_PI.dto.aluno.HorarioAlunoProfessorRequest;
import school.sptech.back_end_PI.dto.professor.ProfessorResponse;
import school.sptech.back_end_PI.entity.Horario;
import school.sptech.back_end_PI.entity.Permissao;
import school.sptech.back_end_PI.entity.Professor;
import school.sptech.back_end_PI.mapper.ProfessorMapper;
import school.sptech.back_end_PI.mapper.TurmaMapper;
import school.sptech.back_end_PI.repository.HorarioRepository;
import school.sptech.back_end_PI.repository.ProfessorRepository;
import school.sptech.back_end_PI.security.CodigoAcessoGenerator;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class ProfessorService {
    private final ProfessorRepository professorRepository;
    private final HorarioRepository horarioRepository;
    private final PermissaoService permissaoService;
    private final AuditService audit;

    public ProfessorService(ProfessorRepository professorRepository, HorarioRepository horarioRepository, PermissaoService permissaoService, AuditService audit) {
        this.professorRepository = professorRepository;
        this.horarioRepository = horarioRepository;
        this.permissaoService = permissaoService;
        this.audit = audit;
    }

    @Transactional
    public Professor create(ProfessorRequest dto) {

        if (professorRepository.existsByEmail(dto.getEmail())) {
            throw new ConflictException("Email já cadastrado");
        }

        List<Horario> horarios = horarioRepository.findAllById(dto.getHorariosIds());

        if (horarios.isEmpty()) {
            throw new BusinessRuleException("Horários não informados ou inválidos");
        }

        // As telas liberadas vêm no payload e viram linhas em professor_permissao.
        // É daqui que sai a autorização do professor: não existe mais tipo/papel.
        Set<Permissao> permissoes = permissaoService.resolverPorNomes(dto.getPermissoes());

        Professor novoProfessor = ProfessorMapper.toEntity(dto, horarios, permissoes);
        novoProfessor.setCodigoAcesso(gerarCodigoAcessoUnico());

        Professor salvo = professorRepository.save(novoProfessor);
        audit.log("professor.create", audit.currentActor(), "professor:" + salvo.getId(), "success");
        return salvo;
    }

    private String gerarCodigoAcessoUnico() {
        String codigo;
        do {
            codigo = CodigoAcessoGenerator.gerar();
        } while (professorRepository.existsByCodigoAcesso(codigo));
        return codigo;
    }

    public List<ProfessorResponse> findAll() {
        List<Professor> ativos = professorRepository.findAll();
        List<Professor> inativos = professorRepository.buscarInativos();

        List<Professor> todos = new java.util.ArrayList<>(ativos);
        todos.addAll(inativos);

        return ProfessorMapper.toResponseList(todos);
    }

    public List<ProfessorResponse> findProfessoresDisponiveis() {

        List<Professor> professores = professorRepository.findProfessoresDisponiveis();
        List<ProfessorResponse> professorResponses = professores.stream()
                .map(ProfessorMapper::toResponse).toList();

        return professorResponses;
    }


    public Professor buscarPorIdComHorariosDisponiveis(Long id) {
        // 1. Busca o professor básico do banco
        Professor professor = professorRepository.findByIdWithDisponivelHorarios(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Professor não encontrado ou inativo."));

        // 2. Filtra a lista de horários dele para manter APENAS os que estão com o status 'true' na tabela lógica
        if (professor.getHorarios() != null) {
            List<school.sptech.back_end_PI.entity.Horario> horariosDisponiveis = professor.getHorarios().stream()
                    // Buscamos se há algum registro bloqueado para esse horário usando o método que já criamos
                    .filter(horario -> professorRepository.contarHorariosIndisponiveis(id, List.of(horario.getId())) == 0)
                    .toList();

            professor.setHorarios(horariosDisponiveis);
        }

        return professor;
    }

    public ProfessorResponse findById(Long id) {
        return professorRepository.findById(id)
                .map(ProfessorMapper::toResponse)
                .orElseThrow(() -> new EntityNotFoundException("Professor não encontrado com ID: " + id));
    }

    @Transactional
    public void delete(Long id) {
        // 1. Busca a entidade completa (Obrigatório para o @SQLDelete funcionar)
        Professor professor = professorRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Professor não encontrado com ID: " + id));

        // 2. Limpa a lista de horários da tabela associativa disponibilidade_professor
        professor.getHorarios().clear();
        professorRepository.saveAndFlush(professor); // Força a sincronização

        // 3. Executa o delete passando o objeto (O Hibernate interceptará e rodará o UPDATE)
        professorRepository.delete(professor);
        audit.log("professor.delete", audit.currentActor(), "professor:" + id, "success");
    }

    @Transactional
    public Professor atualizar(Long id, ProfessorRequest dto) {
        Professor professorExistente = professorRepository.findById(id)
                .orElseThrow(() -> new EntityNotFound("Professor não encontrado!"));

        if (!professorExistente.getEmail().equals(dto.getEmail()) &&
                professorRepository.existsProfessorByEmail(dto.getEmail())) {
            throw new ConflictException("Email já cadastrado");
        }

        professorExistente.setNome(dto.getNome());
        professorExistente.setEmail(dto.getEmail());
        professorExistente.setTelefone(dto.getTelefone());

        if (dto.getHorariosIds() != null && !dto.getHorariosIds().isEmpty()) {
            List<Horario> novosHorarios = horarioRepository.findAllById(dto.getHorariosIds());
            professorExistente.setHorarios(novosHorarios);
        }

        // Permissões ausentes no payload = não mexe no que já estava liberado
        if (dto.getPermissoes() != null) {
            professorExistente.setPermissoes(permissaoService.resolverPorNomes(dto.getPermissoes()));
        }

        return professorRepository.save(professorExistente);
    }

    // Libera/revoga telas de um professor sem alterar os dados dele
    @Transactional
    public Professor atualizarPermissoes(Long id, List<String> nomesPermissoes) {
        Professor professor = professorRepository.findById(id)
                .orElseThrow(() -> new EntityNotFound("Professor não encontrado!"));

        Set<Permissao> permissoes = permissaoService.resolverPorNomes(nomesPermissoes);
        professor.setPermissoes(new LinkedHashSet<>(permissoes));

        Professor salvo = professorRepository.save(professor);
        audit.log("professor.update.permissaoes", audit.currentActor(), "professor:" + id, "success");
        return salvo;
    }


    public List<Professor> buscarCompativeis(HorarioAlunoProfessorRequest request) {
        return professorRepository.buscarProfessoresCompativeis(request.getAlunoHorariosIds());
    }

    @Transactional
    public Professor reativar(Long id) {
        // 1. Busca o professor ignorando o filtro global para verificar se ele realmente existe
        Professor professor = professorRepository.buscarPorIdIgnorandoFiltro(id)
                .orElseThrow(() -> new EntityNotFoundException("Professor não encontrado com o ID: " + id));

        if (professor.getAtivo()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Este professor já está ativo.");
        }

        // 2. Executa a query de atualização direta (Retorna a quantidade de linhas afetadas)
        professorRepository.reativarPorId(id);

        // 3. Atualiza o objeto na memória apenas para o JSON do Mapper não ir desatualizado
        professor.setAtivo(true);
        audit.log("professor.reativar", audit.currentActor(), "professor:" + id, "success");
        return professor;
    }

}

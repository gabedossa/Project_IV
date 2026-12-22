package dao;

import java.io.Serializable;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import model.Persistente;

/**
 * Implementação JPA genérica do CRUD: serve para qualquer entidade, a partir da sua classe.
 * Cada operação abre um EntityManager, executa e fecha; as que gravam rodam numa transação,
 * com rollback se algo falhar.
 *
 * @param <T> tipo da entidade
 * @param <E> tipo do id da entidade
 */
public abstract class GenericJpaDAO<T extends Persistente, E extends Serializable> implements GenericDAO<T, E> {

    private final EntityManagerFactory emf;

    protected final Class<T> classe;

    protected GenericJpaDAO(EntityManagerFactory emf, Class<T> classe) {
        this.emf = Objects.requireNonNull(emf, "emf");
        this.classe = Objects.requireNonNull(classe, "classe");
    }

    @Override
    public Integer cadastrar(T entidade) {
        return executarEmTransacao(em -> {
            em.persist(entidade);
            return entidade.getId().intValue();
        });
    }

    @Override
    public Integer atualizar(T entidade) {
        return executarEmTransacao(em -> {
            if (entidade.getId() == null || em.find(classe, entidade.getId()) == null) {
                return 0;
            }
            em.merge(entidade);
            return 1;
        });
    }

    @Override
    public T consultar(E id) {
        if (id == null) {
            return null;
        }
        return executarConsulta(em -> em.find(classe, id));
    }

    @Override
    public List<T> buscatodos() {
        return executarConsulta(em ->
                em.createQuery("SELECT e FROM " + nomeEntidade() + " e", classe).getResultList());
    }

    @Override
    public Integer excluir(T entidade) {
        return executarEmTransacao(em -> {
            T gerenciada = entidade.getId() == null ? null : em.find(classe, entidade.getId());
            if (gerenciada == null) {
                return 0;
            }
            em.remove(gerenciada);
            return 1;
        });
    }

    /** Nome da entidade usado na JPQL: o de @Entity(name = ...) ou, se não tiver, o nome simples da classe. */
    protected String nomeEntidade() {
        Entity entity = classe.getAnnotation(Entity.class);
        return (entity != null && !entity.name().isEmpty()) ? entity.name() : classe.getSimpleName();
    }

    /** Executa uma leitura, sem transação. */
    protected <R> R executarConsulta(Function<EntityManager, R> acao) {
        try (EntityManager em = emf.createEntityManager()) {
            return acao.apply(em);
        }
    }

    /** Executa uma gravação numa transação: commit no final, rollback se der erro. */
    protected <R> R executarEmTransacao(Function<EntityManager, R> acao) {
        try (EntityManager em = emf.createEntityManager()) {
            EntityTransaction tx = em.getTransaction();
            try {
                tx.begin();
                R resultado = acao.apply(em);
                tx.commit();
                return resultado;
            } catch (RuntimeException e) {
                if (tx.isActive()) {
                    tx.rollback();
                }
                throw e;
            }
        }
    }

    /** Primeiro resultado da lista, ou null se ela estiver vazia. */
    protected static <R> R primeiroOuNulo(List<R> resultados) {
        return resultados.isEmpty() ? null : resultados.get(0);
    }
}

package dao;

import factory.JpaUtil;
import jakarta.persistence.EntityManagerFactory;
import model.Cliente;

/**
 * O CRUD vem do GenericJpaDAO. Cliente com venda não pode ser excluído:
 * o banco recusa (ON DELETE RESTRICT).
 */
public class ClienteDaoImpl extends GenericJpaDAO<Cliente, Long> implements ClienteDAO {

    public ClienteDaoImpl() {
        this(JpaUtil.getEntityManagerFactory());
    }

    public ClienteDaoImpl(EntityManagerFactory emf) {
        super(emf, Cliente.class);
    }

    @Override
    public Cliente buscaCliente(Long cpf) {
        return executarConsulta(em -> primeiroOuNulo(
                em.createQuery("SELECT c FROM Cliente c WHERE c.cpf = :cpf", Cliente.class)
                        .setParameter("cpf", cpf)
                        .getResultList()));
    }
}

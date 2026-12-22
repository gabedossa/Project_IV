package dao;

import factory.JpaUtil;
import jakarta.persistence.EntityManagerFactory;
import model.Produto;

/**
 * O CRUD vem do GenericJpaDAO. Produto que está em alguma venda não pode ser excluído:
 * o banco recusa (ON DELETE RESTRICT).
 */
public class ProdutoDaoImpl extends GenericJpaDAO<Produto, Long> implements ProdutoDAO {

    public ProdutoDaoImpl() {
        this(JpaUtil.getEntityManagerFactory());
    }

    public ProdutoDaoImpl(EntityManagerFactory emf) {
        super(emf, Produto.class);
    }

    @Override
    public Produto buscaProduto(String codigo) {
        return executarConsulta(em -> primeiroOuNulo(
                em.createQuery("SELECT p FROM Produto p WHERE p.codigo = :codigo", Produto.class)
                        .setParameter("codigo", codigo)
                        .getResultList()));
    }
}

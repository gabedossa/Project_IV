package dao;

import java.time.Instant;
import java.util.List;

import factory.JpaUtil;
import jakarta.persistence.EntityManagerFactory;
import model.ProdutoQuantidade;
import model.Venda;

/**
 * Grava a venda em tb_venda e cada item (ProdutoQuantidade) em tb_produto_quantidade.
 * O CRUD vem do GenericJpaDAO; os itens acompanham a venda pelo cascade do mapeamento,
 * sempre na mesma transação: ou entra tudo, ou nada.
 *
 * As consultas são sobrescritas para trazer a venda já com o cliente, os itens e os produtos.
 */
public class VendaDaoImpl extends GenericJpaDAO<Venda, Long> implements VendaDAO {

    /** Traz a venda já com o cliente, os itens e o produto de cada item, numa consulta só. */
    static final String JPQL_SELECT_VENDA =
            "SELECT DISTINCT v FROM Venda v "
                    + "JOIN FETCH v.cliente "
                    + "LEFT JOIN FETCH v.produtos i "
                    + "LEFT JOIN FETCH i.produto";

    public VendaDaoImpl() {
        this(JpaUtil.getEntityManagerFactory());
    }

    public VendaDaoImpl(EntityManagerFactory emf) {
        super(emf, Venda.class);
    }

    @Override
    public Integer cadastrar(Venda venda) {
        prepararParaGravar(venda);
        return super.cadastrar(venda);
    }

    /**
     * Deixa no banco exatamente os itens que estão no objeto: itens novos são inseridos,
     * alterados são atualizados e os que saíram são apagados (orphanRemoval).
     */
    @Override
    public Integer atualizar(Venda venda) {
        prepararParaGravar(venda);
        return super.atualizar(venda);
    }

    /**
     * Venda sem data ou status recebe a data atual e o status INICIADA,
     * e todo item fica ligado à venda (é o item que grava a coluna id_venda_fk).
     */
    private void prepararParaGravar(Venda venda) {
        if (venda.getDataVenda() == null) {
            venda.setDataVenda(Instant.now());
        }
        if (venda.getStatus() == null) {
            venda.setStatus(Venda.Status.INICIADA);
        }
        for (ProdutoQuantidade item : venda.getProdutos()) {
            item.setVenda(venda);
        }
    }

    /** O find do genérico não traria os itens (são lazy); aqui eles vêm junto. */
    @Override
    public Venda consultar(Long id) {
        if (id == null) {
            return null;
        }
        return executarConsulta(em -> primeiroOuNulo(
                em.createQuery(JPQL_SELECT_VENDA + " WHERE v.id = :id", Venda.class)
                        .setParameter("id", id)
                        .getResultList()));
    }

    @Override
    public Venda buscaVenda(String codigo) {
        return executarConsulta(em -> primeiroOuNulo(
                em.createQuery(JPQL_SELECT_VENDA + " WHERE v.codigo = :codigo", Venda.class)
                        .setParameter("codigo", codigo)
                        .getResultList()));
    }

    @Override
    public List<Venda> buscatodos() {
        return executarConsulta(em -> em.createQuery(JPQL_SELECT_VENDA, Venda.class).getResultList());
    }
}

package dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.TypedQuery;
import model.Produto;

/**
 * Testa o ProdutoDaoImpl sem banco: o EntityManagerFactory é um mock passado no construtor.
 */
class ProdutoDaoImplUnitTest {

    private EntityManager em;
    private EntityTransaction tx;
    private ProdutoDaoImpl dao;

    @BeforeEach
    void criarMocks() {
        EntityManagerFactory emf = mock(EntityManagerFactory.class);
        em = mock(EntityManager.class);
        tx = mock(EntityTransaction.class);
        when(emf.createEntityManager()).thenReturn(em);
        when(em.getTransaction()).thenReturn(tx);
        dao = new ProdutoDaoImpl(emf);
    }

    private Produto produto(Long id) {
        Produto produto = new Produto();
        produto.setId(id);
        produto.setCodigo("PRD-001");
        produto.setNome("Teclado");
        produto.setValor(new BigDecimal("199.90"));
        return produto;
    }

    @SuppressWarnings("unchecked")
    private TypedQuery<Produto> query(String jpql) {
        TypedQuery<Produto> query = mock(TypedQuery.class);
        when(em.createQuery(jpql, Produto.class)).thenReturn(query);
        when(query.setParameter(any(String.class), any())).thenReturn(query);
        return query;
    }

    @Test
    void cadastrarDevePersistirNaTransacaoEDevolverId() {
        Produto produto = produto(null);
        doAnswer(invocacao -> {
            ((Produto) invocacao.getArgument(0)).setId(12L);
            return null;
        }).when(em).persist(produto);

        Integer id = dao.cadastrar(produto);

        assertEquals(12, id);
        InOrder ordem = inOrder(tx, em);
        ordem.verify(tx).begin();
        ordem.verify(em).persist(produto);
        ordem.verify(tx).commit();
        ordem.verify(em).close();
    }

    @Test
    void cadastrarDeveDesfazerTransacaoEFecharQuandoFalha() {
        Produto produto = produto(null);
        doThrow(new PersistenceException("codigo duplicado")).when(em).persist(produto);
        when(tx.isActive()).thenReturn(true);

        assertThrows(PersistenceException.class, () -> dao.cadastrar(produto));

        verify(tx).rollback();
        verify(tx, never()).commit();
        verify(em).close();
    }

    @Test
    void atualizarDeveFazerMergeQuandoProdutoExiste() {
        Produto produto = produto(8L);
        when(em.find(Produto.class, 8L)).thenReturn(new Produto());

        assertEquals(1, dao.atualizar(produto));

        verify(em).merge(produto);
        verify(tx).commit();
    }

    @Test
    void atualizarDeveDevolverZeroQuandoProdutoNaoExiste() {
        when(em.find(Produto.class, 8L)).thenReturn(null);

        assertEquals(0, dao.atualizar(produto(8L)));
        assertEquals(0, dao.atualizar(produto(null)));

        verify(em, never()).merge(any());
    }

    @Test
    void buscaProdutoDeveConsultarPeloCodigo() {
        TypedQuery<Produto> query = query("SELECT p FROM Produto p WHERE p.codigo = :codigo");
        Produto encontrado = produto(5L);
        when(query.getResultList()).thenReturn(List.of(encontrado));

        assertSame(encontrado, dao.buscaProduto("PRD-001"));

        verify(query).setParameter("codigo", "PRD-001");
        verify(em).close();
        verifyNoInteractions(tx);
    }

    @Test
    void buscaProdutoDeveDevolverNuloQuandoNaoEncontra() {
        TypedQuery<Produto> query = query("SELECT p FROM Produto p WHERE p.codigo = :codigo");
        when(query.getResultList()).thenReturn(List.of());

        assertNull(dao.buscaProduto("INEXISTENTE"));
    }

    @Test
    void buscatodosDeveDevolverTodosOsProdutos() {
        TypedQuery<Produto> query = query("SELECT e FROM Produto e");
        List<Produto> produtos = List.of(produto(1L), produto(2L));
        when(query.getResultList()).thenReturn(produtos);

        assertEquals(produtos, dao.buscatodos());
    }

    @Test
    void consultarDeveBuscarPeloId() {
        Produto encontrado = produto(5L);
        when(em.find(Produto.class, 5L)).thenReturn(encontrado);

        assertSame(encontrado, dao.consultar(5L));

        verify(em).close();
        verifyNoInteractions(tx);
    }

    @Test
    void consultarDeveDevolverNuloQuandoNaoExiste() {
        when(em.find(Produto.class, 5L)).thenReturn(null);

        assertNull(dao.consultar(5L));
    }

    @Test
    void excluirDeveRemoverAInstanciaGerenciada() {
        Produto gerenciado = produto(4L);
        when(em.find(Produto.class, 4L)).thenReturn(gerenciado);

        assertEquals(1, dao.excluir(produto(4L)));

        verify(em).remove(gerenciado);
        verify(tx).commit();
    }

    @Test
    void excluirDeveDevolverZeroQuandoProdutoNaoExiste() {
        when(em.find(Produto.class, 4L)).thenReturn(null);

        assertEquals(0, dao.excluir(produto(4L)));

        verify(em, never()).remove(any());
    }

    @Test
    void excluirDeveDesfazerTransacaoQuandoProdutoEstaEmVenda() {
        when(em.find(Produto.class, 4L)).thenReturn(produto(4L));
        doThrow(new PersistenceException("produto em venda")).when(tx).commit();
        when(tx.isActive()).thenReturn(true);

        assertThrows(PersistenceException.class, () -> dao.excluir(produto(4L)));

        verify(tx).rollback();
        verify(em).close();
    }
}

package dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.TypedQuery;
import model.Cliente;
import model.Produto;
import model.ProdutoQuantidade;
import model.Venda;

/**
 * Testa o VendaDaoImpl sem banco: o EntityManagerFactory é um mock passado no construtor.
 */
class VendaDaoImplUnitTest {

    private static final Instant DATA = Instant.parse("2026-11-17T12:00:00Z");

    private EntityManager em;
    private EntityTransaction tx;
    private VendaDaoImpl dao;

    @BeforeEach
    void criarMocks() {
        EntityManagerFactory emf = mock(EntityManagerFactory.class);
        em = mock(EntityManager.class);
        tx = mock(EntityTransaction.class);
        when(emf.createEntityManager()).thenReturn(em);
        when(em.getTransaction()).thenReturn(tx);
        dao = new VendaDaoImpl(emf);
    }

    private Venda vendaComUmItem() {
        Cliente cliente = new Cliente();
        cliente.setId(3L);

        Produto produto = new Produto();
        produto.setId(9L);
        produto.setCodigo("PRD-009");
        produto.setValor(new BigDecimal("10.00"));

        Venda venda = new Venda();
        venda.setCodigo("V-001");
        venda.setCliente(cliente);
        venda.setDataVenda(DATA);
        venda.setStatus(Venda.Status.INICIADA);
        venda.adicionarProduto(produto, 2);
        return venda;
    }

    @SuppressWarnings("unchecked")
    private TypedQuery<Venda> query(String jpql) {
        TypedQuery<Venda> query = mock(TypedQuery.class);
        when(em.createQuery(jpql, Venda.class)).thenReturn(query);
        when(query.setParameter(any(String.class), any())).thenReturn(query);
        return query;
    }

    @Test
    void cadastrarDevePersistirVendaNaTransacaoEDevolverId() {
        Venda venda = vendaComUmItem();
        doAnswer(invocacao -> {
            ((Venda) invocacao.getArgument(0)).setId(50L);
            return null;
        }).when(em).persist(venda);

        Integer id = dao.cadastrar(venda);

        assertEquals(50, id);
        InOrder ordem = inOrder(tx, em);
        ordem.verify(tx).begin();
        ordem.verify(em).persist(venda);
        ordem.verify(tx).commit();
        ordem.verify(em).close();
    }

    @Test
    void cadastrarDeveLigarCadaItemAVenda() {
        Venda venda = vendaComUmItem();
        ProdutoQuantidade itemSolto = new ProdutoQuantidade();
        itemSolto.setProduto(new Produto());
        Set<ProdutoQuantidade> itens = new HashSet<>(venda.getProdutos());
        itens.add(itemSolto);
        venda.setProdutos(itens);
        itemSolto.setVenda(null);
        doAnswer(invocacao -> {
            ((Venda) invocacao.getArgument(0)).setId(50L);
            return null;
        }).when(em).persist(venda);

        dao.cadastrar(venda);

        for (ProdutoQuantidade item : venda.getProdutos()) {
            assertSame(venda, item.getVenda());
        }
    }

    @Test
    void cadastrarDeveUsarDataAtualEStatusIniciadaQuandoNaoInformados() {
        Venda venda = vendaComUmItem();
        venda.setDataVenda(null);
        venda.setStatus(null);
        doAnswer(invocacao -> {
            ((Venda) invocacao.getArgument(0)).setId(51L);
            return null;
        }).when(em).persist(venda);

        dao.cadastrar(venda);

        assertNotNull(venda.getDataVenda());
        assertEquals(Venda.Status.INICIADA, venda.getStatus());
    }

    @Test
    void cadastrarDeveDesfazerTudoQuandoFalha() {
        Venda venda = vendaComUmItem();
        doThrow(new PersistenceException("produto inexistente")).when(em).persist(venda);
        when(tx.isActive()).thenReturn(true);

        assertThrows(PersistenceException.class, () -> dao.cadastrar(venda));

        verify(tx).rollback();
        verify(tx, never()).commit();
        verify(em).close();
    }

    @Test
    void atualizarDeveFazerMergeQuandoVendaExiste() {
        Venda venda = vendaComUmItem();
        venda.setId(50L);
        when(em.find(Venda.class, 50L)).thenReturn(new Venda());

        assertEquals(1, dao.atualizar(venda));

        verify(em).merge(venda);
        verify(tx).commit();
        verify(em).close();
    }

    @Test
    void atualizarDeveDevolverZeroQuandoVendaNaoExiste() {
        Venda venda = vendaComUmItem();
        venda.setId(50L);
        when(em.find(Venda.class, 50L)).thenReturn(null);

        assertEquals(0, dao.atualizar(venda));
        venda.setId(null);
        assertEquals(0, dao.atualizar(venda));

        verify(em, never()).merge(any());
    }

    @Test
    void atualizarDeveDesfazerTudoQuandoFalha() {
        Venda venda = vendaComUmItem();
        venda.setId(50L);
        when(em.find(Venda.class, 50L)).thenReturn(new Venda());
        doThrow(new PersistenceException("falha no update")).when(tx).commit();
        when(tx.isActive()).thenReturn(true);

        assertThrows(PersistenceException.class, () -> dao.atualizar(venda));

        verify(tx).rollback();
        verify(em).close();
    }

    @Test
    void buscaVendaDeveTrazerClienteEItensNaMesmaConsulta() {
        TypedQuery<Venda> query = query(VendaDaoImpl.JPQL_SELECT_VENDA + " WHERE v.codigo = :codigo");
        Venda encontrada = vendaComUmItem();
        when(query.getResultList()).thenReturn(List.of(encontrada));

        assertSame(encontrada, dao.buscaVenda("V-001"));

        verify(query).setParameter("codigo", "V-001");
        verify(em).close();
    }

    @Test
    void consultarDeveTrazerAVendaPeloIdComClienteEItens() {
        TypedQuery<Venda> query = query(VendaDaoImpl.JPQL_SELECT_VENDA + " WHERE v.id = :id");
        Venda encontrada = vendaComUmItem();
        when(query.getResultList()).thenReturn(List.of(encontrada));

        assertSame(encontrada, dao.consultar(50L));

        verify(query).setParameter("id", 50L);
        verify(em, never()).find(any(), any());
        verify(em).close();
    }

    @Test
    void consultarDeveDevolverNuloQuandoIdENulo() {
        assertNull(dao.consultar(null));
    }

    @Test
    void consultaDeVendaDeveFazerFetchDoClienteDosItensEDosProdutos() {
        assertEquals("SELECT DISTINCT v FROM Venda v JOIN FETCH v.cliente LEFT JOIN FETCH v.produtos i "
                + "LEFT JOIN FETCH i.produto", VendaDaoImpl.JPQL_SELECT_VENDA);
    }

    @Test
    void buscaVendaDeveDevolverNuloQuandoNaoEncontra() {
        TypedQuery<Venda> query = query(VendaDaoImpl.JPQL_SELECT_VENDA + " WHERE v.codigo = :codigo");
        when(query.getResultList()).thenReturn(List.of());

        assertNull(dao.buscaVenda("INEXISTENTE"));
    }

    @Test
    void buscatodosDeveDevolverTodasAsVendas() {
        TypedQuery<Venda> query = query(VendaDaoImpl.JPQL_SELECT_VENDA);
        List<Venda> vendas = List.of(vendaComUmItem(), vendaComUmItem());
        when(query.getResultList()).thenReturn(vendas);

        assertEquals(vendas, dao.buscatodos());
    }

    @Test
    void excluirDeveRemoverAVendaGerenciada() {
        Venda gerenciada = vendaComUmItem();
        when(em.find(Venda.class, 50L)).thenReturn(gerenciada);
        Venda venda = vendaComUmItem();
        venda.setId(50L);

        assertEquals(1, dao.excluir(venda));

        verify(em).remove(gerenciada);
        verify(tx).commit();
        verify(em).close();
    }

    @Test
    void excluirDeveDevolverZeroQuandoVendaNaoExiste() {
        when(em.find(Venda.class, 50L)).thenReturn(null);
        Venda venda = vendaComUmItem();
        venda.setId(50L);

        assertEquals(0, dao.excluir(venda));

        verify(em, never()).remove(any());
    }
}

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

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.TypedQuery;
import model.Cliente;

/**
 * Testa o ClienteDaoImpl sem banco: o EntityManagerFactory é um mock passado no construtor.
 */
class ClienteDaoImplUnitTest {

    private EntityManager em;
    private EntityTransaction tx;
    private ClienteDaoImpl dao;

    @BeforeEach
    void criarMocks() {
        EntityManagerFactory emf = mock(EntityManagerFactory.class);
        em = mock(EntityManager.class);
        tx = mock(EntityTransaction.class);
        when(emf.createEntityManager()).thenReturn(em);
        when(em.getTransaction()).thenReturn(tx);
        dao = new ClienteDaoImpl(emf);
    }

    private Cliente cliente(Long id) {
        Cliente cliente = new Cliente();
        cliente.setId(id);
        cliente.setNome("Joao da Silva");
        cliente.setCpf(12345678901L);
        return cliente;
    }

    @SuppressWarnings("unchecked")
    private TypedQuery<Cliente> query(String jpql) {
        TypedQuery<Cliente> query = mock(TypedQuery.class);
        when(em.createQuery(jpql, Cliente.class)).thenReturn(query);
        when(query.setParameter(any(String.class), any())).thenReturn(query);
        return query;
    }

    @Test
    void cadastrarDevePersistirNaTransacaoEDevolverId() {
        Cliente cliente = cliente(null);
        doAnswer(invocacao -> {
            ((Cliente) invocacao.getArgument(0)).setId(7L);
            return null;
        }).when(em).persist(cliente);

        Integer id = dao.cadastrar(cliente);

        assertEquals(7, id);
        InOrder ordem = inOrder(tx, em);
        ordem.verify(tx).begin();
        ordem.verify(em).persist(cliente);
        ordem.verify(tx).commit();
        ordem.verify(em).close();
    }

    @Test
    void cadastrarDeveDesfazerTransacaoEFecharQuandoFalha() {
        Cliente cliente = cliente(null);
        PersistenceException falha = new PersistenceException("cpf duplicado");
        doThrow(falha).when(em).persist(cliente);
        when(tx.isActive()).thenReturn(true);

        PersistenceException erro = assertThrows(PersistenceException.class, () -> dao.cadastrar(cliente));

        assertSame(falha, erro);
        verify(tx).rollback();
        verify(tx, never()).commit();
        verify(em).close();
    }

    @Test
    void atualizarDeveFazerMergeQuandoClienteExiste() {
        Cliente cliente = cliente(3L);
        when(em.find(Cliente.class, 3L)).thenReturn(new Cliente());

        assertEquals(1, dao.atualizar(cliente));

        verify(em).merge(cliente);
        verify(tx).commit();
        verify(em).close();
    }

    @Test
    void atualizarDeveDevolverZeroQuandoClienteNaoExiste() {
        Cliente cliente = cliente(3L);
        when(em.find(Cliente.class, 3L)).thenReturn(null);

        assertEquals(0, dao.atualizar(cliente));
        assertEquals(0, dao.atualizar(cliente(null)));

        verify(em, never()).merge(any());
    }

    @Test
    void buscaClienteDeveConsultarPeloCpf() {
        TypedQuery<Cliente> query = query("SELECT c FROM Cliente c WHERE c.cpf = :cpf");
        Cliente encontrado = cliente(5L);
        when(query.getResultList()).thenReturn(List.of(encontrado));

        assertSame(encontrado, dao.buscaCliente(12345678901L));

        verify(query).setParameter("cpf", 12345678901L);
        verify(em).close();
        verifyNoInteractions(tx);
    }

    @Test
    void buscaClienteDeveDevolverNuloQuandoNaoEncontra() {
        TypedQuery<Cliente> query = query("SELECT c FROM Cliente c WHERE c.cpf = :cpf");
        when(query.getResultList()).thenReturn(List.of());

        assertNull(dao.buscaCliente(1L));
    }

    @Test
    void buscatodosDeveDevolverTodosOsClientes() {
        TypedQuery<Cliente> query = query("SELECT e FROM Cliente e");
        List<Cliente> clientes = List.of(cliente(1L), cliente(2L));
        when(query.getResultList()).thenReturn(clientes);

        assertEquals(clientes, dao.buscatodos());
        verify(em).close();
    }

    @Test
    void consultarDeveBuscarPeloId() {
        Cliente encontrado = cliente(5L);
        when(em.find(Cliente.class, 5L)).thenReturn(encontrado);

        assertSame(encontrado, dao.consultar(5L));

        verify(em).close();
        verifyNoInteractions(tx);
    }

    @Test
    void consultarDeveDevolverNuloQuandoIdENuloOuNaoExiste() {
        when(em.find(Cliente.class, 5L)).thenReturn(null);

        assertNull(dao.consultar(5L));
        assertNull(dao.consultar(null));
    }

    @Test
    void excluirDeveRemoverAInstanciaGerenciada() {
        Cliente gerenciado = cliente(4L);
        when(em.find(Cliente.class, 4L)).thenReturn(gerenciado);

        assertEquals(1, dao.excluir(cliente(4L)));

        verify(em).remove(gerenciado);
        verify(tx).commit();
        verify(em).close();
    }

    @Test
    void excluirDeveDevolverZeroQuandoClienteNaoExiste() {
        when(em.find(Cliente.class, 4L)).thenReturn(null);

        assertEquals(0, dao.excluir(cliente(4L)));

        verify(em, never()).remove(any());
    }

    @Test
    void excluirDeveDesfazerTransacaoQuandoOBancoRecusa() {
        Cliente gerenciado = cliente(4L);
        when(em.find(Cliente.class, 4L)).thenReturn(gerenciado);
        doThrow(new PersistenceException("cliente tem venda")).when(tx).commit();
        when(tx.isActive()).thenReturn(true);

        assertThrows(PersistenceException.class, () -> dao.excluir(cliente(4L)));

        verify(tx).rollback();
        verify(em).close();
    }
}

package factory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;

/**
 * Testa o JpaUtil sem banco: o Persistence é mockado.
 */
class JpaUtilTest {

    @AfterEach
    void fecharFabrica() {
        JpaUtil.fechar();
    }

    @Test
    void deveCriarUmaFabricaSoEReaproveitar() {
        EntityManagerFactory emf = mock(EntityManagerFactory.class);
        when(emf.isOpen()).thenReturn(true);

        try (MockedStatic<Persistence> persistence = mockStatic(Persistence.class)) {
            persistence.when(() -> Persistence.createEntityManagerFactory(eq("cadastroPU"), anyMap()))
                    .thenReturn(emf);

            assertSame(emf, JpaUtil.getEntityManagerFactory());
            assertSame(emf, JpaUtil.getEntityManagerFactory());

            persistence.verify(() -> Persistence.createEntityManagerFactory(eq("cadastroPU"), anyMap()), times(1));
        }
    }

    @Test
    void getEntityManagerDeveAbrirUmEntityManagerDaFabrica() {
        EntityManagerFactory emf = mock(EntityManagerFactory.class);
        EntityManager em = mock(EntityManager.class);
        when(emf.isOpen()).thenReturn(true);
        when(emf.createEntityManager()).thenReturn(em);

        try (MockedStatic<Persistence> persistence = mockStatic(Persistence.class)) {
            persistence.when(() -> Persistence.createEntityManagerFactory(eq("cadastroPU"), anyMap()))
                    .thenReturn(emf);

            assertSame(em, JpaUtil.getEntityManager());
        }
    }

    @Test
    void fecharDeveFecharAFabricaAberta() {
        EntityManagerFactory emf = mock(EntityManagerFactory.class);
        when(emf.isOpen()).thenReturn(true);

        try (MockedStatic<Persistence> persistence = mockStatic(Persistence.class)) {
            persistence.when(() -> Persistence.createEntityManagerFactory(eq("cadastroPU"), anyMap()))
                    .thenReturn(emf);
            JpaUtil.getEntityManagerFactory();
        }
        JpaUtil.fechar();

        verify(emf).close();
    }

    @Test
    void propriedadesDevemTerUrlUsuarioESenha() {
        Map<String, String> propriedades = JpaUtil.propriedades();

        assertNotNull(propriedades.get("jakarta.persistence.jdbc.url"));
        assertNotNull(propriedades.get("jakarta.persistence.jdbc.user"));
        assertNotNull(propriedades.get("jakarta.persistence.jdbc.password"));
        if (System.getenv("DB_URL") == null) {
            assertEquals("jdbc:postgresql://localhost:15432/postgres", propriedades.get("jakarta.persistence.jdbc.url"));
        }
    }

    @Test
    void construtorDeveSerPrivado() throws Exception {
        Constructor<JpaUtil> construtor = JpaUtil.class.getDeclaredConstructor();

        assertTrue(Modifier.isPrivate(construtor.getModifiers()));
    }
}

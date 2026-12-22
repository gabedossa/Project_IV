package factory;

import java.util.HashMap;
import java.util.Map;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;

/**
 * Cria e guarda o EntityManagerFactory da unidade de persistência do projeto
 * (src/main/resources/META-INF/persistence.xml).
 *
 * O EntityManagerFactory é caro de criar, então existe um só para a aplicação inteira.
 * Já o EntityManager é leve: cada operação de DAO abre o seu e fecha no final.
 */
public final class JpaUtil {

    static final String PERSISTENCE_UNIT = "cadastroPU";

    private static EntityManagerFactory emf;

    private JpaUtil() {
    }

    public static synchronized EntityManagerFactory getEntityManagerFactory() {
        if (emf == null || !emf.isOpen()) {
            emf = Persistence.createEntityManagerFactory(PERSISTENCE_UNIT, propriedades());
        }
        return emf;
    }

    public static EntityManager getEntityManager() {
        return getEntityManagerFactory().createEntityManager();
    }

    /** Fecha o EntityManagerFactory (e o pool de conexões). Chame ao encerrar a aplicação. */
    public static synchronized void fechar() {
        if (emf != null && emf.isOpen()) {
            emf.close();
        }
        emf = null;
    }

    /**
     * Configuração da conexão lida das variáveis de ambiente, com valores padrão para
     * desenvolvimento local. Sobrescreve o que estiver no persistence.xml.
     */
    static Map<String, String> propriedades() {
        Map<String, String> propriedades = new HashMap<>();
        propriedades.put("jakarta.persistence.jdbc.url",
                getConfig("DB_URL", "jdbc:postgresql://localhost:15432/postgres"));
        propriedades.put("jakarta.persistence.jdbc.user", getConfig("DB_USER", "postgres"));
        propriedades.put("jakarta.persistence.jdbc.password", getConfig("DB_PASSWORD", "Adm1234"));

        String ddl = getConfig("DB_DDL", null);
        if (ddl != null) {
            propriedades.put("hibernate.hbm2ddl.auto", ddl);
        }
        return propriedades;
    }

    private static String getConfig(String key, String defaultValue) {
        String value = System.getenv(key);
        return (value != null && !value.isBlank()) ? value : defaultValue;
    }
}

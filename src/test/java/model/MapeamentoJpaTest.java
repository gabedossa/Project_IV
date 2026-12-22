package model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

/**
 * Confere, sem banco, se as annotations JPA das entidades batem com o schema do README.
 */
class MapeamentoJpaTest {

    private static final Class<?>[] ENTIDADES = { Cliente.class, Produto.class, Venda.class, ProdutoQuantidade.class };

    /** Colunas simples (@Column) e chaves estrangeiras (@JoinColumn), na ordem dos atributos. */
    private List<String> colunas(Class<?> classe) {
        List<String> nomes = new ArrayList<>();
        for (Field campo : classe.getDeclaredFields()) {
            Column coluna = campo.getAnnotation(Column.class);
            JoinColumn joinColumn = campo.getAnnotation(JoinColumn.class);
            if (coluna != null) {
                nomes.add(coluna.name());
            } else if (joinColumn != null) {
                nomes.add(joinColumn.name());
            }
        }
        return nomes;
    }

    @Test
    void todasAsEntidadesDevemSerEntity() {
        for (Class<?> classe : ENTIDADES) {
            assertNotNull(classe.getAnnotation(Entity.class), classe.getSimpleName() + " sem @Entity");
        }
    }

    @Test
    void deveMapearAsTabelasDoBanco() {
        assertEquals("tb_cliente", Cliente.class.getAnnotation(Table.class).name());
        assertEquals("tb_produto", Produto.class.getAnnotation(Table.class).name());
        assertEquals("tb_venda", Venda.class.getAnnotation(Table.class).name());
        assertEquals("tb_produto_quantidade", ProdutoQuantidade.class.getAnnotation(Table.class).name());
    }

    @Test
    void deveMapearTodasAsColunasDasTabelas() {
        assertEquals(List.of("id", "nome", "cpf", "tel", "endereco", "numero", "cidade", "estado", "email",
                "qtd_compras", "data_nascimento"), colunas(Cliente.class));
        assertEquals(List.of("id", "codigo", "nome", "descricao", "valor", "valor_compra", "disponivel", "marca"),
                colunas(Produto.class));
        assertEquals(List.of("id", "codigo", "id_cliente_fk", "valor_total", "data_venda", "status_venda"),
                colunas(Venda.class));
        assertEquals(List.of("id", "id_venda_fk", "id_produto_fk", "quantidade", "valor_total"),
                colunas(ProdutoQuantidade.class));
    }

    @Test
    void idDeveSerGeradoPeloBanco() throws Exception {
        for (Class<?> classe : ENTIDADES) {
            Field id = classe.getDeclaredField("id");
            assertNotNull(id.getAnnotation(Id.class), classe.getSimpleName() + ".id sem @Id");
            assertEquals(GenerationType.IDENTITY, id.getAnnotation(GeneratedValue.class).strategy());
        }
    }

    @Test
    void chavesDeNegocioDevemSerUnicas() throws Exception {
        assertTrue(Cliente.class.getDeclaredField("cpf").getAnnotation(Column.class).unique());
        assertTrue(Produto.class.getDeclaredField("codigo").getAnnotation(Column.class).unique());
        assertTrue(Venda.class.getDeclaredField("codigo").getAnnotation(Column.class).unique());
    }

    @Test
    void vendaDeveTerClienteObrigatorio() throws Exception {
        ManyToOne manyToOne = Venda.class.getDeclaredField("cliente").getAnnotation(ManyToOne.class);
        assertNotNull(manyToOne);
        assertFalse(manyToOne.optional());
    }

    @Test
    void itensDaVendaDevemAcompanharAVenda() throws Exception {
        OneToMany oneToMany = Venda.class.getDeclaredField("produtos").getAnnotation(OneToMany.class);
        assertNotNull(oneToMany);
        assertEquals("venda", oneToMany.mappedBy());
        assertArrayEquals(new CascadeType[] { CascadeType.ALL }, oneToMany.cascade());
        assertTrue(oneToMany.orphanRemoval());
    }

    @Test
    void itemDeveApontarParaVendaEProduto() throws Exception {
        assertNotNull(ProdutoQuantidade.class.getDeclaredField("venda").getAnnotation(ManyToOne.class));
        assertNotNull(ProdutoQuantidade.class.getDeclaredField("produto").getAnnotation(ManyToOne.class));
    }

    @Test
    void statusDaVendaDeveSerGravadoPeloNome() throws Exception {
        Enumerated enumerated = Venda.class.getDeclaredField("status").getAnnotation(Enumerated.class);
        assertEquals(EnumType.STRING, enumerated.value());
    }
}

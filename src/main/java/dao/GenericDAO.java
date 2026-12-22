package dao;

import java.io.Serializable;
import java.util.List;

import model.Persistente;

/**
 * Operações de CRUD comuns a todas as entidades.
 *
 * @param <T> tipo da entidade
 * @param <E> tipo do id da entidade
 */
public interface GenericDAO<T extends Persistente, E extends Serializable> {

    /** Grava a entidade e devolve o id gerado (o id também é preenchido no objeto). */
    Integer cadastrar(T entidade);

    /** Devolve 1 se a entidade foi atualizada, ou 0 se não existe nenhuma com esse id. */
    Integer atualizar(T entidade);

    /** Busca pelo id; devolve null se não encontrar. */
    T consultar(E id);

    List<T> buscatodos();

    /** Devolve 1 se a entidade foi excluída, ou 0 se não existe nenhuma com esse id. */
    Integer excluir(T entidade);
}

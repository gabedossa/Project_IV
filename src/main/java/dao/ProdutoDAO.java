package dao;

import model.Produto;

public interface ProdutoDAO extends GenericDAO<Produto, Long> {

    /** Busca pela chave de negócio (código); devolve null se não encontrar. */
    Produto buscaProduto(String codigo);
}

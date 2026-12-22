package dao;

import model.Venda;

public interface VendaDAO extends GenericDAO<Venda, Long> {

    /** Busca pela chave de negócio (código); devolve null se não encontrar. */
    Venda buscaVenda(String codigo);
}
